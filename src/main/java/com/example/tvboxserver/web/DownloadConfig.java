package com.example.tvboxserver.web;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 把 /downloads/** 映射到本地 data 目录，用于托管 app-latest.apk。 */
@Configuration
public class DownloadConfig implements WebMvcConfigurer {

    private final Path dataDir;

    public DownloadConfig(@Value("${tvbox.data-dir}") String dataDir) {
        this.dataDir = Path.of(dataDir).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/downloads/**")
            .addResourceLocations("file:" + dataDir.toString() + "/")
            .setCachePeriod(0);
    }
}
