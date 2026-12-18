package com.shu.campusbuddy.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.Payloads;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Finds a tag by name, or creates one when the publisher types a label that is not in the preset list. */
@RestController
@RequestMapping("/api/v1/tags")
public class TagController {

  private final TagService tags;

  public TagController(TagService tags) {
    this.tags = tags;
  }

  @PostMapping
  public ResponseEntity<ApiResponse> resolve(@RequestBody JsonNode body) {
    AuthContext.require();
    Payloads.check(body, Set.of("name"), Set.of(), Set.of("name"));
    JsonNode name = body.get("name");
    if (name == null || !name.isTextual()) {
      throw ApiException.bad("name", "标签需要 2 到 8 个汉字、字母或数字");
    }
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(tags.resolve(name.asText())));
  }
}
