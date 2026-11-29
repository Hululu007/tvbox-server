package com.example.tvboxserver.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * APK 发布仓库：data/releases/metadata.json + data/releases/app-<versionCode>.apk。
 *
 * 参考 album-server 的做法：
 * - 每次发布把新 APK 存成独立文件，历史版本不覆盖（升级/回滚都要靠它）
 * - metadata.json 里记当前生效版本，回滚只是改这个指针（软回滚，不强迫已装高版本的用户降级）
 * - 发布/回滚后把当前版本复制成 data/app-latest.apk，静态资源处理器直接带 Range 提供下载
 */
@Component
public class ReleaseStore {

    private static final Logger log = LoggerFactory.getLogger(ReleaseStore.class);
    private static final DateTimeFormatter TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final ObjectMapper mapper;
    private final Path releasesDir;
    private final Path metadataFile;
    private final Path latestApk;

    public ReleaseStore(
        ObjectMapper mapper,
        @Value("${tvbox.data-dir}") String dataDir
    ) throws IOException {
        this.mapper = mapper;
        Path dir = Path.of(dataDir).toAbsolutePath().normalize();
        this.releasesDir = dir.resolve("releases");
        this.metadataFile = releasesDir.resolve("metadata.json");
        this.latestApk = dir.resolve("app-latest.apk");
        Files.createDirectories(releasesDir);
    }

    public synchronized ReleaseMetadata metadata() {
        if (!Files.isRegularFile(metadataFile)) {
            return ReleaseMetadata.empty();
        }
        try {
            ReleaseMetadata loaded = mapper.readValue(metadataFile.toFile(), ReleaseMetadata.class);
            if (loaded == null) return ReleaseMetadata.empty();
            List<Release> sorted = new ArrayList<>(loaded.releases() == null ? List.of() : loaded.releases());
            sorted.sort(Comparator.comparingInt(Release::versionCode).reversed());
            return new ReleaseMetadata(loaded.currentVersionCode(), sorted);
        } catch (RuntimeException e) {
            log.warn("metadata.json 解析失败，按空处理: {}", e.getMessage());
            return ReleaseMetadata.empty();
        }
    }

    public Optional<Release> current() {
        ReleaseMetadata meta = metadata();
        return meta.releases().stream()
            .filter(r -> r.versionCode() == meta.currentVersionCode())
            .findFirst();
    }

    /** 保存上传的 APK 并设为当前版本。 */
    public synchronized Release publish(
        InputStream content,
        int versionCode,
        String versionName,
        String changelog,
        boolean force
    ) throws IOException {
        if (versionCode <= 0) {
            throw new IllegalArgumentException("versionCode 必须是正整数");
        }
        ReleaseMetadata meta = metadata();
        if (meta.releases().stream().anyMatch(r -> r.versionCode() == versionCode)) {
            throw new IllegalArgumentException("版本 " + versionCode + " 已存在，换个 versionCode 或先删除它");
        }

        Path target = releasesDir.resolve("app-" + versionCode + ".apk");
        Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        String sha256 = sha256(target);
        long size = Files.size(target);
        Release release = new Release(
            versionCode,
            versionName == null || versionName.isBlank() ? String.valueOf(versionCode) : versionName.trim(),
            changelog == null ? "" : changelog.trim(),
            force,
            target.getFileName().toString(),
            size,
            sha256,
            TIME.format(Instant.now())
        );

        List<Release> releases = new ArrayList<>(meta.releases());
        releases.add(release);
        writeMetadata(new ReleaseMetadata(versionCode, releases));
        activateOnDisk(release);
        log.info("发布新版本: {} ({}) {} bytes sha256={}", versionCode, release.versionName(), size, sha256);
        return release;
    }

    /** 软回滚：只改下发的当前版本指针。 */
    public synchronized ReleaseMetadata activate(int versionCode) throws IOException {
        ReleaseMetadata meta = metadata();
        Release release = meta.releases().stream()
            .filter(r -> r.versionCode() == versionCode)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("没有版本 " + versionCode));
        writeMetadata(new ReleaseMetadata(versionCode, meta.releases()));
        activateOnDisk(release);
        log.info("切换当前版本到 {}", versionCode);
        return metadata();
    }

    /** 删除历史版本；当前生效的版本不允许删。 */
    public synchronized ReleaseMetadata delete(int versionCode) throws IOException {
        ReleaseMetadata meta = metadata();
        if (meta.currentVersionCode() == versionCode) {
            throw new IllegalStateException("不能删除当前生效版本 " + versionCode + "，先回滚到其它版本");
        }
        Release release = meta.releases().stream()
            .filter(r -> r.versionCode() == versionCode)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("没有版本 " + versionCode));
        List<Release> remain = new ArrayList<>(meta.releases());
        remain.remove(release);
        writeMetadata(new ReleaseMetadata(meta.currentVersionCode(), remain));
        runCatchingDelete(releasesDir.resolve(release.fileName()));
        log.info("删除历史版本 {}", versionCode);
        return metadata();
    }

    /** 把当前版本的 APK 复制成 app-latest.apk，交给静态资源处理器（自带 Range 支持）。 */
    private void activateOnDisk(Release release) throws IOException {
        Path source = releasesDir.resolve(release.fileName());
        if (!Files.isRegularFile(source)) {
            log.warn("当前版本文件缺失: {}", source);
            return;
        }
        Files.copy(source, latestApk, StandardCopyOption.REPLACE_EXISTING);
    }

    private void writeMetadata(ReleaseMetadata meta) throws IOException {
        Files.writeString(metadataFile, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(meta));
    }

    private void runCatchingDelete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("删除文件失败（留下孤儿文件，不影响功能）: {} {}", path, e.getMessage());
        }
    }

    private String sha256(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
