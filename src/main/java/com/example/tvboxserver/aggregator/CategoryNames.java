package com.example.tvboxserver.aggregator;

import java.util.Map;

/** 一级分类的中文名（源站分类名拿不到统一时兜底）。 */
final class CategoryNames {

    private static final Map<String, String> NAMES = Map.of(
        "movie", "电影",
        "tv", "电视剧",
        "variety", "综艺",
        "anime", "动漫",
        "short", "短剧",
        "doc", "纪录片",
        "other", "其他"
    );

    private CategoryNames() {}

    static String of(String cat, String fallback) {
        String name = NAMES.get(cat);
        return name != null ? name : (fallback == null || fallback.isBlank() ? cat : fallback);
    }
}
