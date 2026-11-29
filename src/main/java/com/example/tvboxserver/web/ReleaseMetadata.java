package com.example.tvboxserver.web;

import java.util.List;

/** data/releases/metadata.json 的结构：当前生效版本 + 全部历史版本。 */
public record ReleaseMetadata(
    int currentVersionCode,
    List<Release> releases
) {
    public static ReleaseMetadata empty() {
        return new ReleaseMetadata(0, List.of());
    }
}
