package com.example.tvboxserver.web;

/**
 * 一个已发布的 APK 版本。
 * fileName 是 data/releases 下的真实文件名（带 versionCode，便于长期保留历史版本）。
 */
public record Release(
    int versionCode,
    String versionName,
    String changelog,
    boolean force,
    String fileName,
    long size,
    String sha256,
    String uploadedAt
) {
}
