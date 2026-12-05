package com.example.tvboxserver.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/config 直接下发一份 TVBox 配置 JSON。
 * 刻意返回原始字符串：配置动辄 100KB+，原样透传既快又不会因为序列化改动内容。
 *
 * 支持 ETag / If-None-Match：客户端带上上次拿到的 ETag，配置没变就返回 304，
 * App 端因此「只有配置真变了才重新拉取并解析」。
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
    public ResponseEntity<String> config(
        @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch
    ) throws IOException {
        ResponseEntity.BodyBuilder notModified = ResponseEntity.status(304);

        // 自建源开着就现生成（sites 指向 /api/cms/，filter 从库里算），否则读 data/config.json
        String json;
        if (aggregator.enabled()) {
            json = aggregator.build();
        } else {
            if (!Files.isRegularFile(configFile)) {
                return ResponseEntity.status(404)
                    .contentType(MediaType.TEXT_PLAIN)
                    .body("配置不存在：" + configFile);
            }
            json = Files.readString(configFile, StandardCharsets.UTF_8);
        }

        String etag = "\"" + sha1(json) + "\"";
        if (etag.equals(ifNoneMatch)) {
            return notModified.eTag(etag).build();
        }
        return ResponseEntity.ok()
            // no-cache = 可以存，但每次用前回源校验（配合 ETag 就是 304 快路径）
            .cacheControl(CacheControl.noCache())
            .eTag(etag)
            .contentType(MediaType.APPLICATION_JSON)
            .body(json);
    }

    private static String sha1(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(md.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode());
        }
    }
}
