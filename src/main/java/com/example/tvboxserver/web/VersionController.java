package com.example.tvboxserver.web;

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

    public VersionController(VersionProperties version, ReleaseStore releases) {
        this.version = version;
        this.releases = releases;
    }

    @GetMapping("/version")
    public VersionResponse version() {
        String apkUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/downloads/app-latest.apk")
            .toUriString();
        return releases.current()
            .map(r -> new VersionResponse(
                r.versionCode(),
                r.versionName(),
                apkUrl,
                r.changelog(),
                r.force()
            ))
            .orElseGet(() -> new VersionResponse(
                version.code(),
                version.name(),
                apkUrl,
                version.changelog(),
                version.force()
            ));
    }
}
