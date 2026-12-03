package com.example.tvboxserver.aggregator;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 自建点播源（聚合层）配置，绑定 tvbox.aggregator.*。
 *
 * categories 是「源站 tid -> 我的一级分类」的映射：
 * 各个 CMS 站的 t=1 含义都不一样（有的电影、有的剧集），必须显式映射，
 * 否则 App 里「电影」分类会混进综艺。
 */
@ConfigurationProperties("tvbox.aggregator")
public record AggregatorProperties(
    boolean enabled,
    int pageSize,
    long detailTtlMinutes,
    List<SourceDef> sources
) {

    public AggregatorProperties {
        if (pageSize <= 0) pageSize = 24;
        if (detailTtlMinutes <= 0) detailTtlMinutes = 1440;
        if (sources == null) sources = List.of();
    }

    public record SourceDef(
        String key,
        String name,
        String api,
        String ua,
        Map<String, String> categories
    ) {}
}
