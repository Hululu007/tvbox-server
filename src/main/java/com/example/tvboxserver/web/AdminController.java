package com.example.tvboxserver.web;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 发布后台接口（参考 album-server）：
 * 上传 APK / 查看历史 / 软回滚 / 删除历史版本。
 * 除 GET 列表外都要带 X-Upload-Secret 头，密钥来自 tvbox.upload-secret。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final ReleaseStore store;
    private final String secret;

    public AdminController(ReleaseStore store, @Value("${tvbox.upload-secret}") String secret) {
        this.store = store;
        this.secret = secret;
    }

    @GetMapping("/releases")
    public ReleaseMetadata list(@RequestHeader(value = "X-Upload-Secret", required = false) String given) {
        checkSecret(given);
        return store.metadata();
    }

    @PostMapping("/upload")
    public ResponseEntity<?> upload(
        @RequestHeader(value = "X-Upload-Secret", required = false) String given,
        @RequestParam("file") MultipartFile file,
        @RequestParam("versionCode") int versionCode,
        @RequestParam(value = "versionName", defaultValue = "") String versionName,
        @RequestParam(value = "changelog", defaultValue = "") String changelog,
        @RequestParam(value = "force", defaultValue = "false") boolean force
    ) throws IOException {
        checkSecret(given);
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "文件为空"));
        }
        try (InputStream in = file.getInputStream()) {
            Release release = store.publish(in, versionCode, versionName, changelog, force);
            return ResponseEntity.ok(release);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/releases/{versionCode}/activate")
    public ReleaseMetadata activate(
        @RequestHeader(value = "X-Upload-Secret", required = false) String given,
        @PathVariable int versionCode
    ) throws IOException {
        checkSecret(given);
        return store.activate(versionCode);
    }

    @DeleteMapping("/releases/{versionCode}")
    public ReleaseMetadata delete(
        @RequestHeader(value = "X-Upload-Secret", required = false) String given,
        @PathVariable int versionCode
    ) throws IOException {
        checkSecret(given);
        return store.delete(versionCode);
    }

    private void checkSecret(String given) {
        if (secret != null && !secret.isBlank() && !secret.equals(given)) {
            throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "X-Upload-Secret 不正确"
            );
        }
    }
}
