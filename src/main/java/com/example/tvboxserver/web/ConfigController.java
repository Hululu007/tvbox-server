package com.example.tvboxserver.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/config 直接下发一份 TVBox 配置 JSON。
 * 刻意返回原始字符串：配置动辄 100KB+，原样透传既快又不会因为序列化改动内容。
 */
@RestController
@RequestMapping("/api")
public class ConfigController {

    private final Path configFile;

    private final com.example.tvboxserver.aggregator.ConfigService aggregator;

    public ConfigController(
        @Value("${tvbox.config-file}") String configFile,
        com.example.tvboxserver.aggregator.ConfigService aggregator
    ) {
        this.configFile = Path.of(configFile).toAbsolutePath().normalize();
        this.aggregator = aggregator;
    }

    @GetMapping(value = "/config", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> config() throws IOException {
        // 自建源开着就现生成（sites 指向 /api/cms/，filter 从库里算），否则回退到 data/config.json
        if (aggregator.enabled()) {
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(aggregator.build());
        }
        if (!Files.isRegularFile(configFile)) {
            return ResponseEntity.status(404)
                .contentType(MediaType.TEXT_PLAIN)
                .body("配置不存在：" + configFile);
        }
        String json = Files.readString(configFile, StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(json);
    }
}
