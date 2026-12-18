package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Contract 14: POST /files/image. A repeated Idempotency-Key returns the first URL. */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

  private final ImageStorage storage;
  private final UploadRepository uploads;

  public FileController(ImageStorage storage, UploadRepository uploads) {
    this.storage = storage;
    this.uploads = uploads;
  }

  @PostMapping("/image")
  public ResponseEntity<ApiResponse> upload(
      @RequestHeader("Idempotency-Key") String key,
      @RequestPart("file") MultipartFile file) {
    CurrentUser user = AuthContext.require();
    if (key == null || !HttpParams.isUuid(key)) {
      throw ApiException.bad("Idempotency-Key", "Idempotency-Key 必须是 UUID");
    }
    Optional<UploadRecord> existing = uploads.findByUserIdAndIdemKey(user.id(), key);
    if (existing.isPresent()) {
      return ResponseEntity.ok()
          .cacheControl(CacheControl.noStore())
          .body(ApiResponse.ok(new ActivityViews.Uploaded(existing.get().getUrl())));
    }
    String url = storage.store(file);
    UploadRecord record = new UploadRecord();
    record.setUserId(user.id());
    record.setIdemKey(key);
    record.setUrl(url);
    uploads.save(record);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(new ActivityViews.Uploaded(url)));
  }
}
