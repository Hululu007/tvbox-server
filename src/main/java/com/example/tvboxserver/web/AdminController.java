package com.example.tvboxserver.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 发布后台接口（参考 album-server）：
 * 上传 APK / 查看历史 / 软回滚 / 删除历史版本。
 *
 * 除 GET 列表外都要带 X-Upload-Secret 头，密钥来自 tvbox.upload-secret。
 * 这个服务现在挂在公网域名后面，所以鉴权必须是 fail-closed：
 * 没配密钥 = 管理接口整体禁用，而不是「没配就放行」。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    /** 合法 APK 是 zip：PK\x03\x04。用来挡住「把 json/图片当安装包传上来」。 */
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};
    private static final long MIN_APK_BYTES = 1024L * 1024;
    private static final long MAX_APK_BYTES = 128L * 1024 * 1024;

    private final ReleaseStore store;
    private final String secret;

    public AdminController(ReleaseStore store, @Value("${tvbox.upload-secret}") String secret) {
        this.store = store;
        this.secret = secret == null ? "" : secret.trim();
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
        String invalid = validateApk(file);
        if (invalid != null) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", invalid));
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

    /** 业务异常统一转 JSON：公网部署下不要把 500 + 堆栈吐给客户端。 */
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<?> onDomainError(RuntimeException e) {
        HttpStatus status = e instanceof IllegalStateException ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(java.util.Map.of("error", String.valueOf(e.getMessage())));
    }

    /** 体积 + zip 魔术字节校验，返回 null 表示通过。 */
    private String validateApk(MultipartFile file) throws IOException {
        long size = file.getSize();
        if (size < MIN_APK_BYTES || size > MAX_APK_BYTES) {
            return "APK 体积异常：" + size + " 字节（应在 1MB~128MB 之间）";
        }
        byte[] head = new byte[ZIP_MAGIC.length];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        }
        if (read < head.length || !Arrays.equals(head, ZIP_MAGIC)) {
            return "不是有效的 APK（缺少 zip 文件头），请确认上传的是安装包";
        }
        return null;
    }

    /** 常量时间比较密钥；没配置密钥时直接 403，绝不因为「没配置」而放行。 */
    private void checkSecret(String given) {
        if (secret.isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN, "服务端未配置 tvbox.upload-secret，管理接口已禁用"
            );
        }
        boolean same = MessageDigest.isEqual(
            secret.getBytes(StandardCharsets.UTF_8),
            String.valueOf(given).getBytes(StandardCharsets.UTF_8)
        );
        if (!same) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "X-Upload-Secret 不正确");
        }
    }
}
