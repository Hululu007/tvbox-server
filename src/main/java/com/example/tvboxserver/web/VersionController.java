package com.example.tvboxserver.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
public class VersionController {

    private final VersionProperties version;

    public VersionController(VersionProperties version) {
        this.version = version;
    }

    @GetMapping("/version")
    public VersionResponse version() {
        String apkUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/downloads/app-latest.apk")
            .toUriString();
        return new VersionResponse(
            version.code(),
            version.name(),
            apkUrl,
            version.changelog(),
            version.force()
        );
    }
}
