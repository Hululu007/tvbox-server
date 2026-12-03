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
