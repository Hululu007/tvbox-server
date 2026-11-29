package com.example.tvboxserver.web;

/**
 * GET /api/version 的响应体。
 * apkUrl 用绝对地址，App 端直接下载，避免相对路径拼接出错。
 */
public record VersionResponse(
    int versionCode,
    String versionName,
    String apkUrl,
    String changelog,
    boolean forceUpdate
) {
}
