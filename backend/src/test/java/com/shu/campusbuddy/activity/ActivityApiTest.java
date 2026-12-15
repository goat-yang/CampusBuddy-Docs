package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.common.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"server.address=127.0.0.1", "campusbuddy.activity.scheduler-enabled=false",
    "campusbuddy.activity.daily-publish-limit=25", "campusbuddy.activity.demo-enabled=true"})
@AutoConfigureMockMvc(print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@ActiveProfiles({"test", "activity-test"})
@Import({ActivityApiTest.TestClock.class, ActivityApiTest.TestBridge.class})
class ActivityApiTest {
  private static final String API = "/api/v1";
  private static final String ACT = API + "/activities";
  private static final String BASE = "2028-04-10T00:00:00Z";
  private static final String TEST_SECRET = UUID.randomUUID().toString();
  private static final String TEST_RUN = UUID.randomUUID().toString().substring(0, 8);
  private static final AtomicInteger IDS = new AtomicInteger();
  private static final boolean REAL_REDIS = System.getenv("B_ACTIVITY_TEST_REDIS") != null;
  @TempDir static java.nio.file.Path imageDir;

  @Autowired MockMvc mvc;
  @Autowired JwtService jwt;
  @Autowired JdbcClient db;
  @Autowired ObjectMapper json;
  @Autowired MutableClock clock;
  @Autowired ActivityValidator validator;
  @Autowired ActivityLifecycle lifecycle;
  @LocalServerPort int httpPort;
  @MockitoSpyBean SeatReservations seats;

  private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(Duration.ofSeconds(5)).build();
  private long owner;
  private long admin;
  private long first;
  private long second;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("campusbuddy.activity.image-dir", () -> imageDir.toString());
    registry.add("campusbuddy.jwt.secret", () -> TEST_SECRET);
    registry.add("campusbuddy.activity.redis-prefix", () -> "campusbuddy:activity:test:" + TEST_RUN);
    if (REAL_REDIS) {
      registry.add("campusbuddy.activity.redis-uri", () -> System.getenv("B_ACTIVITY_TEST_REDIS"));
    }
    String mysql = System.getenv("B_ACTIVITY_TEST_JDBC_URL");
    if (mysql != null) {
      if (!mysql.matches("jdbc:mysql://[^/?]+/campusbuddy_b_test(?:_[A-Za-z0-9]+)?(?:\\?.*)?")) {
        throw new IllegalArgumentException("B 的 MySQL 测试须使用独立的 campusbuddy_b_test 数据库");
      }
      registry.add("spring.datasource.url", () -> mysql);
      registry.add("spring.datasource.username", () -> System.getenv("B_ACTIVITY_TEST_MYSQL_USER"));
      registry.add("spring.datasource.password", () -> System.getenv("B_ACTIVITY_TEST_MYSQL_PASSWORD"));
      registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    } else {
      registry.add("spring.datasource.url", () ->
          "jdbc:h2:mem:activity;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1");
    }
  }

  @BeforeEach
  void setup() {
    clock.set(BASE);
    owner = user("USER");
    admin = user("ADMIN");
    first = user("USER");
    second = user("USER");
    if (!REAL_REDIS) {
      doNothing().when(seats).take(anyLong(), anyInt());
      doNothing().when(seats).refreshHot(anyLong(), anyInt(), anyBoolean());
      doReturn(List.of()).when(seats).hotIds(anyInt());
    }
  }

  @Test
  void createsDraftEditsAndKeepsItPrivate() throws Exception {
    long id = draft();
    mvc.perform(auth(get(ACT + "/" + id), first)).andExpect(status().isNotFound());
    mvc.perform(auth(get(API + "/users/me/activities").param("role", "published"), owner))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.list[0].status").value("DRAFT"));
    var update = activity("PENDING", 3, false, 3);
    update.put("title", "修改后的合成活动");
    request(put(ACT + "/" + id), owner, update).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(id))
        .andExpect(jsonPath("$.data.title").value("修改后的合成活动"))
        .andExpect(jsonPath("$.data.needConfirm").value(false))
        .andExpect(jsonPath("$.data.card").doesNotExist());
    mvc.perform(auth(get(ACT).param("keyword", "修改后的合成活动"), first))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.list").isEmpty());
    offline(id).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("OFFLINE"));
    offline(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40901));
  }

  @Test
  void rejectsInvalidChronologyLimitsTagsAndUnknownFields() throws Exception {
    var invalid = activity("PENDING", 2, false, 3).put("endTime", "2028-04-10 07:00:00");
    request(post(ACT), owner, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.data.field").value("endTime"));
    invalid = activity("PENDING", 2, false, 3).put("minNum", 3);
    request(post(ACT), owner, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.data.field").value("minNum"));
    invalid = activity("PENDING", 2, false, 3).put("role", "ADMIN");
    request(post(ACT), owner, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
    invalid = activity("PENDING", 2, false, 3);
    invalid.putArray("tagIds").add(987654);
    request(post(ACT), owner, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.data.field").value("tagIds"));
  }

  @Test
  void rejectsForeignEditsUnauthenticatedEnrollAndUnboundAccounts() throws Exception {
    long id = draft();
    request(put(ACT + "/" + id), first, activity("PENDING", 3, false, 3)).andExpect(status().isNotFound());
    mvc.perform(post(ACT + "/" + id + "/enroll").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    var unaffiliated = user("USER");
    db.sql("UPDATE t_user SET campus_id=NULL WHERE id=:id").param("id", unaffiliated).update();
    request(post(ACT), unaffiliated, activity("DRAFT", 2, false, 3)).andExpect(status().isForbidden());
  }

  @Test
  void enforcesApprovalRepeatConflictAndDeadline() throws Exception {
    long a = approved(4, false, 3);
    long b = approved(4, false, 3, user("USER"));
    enroll(a, first).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("APPROVED"));
    enroll(a, first).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40902));
    enroll(b, first).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40904))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("合成活动")));
    clock.set("2028-04-10T02:30:00Z");
    assertEquals(LocalDateTime.of(2028, 4, 10, 10, 30), validator.now());
    enroll(a, second).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40901));
  }

  @Test
  void cancelsAndPromotesInFifoOrderWithOneSeat() throws Exception {
    long id = approved(2, false, 3);
    long third = user("USER");
    enroll(id, first).andExpect(status().isOk()).andExpect(jsonPath("$.data.remainCount").value(0));
    enroll(id, second).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("WAITLIST"));
    enroll(id, third).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("WAITLIST"));
    cancel(id, first).andExpect(status().isOk()).andExpect(jsonPath("$.data.promotedUserId").value(second));
    verifyStatus(id, first, "CANCELED");
    verifyStatus(id, second, "APPROVED");
    verifyStatus(id, third, "WAITLIST");
    assertEquals(2, count(id));
    cancel(id, first).andExpect(status().isConflict());
  }

  @Test
  void approvalDoesNotHoldSeatsBeforeApprovalAndRejectsWhenFull() throws Exception {
    long id = approved(2, true, 3);
    long firstSignup = enrollmentId(enroll(id, first).andExpect(jsonPath("$.data.status").value("APPLYING")));
    long secondSignup = enrollmentId(enroll(id, second).andExpect(jsonPath("$.data.remainCount").value(1)));
    audit(firstSignup, first, "APPROVE").andExpect(status().isForbidden());
    audit(firstSignup, owner, "APPROVE").andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("APPROVED"));
    audit(secondSignup, owner, "APPROVE").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40903));
    audit(secondSignup, owner, "REJECT").andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED"));
    mvc.perform(auth(get(ACT + "/" + id + "/enrollments"), second)).andExpect(status().isForbidden());
    mvc.perform(auth(get(ACT + "/" + id + "/enrollments"), admin)).andExpect(status().isOk());
  }

  @Test
  void authorizesSignAndExportAndFinishesWithoutDoubleSettlement() throws Exception {
    long id = approved(2, false, 3);
    enroll(id, first).andExpect(status().isOk());
    mvc.perform(auth(get(API + "/b-test/" + id + "/export"), second)).andExpect(status().isForbidden());
    mvc.perform(auth(get(API + "/b-test/" + id + "/export"), owner)).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("enrollmentId,activityId,nickname")));
    clock.set("2028-04-10T03:00:00Z");
    assertEquals(LocalDateTime.of(2028, 4, 10, 11, 0), validator.now());
    lifecycle.advance(id);
    lifecycle.advance(id);
    String token = payload(mvc.perform(auth(post(API + "/b-test/" + id + "/token"), owner))
        .andExpect(status().isOk())).get("token").asText();
    ObjectNode sign = json.createObjectNode().put("token", token);
    request(post(ACT + "/" + id + "/sign"), second, sign).andExpect(status().isForbidden());
    request(post(ACT + "/" + id + "/sign"), first, sign).andExpect(status().isOk()).andExpect(jsonPath("$.data.signed").value(true));
    clock.set("2028-04-10T04:00:00Z");
    lifecycle.advance(id);
    lifecycle.advance(id);
    var finish = json.createObjectNode();
    finish.putArray("records").addObject().put("userId", first).put("present", true);
    request(post(ACT + "/" + id + "/finish"), owner, finish).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.marked").value(1)).andExpect(jsonPath("$.data.unsettled").value(1));
    request(post(ACT + "/" + id + "/finish"), owner, finish).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.marked").value(0));
    verifyStatus(id, first, "DONE");
    verifyStatus(id, owner, "UNSETTLED");
    assertEquals(1, transitions(id, "ONGOING"));
    assertEquals(1, transitions(id, "FINISHED"));
  }

  @Test
  void idempotencyReplaysTheOriginalEnvelopeAndRejectsDifferentBodies() throws Exception {
    String key = UUID.randomUUID().toString();
    var input = activity("DRAFT", 3, false, 3);
    var url = ACT;
    String response = request(post(url), owner, input, key).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    request(post(url), owner, input, key).andExpect(status().isOk()).andExpect(content().string(response));
    input.put("title", "另一个合成活动");
    request(post(url), owner, input, key).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40905));
  }

  @Test
  @Timeout(30)
  void concurrentRequestsForTheLastSeatOnlyApproveOne() throws Exception {
    long id = approved(2, false, 3);
    List<Long> applicants = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      applicants.add(user("USER"));
    }
    var release = new CountDownLatch(1);
    try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
      var attempts = applicants.stream().map(user -> workers.submit(() -> {
        release.await();
        return payload(enroll(id, user).andExpect(status().isOk())).get("status").asText();
      })).toList();
      release.countDown();
      var results = new ArrayList<String>();
      for (var attempt : attempts) {
        results.add(attempt.get(15, TimeUnit.SECONDS));
      }
      assertEquals(1, results.stream().filter("APPROVED"::equals).count());
      assertEquals(9, results.stream().filter("WAITLIST"::equals).count());
    }
    assertEquals(2, count(id));
    assertEquals(1, transitions(id, "GROUPED"));
  }

  @Test
  @Timeout(30)
  void concurrentOverlappingActivitiesOnlyCreateOneApprovedHoldForAUser() throws Exception {
    long a = approved(4, false, 3);
    long b = approved(4, false, 3, user("USER"));
    var release = new CountDownLatch(1);
    try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
      var left = workers.submit(() -> { release.await(); return code(enroll(a, first)); });
      var right = workers.submit(() -> { release.await(); return code(enroll(b, first)); });
      release.countDown();
      assertEquals(List.of(0, 40904),
          java.util.stream.Stream.of(left.get(15, TimeUnit.SECONDS), right.get(15, TimeUnit.SECONDS)).sorted().toList());
    }
  }

  @Test
  void redisFailureRollsBackAndAllowsARealRetry() throws Exception {
    long id = approved(2, false, 3);
    doThrow(ApiException.system("测试模拟预扣失败")).doNothing().when(seats).take(eq(id), eq(1));
    var body = json.createObjectNode().put("applyMsg", "");
    String key = UUID.randomUUID().toString();
    request(post(ACT + "/" + id + "/enroll"), first, body, key).andExpect(status().isInternalServerError());
    assertEquals(1, count(id));
    request(post(ACT + "/" + id + "/enroll"), first, body, key).andExpect(status().isOk());
    assertEquals(2, count(id));
  }

  @Test
  void validatesUploadsAndReturnsACompressedReadableJpeg() throws Exception {
    byte[] invalid = {1, 2, 3};
    mvc.perform(auth(multipart(API + "/files/image").file(new MockMultipartFile("file", "bad.png", "image/png", invalid)),
        owner).header("Idempotency-Key", UUID.randomUUID().toString())).andExpect(status().isBadRequest());
    var bytes = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1800, 900, BufferedImage.TYPE_INT_ARGB), "png", bytes);
    String url = payload(mvc.perform(auth(multipart(API + "/files/image")
        .file(new MockMultipartFile("file", "../demo.png", "image/png", bytes.toByteArray())), owner)
        .header("Idempotency-Key", UUID.randomUUID().toString())).andExpect(status().isOk())).get("url").asText();
    byte[] jpeg = mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    assertEquals(1600, ImageIO.read(new java.io.ByteArrayInputStream(jpeg)).getWidth());
  }

  @Test
  void liveHttpPublicationEnrollmentAttendanceAndExport() throws Exception {
    var draft = activity("DRAFT", 2, false, 3);
    long id = body(send("POST", ACT, owner, draft), 200, 0).path("id").asLong();
    String path = ACT + "/" + id;
    body(send("GET", path, 0, null), 401, 40100);
    body(send("PUT", path, first, draft), 404, 40400);
    draft.put("status", "PENDING").put("title", "真实 HTTP 冒烟测试");
    assertEquals("PENDING", body(send("PUT", path, owner, draft), 200, 0).path("status").asText());
    assertEquals(200, send("POST", API + "/b-test/" + id + "/approve", admin, null).statusCode());
    assertEquals("SIGNUP", body(send("GET", path, first, null), 200, 0).path("status").asText());

    var application = json.createObjectNode().put("applyMsg", "本地网络接口测试");
    var firstEnrollment = body(send("POST", path + "/enroll", first, application), 200, 0);
    assertEquals(0, firstEnrollment.path("remainCount").asInt(-1));
    body(send("POST", path + "/enroll", first, application), 409, 40902);
    var wait = body(send("POST", path + "/enroll", second, application), 200, 0);
    assertEquals("WAITLIST", wait.path("status").asText());
    assertEquals(second, body(send("DELETE", path + "/enroll", first, null), 200, 0)
        .path("promotedUserId").asLong());
    body(send("GET", path + "/enrollments", first, null), 403, 40300);
    assertEquals(3L, body(send("GET", path + "/enrollments", owner, null), 200, 0).path("total").asLong());
    String exportPath = API + "/b-test/" + id + "/export";
    body(send("GET", exportPath, first, null), 403, 40300);
    var csv = send("GET", exportPath, owner, null);
    assertEquals(200, csv.statusCode());
    assertTrue(csv.body().startsWith("enrollmentId,activityId,nickname,status,signupTime,signedTime"));

    long confirm = approved(2, true, 5, user("USER"));
    long confirmOwner = db.sql("SELECT publisher_id FROM t_activity WHERE id=:id")
        .param("id", confirm).query(Long.class).single();
    var pending = body(send("POST", ACT + "/" + confirm + "/enroll", first, application), 200, 0);
    assertEquals("APPLYING", pending.path("status").asText());
    var review = json.createObjectNode().put("action", "APPROVE");
    String auditPath = API + "/enrollments/" + pending.path("enrollmentId").asLong() + "/audit";
    body(send("POST", auditPath, first, review), 403, 40300);
    assertEquals("APPROVED", body(send("POST", auditPath, confirmOwner, review), 200, 0).path("status").asText());
    assertEquals("OFFLINE", body(send("PATCH", ACT + "/" + confirm + "/offline", confirmOwner,
        json.createObjectNode()), 200, 0).path("status").asText());

    clock.set("2028-04-10T03:00:00Z");
    lifecycle.advance(id);
    String signToken = body(send("POST", API + "/b-test/" + id + "/token", owner, null), 200, 0)
        .path("token").asText();
    var sign = json.createObjectNode().put("token", signToken);
    body(send("POST", path + "/sign", first, sign), 403, 40300);
    assertTrue(body(send("POST", path + "/sign", second, sign), 200, 0).path("signed").asBoolean());
    clock.set("2028-04-10T04:00:00Z");
    var finish = json.createObjectNode();
    finish.putArray("records").addObject().put("userId", second).put("present", true);
    assertEquals(1, body(send("POST", path + "/finish", owner, finish), 200, 0).path("marked").asInt());
    assertEquals("FINISHED", body(send("GET", path, owner, null), 200, 0).path("status").asText());
  }

  @Test
  void liveHttpOversizeMultipartReturnsValidationEnvelope() throws Exception {
    String boundary = "activity-test-boundary";
    var request = liveRequest(API + "/files/image", owner)
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(HttpRequest.BodyPublishers.concat(
            HttpRequest.BodyPublishers.ofString("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"large.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n"),
            HttpRequest.BodyPublishers.ofByteArray(new byte[2 * 1024 * 1024 + 1]),
            HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"))).build();
    assertEquals("file", body(http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)),
        400, 40001).path("field").asText());
  }

  @Test
  void servesDemoAndKeepsCategoryAndSeriesChangesAuthorized() throws Exception {
    mvc.perform(get("/activity-demo/index.html")).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("CampusBuddy")));
    long id = draft();
    mvc.perform(auth(post(API + "/b-test/" + id + "/series"), first)).andExpect(status().isNotFound());
    var schedule = payload(mvc.perform(auth(post(API + "/b-test/" + id + "/series"), owner))
        .andExpect(status().isOk()));
    assertEquals(3, schedule.get("activityIds").size());
    long series = schedule.get("id").asLong();
    long next = schedule.get("activityIds").get(1).asLong();
    mvc.perform(auth(get(ACT + "/" + next), owner)).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.startTime").value("2028-04-17 11:00:00"));
    mvc.perform(auth(delete(API + "/b-test/" + series + "/series"), owner)).andExpect(status().isOk());
    mvc.perform(auth(get(ACT + "/" + next), owner)).andExpect(status().isNotFound());
    assertEquals(2, transitions(next, "DRAFT"));
    mvc.perform(auth(post(API + "/b-test/configure-category"), first)).andExpect(status().isForbidden());
    mvc.perform(auth(post(API + "/b-test/configure-category"), admin)).andExpect(status().isOk());
    var write = activity("DRAFT", 2, false, 3).put("type", "OTHER");
    request(post(ACT), owner, write).andExpect(status().isBadRequest()).andExpect(jsonPath("$.data.field").value("type"));
  }

  @Test
  @Timeout(30)
  void parallelReplaysAndCancellationsDoNotDuplicateTransitions() throws Exception {
    long id = approved(2, false, 3);
    String key = UUID.randomUUID().toString();
    var body = json.createObjectNode().put("applyMsg", "");
    try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
      var start = new CountDownLatch(1);
      var attempts = java.util.stream.IntStream.range(0, 4).mapToObj(i -> workers.submit(() -> {
        start.await();
        return request(post(ACT + "/" + id + "/enroll"), first, body, key).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
      })).toList();
      start.countDown();
      var responses = new java.util.HashSet<String>();
      for (var attempt : attempts) {
        responses.add(attempt.get(10, TimeUnit.SECONDS));
      }
      assertEquals(1, responses.size());
      enroll(id, second).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("WAITLIST"));
      var cancelStart = new CountDownLatch(1);
      var a = workers.submit(() -> { cancelStart.await(); return code(cancel(id, first)); });
      var b = workers.submit(() -> { cancelStart.await(); return code(cancel(id, first)); });
      cancelStart.countDown();
      assertEquals(List.of(0, 40901),
          java.util.stream.Stream.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)).sorted().toList());
      verifyStatus(id, second, "APPROVED");
      assertEquals(2, count(id));
    }
  }

  private long draft() throws Exception {
    return payload(request(post(ACT), owner, activity("DRAFT", 3, false, 3)).andExpect(status().isOk())).get("id").asLong();
  }

  private long approved(int max, boolean confirmation, int startHour) throws Exception {
    return approved(max, confirmation, startHour, owner);
  }

  private long approved(int max, boolean confirmation, int startHour, long publisher) throws Exception {
    long id = payload(request(post(ACT), publisher, activity("PENDING", max, confirmation, startHour))
        .andExpect(status().isOk())).get("id").asLong();
    mvc.perform(auth(post(API + "/b-test/" + id + "/approve"), admin)).andExpect(status().isOk());
    return id;
  }

  private ObjectNode activity(String state, int max, boolean confirmation, int hours) {
    var start = LocalDateTime.of(2028, 4, 10, 8, 0).plusHours(hours);
    var body = json.createObjectNode().put("title", "合成活动").put("type", "SPORT")
        .put("description", "仅供测试").put("campus", "BAOSHAN").put("place", "测试地点")
        .put("startTime", ActivityValidator.FORMAT.format(start))
        .put("endTime", ActivityValidator.FORMAT.format(start.plusHours(1)))
        .put("enrollDeadline", ActivityValidator.FORMAT.format(start.minusMinutes(30)))
        .put("minNum", 2).put("maxNum", max).put("needConfirm", confirmation).put("status", state);
    body.putArray("tagIds").add(2);
    body.putArray("imageUrls");
    return body;
  }

  private long user(String role) {
    String campus = "QA" + TEST_RUN + IDS.incrementAndGet();
    var key = new org.springframework.jdbc.support.GeneratedKeyHolder();
    db.sql("""
        INSERT INTO t_user (campus_id,nickname,user_role,affiliation,account_status,credit_score)
        VALUES (:campus,'测试账号',:role,'DEMO','NORMAL',100)
        """).param("campus", campus).param("role", role).update(key, "id");
    return key.getKey().longValue();
  }

  private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, long user) {
    return request.header("Authorization", "Bearer " + token(user));
  }

  private String token(long user) {
    String role = db.sql("SELECT user_role FROM t_user WHERE id=:id").param("id", user).query(String.class).single();
    return jwt.sign(user, role, "access", null, Instant.now().plusSeconds(3600));
  }

  private HttpRequest.Builder liveRequest(String path, long user) {
    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + httpPort + path))
        .timeout(Duration.ofSeconds(10));
    if (user != 0) {
      request.header("Authorization", "Bearer " + token(user));
    }
    return request;
  }

  private HttpResponse<String> send(String method, String path, long user, JsonNode payload) throws Exception {
    var request = liveRequest(path, user);
    if (!"GET".equals(method)) {
      request.header("Idempotency-Key", UUID.randomUUID().toString());
    }
    if (payload != null) {
      request.header("Content-Type", "application/json");
    }
    return http.send(request.method(method, payload == null ? HttpRequest.BodyPublishers.noBody()
        : HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build(),
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private JsonNode body(HttpResponse<String> response, int status, int code) throws Exception {
    assertEquals(status, response.statusCode(), () -> response.uri().getPath() + " " + response.body());
    var envelope = json.readTree(response.body());
    assertEquals(code, envelope.path("code").asInt(-1));
    return envelope.path("data");
  }

  private ResultActions request(MockHttpServletRequestBuilder request, long user, JsonNode body) throws Exception {
    return request(request, user, body, UUID.randomUUID().toString());
  }

  private ResultActions request(MockHttpServletRequestBuilder request, long user, JsonNode body, String key) throws Exception {
    var builder = auth(request, user).header("Idempotency-Key", key);
    if (body != null) {
      builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
    }
    return mvc.perform(builder);
  }

  private JsonNode payload(ResultActions result) throws Exception {
    return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).get("data");
  }

  private int code(ResultActions result) throws Exception {
    return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).get("code").asInt();
  }

  private ResultActions enroll(long activity, long user) throws Exception {
    return request(post(ACT + "/" + activity + "/enroll"), user, json.createObjectNode().put("applyMsg", ""));
  }

  private ResultActions cancel(long activity, long user) throws Exception {
    return request(delete(ACT + "/" + activity + "/enroll"), user, null);
  }

  private ResultActions offline(long activity) throws Exception {
    return request(patch(ACT + "/" + activity + "/offline"), owner, json.createObjectNode());
  }

  private ResultActions audit(long signup, long user, String action) throws Exception {
    return request(post(API + "/enrollments/" + signup + "/audit"), user, json.createObjectNode().put("action", action));
  }

  private long enrollmentId(ResultActions result) throws Exception {
    return payload(result.andExpect(status().isOk())).get("enrollmentId").asLong();
  }

  private void verifyStatus(long id, long user, String expected) {
    assertEquals(expected, db.sql("SELECT status FROM t_signup WHERE activity_id=:id AND user_id=:user")
        .param("id", id).param("user", user).query(String.class).single());
  }

  private int count(long id) {
    return db.sql("SELECT enroll_num FROM t_activity WHERE id=:id").param("id", id).query(Integer.class).single();
  }

  private int transitions(long id, String status) {
    return db.sql("""
        SELECT COUNT(*) FROM t_activity_transition WHERE activity_id=:id AND signup_id IS NULL AND to_status=:status
        """).param("id", id).param("status", status).query(Integer.class).single();
  }

  @TestConfiguration
  static class TestClock {
    @Bean @Primary MutableClock testActivityClock() { return new MutableClock(); }
  }

  static final class MutableClock extends Clock {
    private final AtomicReference<Instant> time = new AtomicReference<>(Instant.parse(BASE));
    void set(String instant) { time.set(Instant.parse(instant)); }
    @Override public Instant instant() { return time.get(); }
    @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
    @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
  }

  @RestController
  @Profile("activity-test")
  static class TestBridge {
    private final ActivityLifecycle lifecycle;
    private final SignupService signups;
    private final ActivitySeries series;
    private final ActivityCatalog catalog;
    TestBridge(ActivityLifecycle lifecycle, SignupService signups, ActivitySeries series, ActivityCatalog catalog) {
      this.lifecycle = lifecycle;
      this.signups = signups;
      this.series = series;
      this.catalog = catalog;
    }
    @PostMapping(API + "/b-test/{id}/approve")
    String approve(@PathVariable long id) { return lifecycle.auditPublication(id, true); }
    @PostMapping(API + "/b-test/{id}/token")
    com.shu.campusbuddy.common.ApiResponse token(@PathVariable long id) {
      return com.shu.campusbuddy.common.ApiResponse.ok(signups.issueToken(id));
    }
    @GetMapping(API + "/b-test/{id}/export")
    String export(@PathVariable long id) { return signups.export(id); }
    @PostMapping(API + "/b-test/{id}/series")
    com.shu.campusbuddy.common.ApiResponse series(@PathVariable long id) {
      return com.shu.campusbuddy.common.ApiResponse.ok(series.create(id, 7, 3));
    }
    @DeleteMapping(API + "/b-test/{id}/series")
    com.shu.campusbuddy.common.ApiResponse close(@PathVariable long id) {
      return com.shu.campusbuddy.common.ApiResponse.ok(series.close(id));
    }
    @PostMapping(API + "/b-test/configure-category")
    com.shu.campusbuddy.common.ApiResponse category() {
      return com.shu.campusbuddy.common.ApiResponse.ok(catalog.configure(ActivityModel.Type.OTHER, "其他", false, 70));
    }
  }
}
