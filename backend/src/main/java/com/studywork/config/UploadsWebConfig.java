package com.studywork.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;

@Configuration
public class UploadsWebConfig implements WebMvcConfigurer {
    private final String directory;
    public UploadsWebConfig(@Value("${app.uploads.directory:uploads}") String directory) { this.directory = directory; }
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(directory).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) location += "/";
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic());
    }
}
