package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.PasswordHasher;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.env.Environment;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = {"campusbuddy.activity.demo-enabled", "campusbuddy.activity.demo-tools-enabled"}, havingValue = "true")
class ActivityDemoTools {
  private static final String PREFIX = "/api/local/activity-demo";
  private static final List<String> ACTORS = List.of("BDEMOHOST", "BDEMOADMIN", "BDEMOLIN", "BDEMOZHOU", "BDEMOCHEN");

  @Bean
  static BeanFactoryPostProcessor validateLocalDatabase(Environment env) {
    return ignored -> {
      String url = env.getProperty("spring.datasource.url", "");
      if (!"127.0.0.1".equals(env.getProperty("server.address"))
          || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]{1,5}/campusbuddy_b_demo(?:\\?[^#;]*)?")) {
        throw new IllegalStateException("B 演示工具要求绑定 127.0.0.1 并使用本机独立数据库 campusbuddy_b_demo");
      }
    };
  }

  @Bean
  @Primary
  DemoClock localActivityClock() {
    return new DemoClock(new AtomicReference<>(Instant.now()), ZoneOffset.UTC);
  }

  @Bean
  ApplicationRunner seedActivityDemo(
      DataSource dataSource, JdbcClient db, PlatformTransactionManager transactions, PasswordHasher passwords,
      @Value("${campusbuddy.activity.demo-password:}") String password) {
    return arguments -> {
      if (password.length() < 12 || password.length() > 64) {
        throw new IllegalStateException("设置 12–64 位本机演示密码 CAMPUSBUDDY_ACTIVITY_DEMO_PASSWORD");
      }
      if (!"campusbuddy_b_demo".equals(db.sql("SELECT DATABASE()").query(String.class).single())) {
        throw new IllegalStateException("B 演示数据只能写入 campusbuddy_b_demo");
      }
      new TransactionTemplate(transactions).executeWithoutResult(status -> {
        var seed = new ResourceDatabasePopulator(new ClassPathResource("activity-demo-tools/demo-data.sql"));
        seed.setSqlScriptEncoding("UTF-8");
        seed.execute(dataSource);
        var identities = db.sql("""
            SELECT campus_id,user_role FROM t_user
            WHERE campus_id IN (:ids) AND affiliation='DEMO' AND deleted=FALSE
            """).param("ids", ACTORS).query((rs, row) -> Map.entry(rs.getString(1), rs.getString(2))).list();
        if (identities.size() != ACTORS.size() || identities.stream().anyMatch(entry ->
            !entry.getValue().equals("BDEMOADMIN".equals(entry.getKey()) ? "ADMIN" : "USER"))) {
          throw new IllegalStateException("演示账号标识已存在且角色不匹配");
        }
        for (String id : ACTORS) {
          db.sql("UPDATE t_user SET password_hash=:hash WHERE campus_id=:id AND affiliation='DEMO'")
              .param("hash", passwords.hash(password)).param("id", id).update();
        }
      });
    };
  }

  @RestController
  @ConditionalOnProperty(name = "campusbuddy.activity.demo-enabled", havingValue = "true")
  static class ContractController {
    private final Resource contract;

    ContractController(@Value("${campusbuddy.activity.demo-contract:classpath:activity-demo-tools/openapi.yaml}") Resource contract) {
      this.contract = contract;
    }

    @GetMapping(path = "/activity-demo/contract.json", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> contract() {
      if (!contract.exists()) {
        throw ApiException.notFound();
      }
      var yaml = new YamlMapFactoryBean();
      yaml.setResources(contract);
      var spec = Objects.requireNonNull(yaml.getObject());
      Map<String, Object> output = new LinkedHashMap<>();
      Map<String, Object> paths = new LinkedHashMap<>();
      spec.forEach((key, value) -> {
        if ("paths".equals(key) && value instanceof Map<?, ?> source) {
          source.forEach((path, operations) -> {
            if (operations instanceof Map<?, ?> methods) {
              Map<Object, Object> kept = new LinkedHashMap<>();
              methods.forEach((method, operation) -> {
                if (operation instanceof Map<?, ?> definition && ("B".equals(definition.get("x-owner"))
                    || "/auth/login".equals(path) || "/health".equals(path))) {
                  kept.put(method, operation);
                }
              });
              if (!kept.isEmpty()) {
                paths.put(path.toString(), kept);
              }
            }
          });
        } else if (List.of("openapi", "info", "components", "security", "tags").contains(key)) {
          output.put(key, value);
        }
      });
      output.put("paths", paths);
      output.put("servers", List.of(Map.of("url", "/api/v1")));
      return output;
    }
  }

  @RestController
  @ConditionalOnProperty(name = {"campusbuddy.activity.demo-enabled", "campusbuddy.activity.demo-tools-enabled"}, havingValue = "true")
  static class DemoController {
    private final JdbcClient db;
    private final ActivityLifecycle lifecycle;
    private final SignupService signups;
    private final ActivityValidator validator;
    private final DemoClock clock;

    DemoController(JdbcClient db, ActivityLifecycle lifecycle, SignupService signups,
                   ActivityValidator validator, DemoClock clock) {
      this.db = db;
      this.lifecycle = lifecycle;
      this.signups = signups;
      this.validator = validator;
      this.clock = clock;
    }

    @GetMapping(PREFIX + "/session")
    ApiResponse session() {
      demoActor();
      var seeds = db.sql("""
          SELECT a.id,a.title,a.type,a.status,a.enroll_num,a.max_num,
                 (SELECT COUNT(*) FROM t_signup s WHERE s.activity_id=a.id AND s.status='WAITLIST') AS wait_num
          FROM t_activity a JOIN t_user u ON u.id=a.publisher_id
          WHERE u.campus_id='BDEMOHOST' AND a.title LIKE '演示样本 · %'
          ORDER BY a.id
          """).query().listOfRows();
      return ApiResponse.ok(Map.of("now", ActivityValidator.FORMAT.format(validator.now()), "samples", seeds));
    }

    @PostMapping(PREFIX + "/activities/{id}/approve")
    ApiResponse approve(@PathVariable long id) {
      demoActor();
      return ApiResponse.ok(Map.of("id", id, "status", lifecycle.auditPublication(id, true)));
    }

    @PostMapping(PREFIX + "/activities/{id}/clock/{phase}")
    ApiResponse advance(@PathVariable long id, @PathVariable String phase) {
      var actor = demoActor();
      if (!ActivityAccess.admin(actor)) {
        throw ApiException.forbidden("仅演示管理员可推演时钟", null);
      }
      var activity = lifecycle.get(id, false);
      var time = switch (phase) {
        case "start" -> {
          if (activity.status() != ActivityModel.Status.GROUPED) {
            throw ActivityAccess.state("只有成团活动可推演至开始");
          }
          yield activity.start();
        }
        case "end" -> {
          if (activity.status() != ActivityModel.Status.ONGOING) {
            throw ActivityAccess.state("只有进行中的活动可推演至结束");
          }
          yield activity.end();
        }
        default -> throw ApiException.bad("phase", "推演阶段只能选择 start 或 end");
      };
      Instant next = time.atZone(com.shu.campusbuddy.common.BeijingTime.ZONE).toInstant();
      clock.advance(next);
      lifecycle.advance(id);
      return ApiResponse.ok(Map.of("now", ActivityValidator.FORMAT.format(validator.now()),
          "status", lifecycle.get(id, false).status()));
    }

    @PostMapping(PREFIX + "/activities/{id}/sign-code")
    ApiResponse sign(@PathVariable long id) {
      demoActor();
      return ApiResponse.ok(signups.issueToken(id));
    }

    @GetMapping(PREFIX + "/activities/{id}/export")
    ResponseEntity<String> export(@PathVariable long id) {
      demoActor();
      return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
          .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("activity-" + id + ".csv").build().toString())
          .body(signups.export(id));
    }

    @GetMapping(PREFIX + "/activities/{id}/state")
    ApiResponse state(@PathVariable long id) {
      var actor = demoActor();
      var activity = lifecycle.get(id, false);
      ActivityAccess.manager(activity, actor);
      var enrollments = db.sql("""
          SELECT s.id,s.user_id,u.nickname,s.status,s.signup_time,s.signed_time
          FROM t_signup s JOIN t_user u ON u.id=s.user_id WHERE s.activity_id=:id ORDER BY s.signup_time,s.id
          """).param("id", id).query().listOfRows();
      var history = db.sql("""
          SELECT id,signup_id,from_status,to_status,reason,create_time
          FROM t_activity_transition WHERE activity_id=:id ORDER BY id
          """).param("id", id).query().listOfRows();
      return ApiResponse.ok(Map.of(
          "t_activity", Map.of("id", id, "title", activity.title(), "status", activity.status(),
              "enroll_num", activity.enrollNum(), "max_num", activity.maxNum(), "remain_count", activity.remain()),
          "t_signup", enrollments, "t_activity_transition", history));
    }

    private com.shu.campusbuddy.auth.CurrentUser demoActor() {
      var actor = ActivityAccess.current();
      boolean fixture = db.sql("""
          SELECT COUNT(*) FROM t_user WHERE id=:actor AND affiliation='DEMO' AND campus_id IN (:ids)
          """).param("actor", actor.id()).param("ids", ACTORS).query(Integer.class).single() == 1;
      if (!fixture) {
        throw ApiException.forbidden("该工具仅对 B 演示账号开放", null);
      }
      return actor;
    }
  }

  static final class DemoClock extends Clock {
    private final AtomicReference<Instant> instant;
    private final ZoneId zone;

    DemoClock(AtomicReference<Instant> instant, ZoneId zone) {
      this.instant = instant;
      this.zone = zone;
    }

    @Override public ZoneId getZone() { return zone; }
    @Override public Clock withZone(ZoneId zone) { return new DemoClock(instant, zone); }
    @Override public Instant instant() { return instant.get(); }

    void advance(Instant next) {
      instant.updateAndGet(current -> {
        if (next.isBefore(current) || next.isAfter(current.plus(Duration.ofDays(2)))) {
          throw ApiException.bad("phase", "时钟只允许在两天内向前推演");
        }
        return next;
      });
    }
  }
}
