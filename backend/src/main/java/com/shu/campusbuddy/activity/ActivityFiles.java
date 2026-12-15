package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ErrorWriter;
import jakarta.servlet.MultipartConfigElement;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.util.unit.DataSize;

@Configuration(proxyBeanMethods = false)
class ActivityFiles implements WebMvcConfigurer {
  private static final int MAX_BYTES = 2 * 1024 * 1024;
  private static final long MAX_PIXELS = 16_000_000L;
  private static final int OUTPUT_EDGE = 1600;
  private static final String ASSET_ROOT = "/activity-images/";
  private final Path root;
  private final String publicBase;
  private final ErrorWriter errors;

  ActivityFiles(ErrorWriter errors, @Value("${campusbuddy.activity.image-dir:target/activity-images}") String root,
                @Value("${campusbuddy.activity.image-public-base:}") String publicBase) {
    this.root = Path.of(root).toAbsolutePath().normalize();
    this.publicBase = publicBase.replaceFirst("/+$", "");
    this.errors = errors;
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    String uri = root.toUri().toString();
    registry.addResourceHandler(ASSET_ROOT + "**").addResourceLocations(uri.endsWith("/") ? uri : uri + "/");
  }

  @Override
  public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
    // Servlet multipart parsing can fail before Spring has selected a controller.
    resolvers.addFirst((request, response, handler, failure) -> {
      if (!(failure instanceof MaxUploadSizeExceededException)
          || !request.getRequestURI().equals(request.getContextPath() + "/api/v1/files/image")) {
        return null;
      }
      try {
        errors.write(response, ApiException.bad("file", "请上传不超过 2 MB 的图片"));
        return new ModelAndView();
      } catch (IOException ex) {
        throw new java.io.UncheckedIOException(ex);
      }
    });
  }

  @Bean
  @ConditionalOnMissingBean(MultipartConfigElement.class)
  MultipartConfigElement activityMultipart(
      @Value("${spring.servlet.multipart.max-file-size:2MB}") DataSize fileLimit,
      @Value("${spring.servlet.multipart.max-request-size:3MB}") DataSize requestLimit) {
    var factory = new MultipartConfigFactory();
    factory.setMaxFileSize(fileLimit);
    factory.setMaxRequestSize(requestLimit);
    return factory.createMultipartConfig();
  }

  Upload read(MultipartFile file) {
    if (file.isEmpty() || file.getSize() > MAX_BYTES) {
      throw ApiException.bad("file", "文件须为不超过 2 MB 的 JPG 或 PNG");
    }
    String name = file.getOriginalFilename();
    String lower = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
    String expected = lower.endsWith(".png") ? "png"
        : lower.endsWith(".jpg") || lower.endsWith(".jpeg") ? "jpeg" : "";
    if (expected.isEmpty()) {
      throw ApiException.bad("file", "仅支持 JPG 或 PNG");
    }
    try {
      byte[] bytes = file.getBytes();
      if (bytes.length > MAX_BYTES) {
        throw ApiException.bad("file", "文件超过 2 MB");
      }
      return new Upload(bytes, expected,
          HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
    } catch (IOException ex) {
      throw ApiException.bad("file", "无法读取图片");
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  ActivityViews.Uploaded save(Upload upload) {
    ActivityAccess.bound(ActivityAccess.current());
    BufferedImage source = decode(upload);
    float scale = Math.min(1F, (float) OUTPUT_EDGE / Math.max(source.getWidth(), source.getHeight()));
    var compressed = new BufferedImage(Math.max(1, Math.round(source.getWidth() * scale)),
        Math.max(1, Math.round(source.getHeight() * scale)), BufferedImage.TYPE_INT_RGB);
    var graphics = compressed.createGraphics();
    try {
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, compressed.getWidth(), compressed.getHeight());
      graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      graphics.drawImage(source, 0, 0, compressed.getWidth(), compressed.getHeight(), null);
    } finally {
      graphics.dispose();
    }
    String name = UUID.randomUUID() + ".jpg";
    Path destination = root.resolve(name);
    try {
      Files.createDirectories(root);
      var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
      try (var stream = Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW);
           var output = new javax.imageio.stream.MemoryCacheImageOutputStream(stream)) {
        writer.setOutput(output);
        ImageWriteParam parameters = writer.getDefaultWriteParam();
        parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        parameters.setCompressionQuality(0.80F);
        writer.write(null, new IIOImage(compressed, null, null), parameters);
      } finally {
        writer.dispose();
      }
      if (Files.size(destination) > MAX_BYTES) {
        remove(destination);
        throw ApiException.bad("file", "压缩后图片仍超过 2 MB");
      }
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCompletion(int status) {
          if (status != STATUS_COMMITTED) {
            remove(destination);
          }
        }
      });
      return new ActivityViews.Uploaded(publicBase + ASSET_ROOT + name);
    } catch (IOException ex) {
      remove(destination);
      throw ApiException.system("图片存储不可用");
    }
  }

  private static BufferedImage decode(Upload upload) {
    try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload.bytes()))) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) {
        throw ApiException.bad("file", "文件不是有效图片");
      }
      var reader = readers.next();
      try {
        reader.setInput(input, true, true);
        if (!reader.getFormatName().equalsIgnoreCase(upload.format())
            || (long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
          throw ApiException.bad("file", "图片格式与扩展名不一致或分辨率过大");
        }
        return reader.read(0);
      } finally {
        reader.dispose();
      }
    } catch (IOException | IllegalArgumentException ex) {
      throw ApiException.bad("file", "图片已损坏");
    }
  }

  private static void remove(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException ex) {
      org.slf4j.LoggerFactory.getLogger(ActivityFiles.class).warn("activity image cleanup status=failed");
    }
  }

  record Upload(byte[] bytes, String format, String hash) {}
}
