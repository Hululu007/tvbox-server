package com.example.tvboxserver.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 版本信息绑定 tvbox.version.*。
 * Spring Boot 4 用 jakarta.* 全栈，record 由 Jackson 3 序列化成 JSON。
 */
@ConfigurationProperties(prefix = "tvbox.version")
public record VersionProperties(
    int code,
    String name,
    String changelog,
    boolean force
) {
}
