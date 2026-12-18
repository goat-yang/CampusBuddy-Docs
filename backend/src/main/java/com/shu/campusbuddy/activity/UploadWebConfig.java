package com.shu.campusbuddy.activity;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Serves locally stored covers back from /files/** (SRS 7.5: object storage is optional). */
@Configuration
class UploadWebConfig implements WebMvcConfigurer {

  private final ImageStorage storage;

  UploadWebConfig(ImageStorage storage) {
    this.storage = storage;
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/files/**")
        .addResourceLocations(storage.root().toUri().toString())
        .setCachePeriod(3600);
  }
}
