package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Local disk image store. Object storage is optional in this project (SRS 7.5), so covers live
 * under one configured directory and are served back under /files/**.
 */
@Component
public class ImageStorage {

  private static final long MAX_BYTES = 2L * 1024 * 1024;
  private static final Set<String> ALLOWED = Set.of("jpg", "jpeg", "png");

  private final Path root;

  public ImageStorage(@Value("${campusbuddy.upload.dir:uploads}") String directory) {
    this.root = Path.of(directory).toAbsolutePath().normalize();
  }

  public Path root() {
    return root;
  }

  public String store(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw ApiException.bad("file", "缺少 file");
    }
    if (file.getSize() > MAX_BYTES) {
      throw ApiException.bad("file", "图片不能超过 2MB");
    }
    String extension = extension(file.getOriginalFilename(), file.getContentType());
    String name = UUID.randomUUID().toString().replace("-", "") + "." + extension;
    try {
      Files.createDirectories(root);
      Path target = root.resolve(name).normalize();
      if (!target.startsWith(root)) {
        throw ApiException.bad("file", "文件名不合法");
      }
      try (InputStream in = file.getInputStream()) {
        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
      }
      return "/files/" + name;
    } catch (IOException ex) {
      throw ApiException.system("图片保存失败");
    }
  }

  private static String extension(String filename, String contentType) {
    String byName = "";
    if (filename != null && filename.contains(".")) {
      byName = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
    if (ALLOWED.contains(byName)) {
      return "jpeg".equals(byName) ? "jpg" : byName;
    }
    if ("image/png".equals(contentType)) {
      return "png";
    }
    if ("image/jpeg".equals(contentType) || "image/jpg".equals(contentType)) {
      return "jpg";
    }
    throw ApiException.bad("file", "只支持 jpg 或 png");
  }
}
