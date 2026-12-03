package com.example.tvboxserver.web;

import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * GET /api/version：优先返回 /admin 发布仓库里的当前版本，
 * 仓库为空时回退到 application.yml / 环境变量里的版本号。
 */
@RestController
@RequestMapping("/api")
public class VersionController {

    private final VersionProperties version;
    private final ReleaseStore releases;
    private final String publicBaseUrl;

    public VersionController(
        VersionProperties version,
        ReleaseStore releases,
        @Value("${tvbox.public-base-url:}") String publicBaseUrl
    ) {
        this.version = version;
        this.releases = releases;
        this.publicBaseUrl = publicBaseUrl == null ? "" : publicBaseUrl.trim();
    }

    @GetMapping("/version")
    public ResponseEntity<VersionResponse> version() {
        String apkUrl = apkUrl();
        VersionResponse body = releases.current()
            .map(r -> new VersionResponse(
                r.versionCode(),
                r.versionName(),
                apkUrl,
                r.changelog(),
                r.force(),
                r.sha256(),
                r.size()
            ))
            .orElseGet(() -> new VersionResponse(
                version.code(),
                version.name(),
                apkUrl,
                version.changelog(),
                version.force(),
                "",
                0L
            ));
        // 发布/回滚要能立刻生效，但又不想让每台电视都打到源站：给 60 秒公共缓存就够。
        return ResponseEntity.ok()
            .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS).cachePublic())
            .body(body);
    }

    /**
     * 下载地址必须是「电视真正能访问到的地址」。
     *
     * 部署在 Caddy/Nginx/Traefik 反代后面时，fromCurrentContextPath() 拿到的是容器内地址
     * （http://tvbox-server:8002 或 http://127.0.0.1:8002），电视端/公网根本连不上，
     * 所以优先用显式配置的 tvbox.public-base-url（HTTPS 域名），没配才退回请求上下文。
     */
    private String apkUrl() {
        String base = publicBaseUrl.isBlank()
            ? ServletUriComponentsBuilder.fromCurrentContextPath().toUriString()
            : publicBaseUrl;
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/downloads/app-latest.apk";
    }
}
