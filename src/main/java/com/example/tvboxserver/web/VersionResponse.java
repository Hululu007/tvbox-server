package com.example.tvboxserver.web;

/**
 * GET /api/version 的响应体。
 *
 * apkUrl 用绝对地址（由 tvbox.public-base-url 拼出来），App 端直接下载，
 * 避免相对路径拼接出错。sha256/size 是给客户端做完整性校验用的：
 * 服务端在 /admin 上传时就已经算过哈希，不下发等于白算。
 */
public record VersionResponse(
    int versionCode,
    String versionName,
    String apkUrl,
    String changelog,
    boolean forceUpdate,
    String sha256,
    long size
) {
}
