package com.example.tvboxserver.aggregator;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 源站 HTTP 客户端：统一超时/UA，返回解析好的 JSON。 */
@Component
public class CmsClient {

    private static final String DEFAULT_UA = "okhttp/4.12.0";

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private final ObjectMapper mapper;

    public CmsClient(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** M3：播放地址探活，返回毫秒；抛异常表示不可用。 */
    public long probe(String url) throws Exception {
        HttpRequest head = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(6))
            .method("HEAD", HttpRequest.BodyPublishers.noBody())
            .build();
        long started = System.currentTimeMillis();
        HttpResponse<Void> response = http.send(head, HttpResponse.BodyHandlers.discarding());
        int code = response.statusCode();
        if (code >= 200 && code < 400) return System.currentTimeMillis() - started;
        // 有的源站不支持 HEAD：退回 GET 只取 1 字节
        HttpRequest get = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(6))
            .header("Range", "bytes=0-0")
            .GET()
            .build();
        long started2 = System.currentTimeMillis();
        HttpResponse<String> r2 = http.send(get, HttpResponse.BodyHandlers.ofString());
        if (r2.statusCode() >= 200 && r2.statusCode() < 400) return System.currentTimeMillis() - started2;
        throw new IllegalStateException("HTTP " + code + "/" + r2.statusCode());
    }

    public JsonNode getJson(String url, String ua) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(12))
            .header("User-Agent", ua == null || ua.isBlank() ? DEFAULT_UA : ua)
            .header("Accept", "application/json,text/plain,*/*")
            .GET()
            .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + response.statusCode() + " " + url);
        }
        String body = response.body();
        if (body == null || body.isBlank()) throw new IllegalStateException("空响应 " + url);
        if (body.startsWith("<")) throw new IllegalStateException("返回了 HTML，不是接口：" + url);
        return mapper.readTree(body);
    }
}
