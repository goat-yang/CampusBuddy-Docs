package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.CanonicalJson;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ActivityWrites {
  private final JdbcClient db;
  private final ObjectMapper json;

  ActivityWrites(JdbcClient db, ObjectMapper json) {
    this.db = db;
    this.json = json;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public JsonNode execute(String key, String operation, JsonNode request, Supplier<?> write) {
    long user = ActivityAccess.current().id();
    String normalized = validate(key);
    String hash = CanonicalJson.sha256(request);
    // Claim the shared A table row before any Redis or business-table write.
    // The unique row lock makes a concurrent retry wait for the first commit.
    db.sql("""
        INSERT INTO t_idempotency (user_id,idem_key,path,body_hash,http_status,response_body)
        VALUES (:user,:key,:path,:hash,0,'') ON DUPLICATE KEY UPDATE id=t_idempotency.id
        """).param("user", user).param("key", normalized).param("path", operation).param("hash", hash).update();
    var existing = db.sql("""
        SELECT id,body_hash,http_status,response_body FROM t_idempotency
        WHERE user_id=:user AND path=:path AND idem_key=:key FOR UPDATE
        """).param("user", user).param("path", operation).param("key", normalized)
        .query((rs, row) -> new Saved(rs.getLong("id"), rs.getString("body_hash"),
            rs.getInt("http_status"), rs.getString("response_body"))).single();
    if (!hash.equals(existing.hash())) {
      throw ApiException.conflict(40905, "幂等键与首次请求内容不一致", "Idempotency-Key");
    }
    if (existing.status() == 200) {
      try {
        return json.readTree(existing.body());
      } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
        throw ApiException.system("无法回放首次响应");
      }
    }
    JsonNode reply = json.valueToTree(ApiResponse.ok(write.get()));
    db.sql("UPDATE t_idempotency SET http_status=200,response_body=:reply WHERE id=:id")
        .param("reply", reply.toString()).param("id", existing.id()).update();
    return reply;
  }

  private static String validate(String key) {
    if (key != null && key.length() == 36) {
      try {
        String normalized = UUID.fromString(key).toString();
        if (normalized.equalsIgnoreCase(key)) {
          return normalized;
        }
      } catch (IllegalArgumentException ignored) {
        // Report the contract error below.
      }
    }
    throw ApiException.bad("Idempotency-Key", "Idempotency-Key 必须是 UUID");
  }

  private record Saved(long id, String hash, int status, String body) {}
}
