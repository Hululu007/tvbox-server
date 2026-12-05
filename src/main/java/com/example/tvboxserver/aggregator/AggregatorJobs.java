package com.example.tvboxserver.aggregator;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * M3：详情预热 + 播放地址巡检。
 *
 * 预热：列表接口不带集数，后台把「还没有集数」的片子按更新时间倒序补一批，
 *       用户点开时就能直接出线路（抓不到也没关系，详情接口仍会懒加载一次）。
 * 巡检：每天抽一批没检查过的播放地址探活，挂掉的集打 ok=false，详情里不再下发。
 */
@Component
public class AggregatorJobs {

    private static final Logger log = LoggerFactory.getLogger(AggregatorJobs.class);

    private final AggregatorProperties props;
    private final AggregatorRepo repo;
    private final CrawlService crawl;
    private final CmsClient client;

    public AggregatorJobs(AggregatorProperties props, AggregatorRepo repo, CrawlService crawl, CmsClient client) {
        this.props = props;
        this.repo = repo;
        this.crawl = crawl;
        this.client = client;
    }

    @Scheduled(
        initialDelayString = "${tvbox.aggregator.detail-warm-initial-ms:180000}",
        fixedDelayString = "${tvbox.aggregator.detail-warm-interval-ms:600000}"
    )
    public void warmDetails() {
        if (!props.enabled()) return;
        int budget = 12;
        List<Map<String, Object>> rows = repo.vodsWithoutEpisodes(budget);
        int ok = 0;
        for (Map<String, Object> r : rows) {
            String sid = String.valueOf(r.get("SID"));
            String vid = String.valueOf(r.get("VID"));
            if (crawl.syncDetail(sid, vid)) ok++;
        }
        if (!rows.isEmpty()) log.info("详情预热：候选 {} 条，成功 {} 条", rows.size(), ok);
    }

    @Scheduled(
        initialDelayString = "${tvbox.aggregator.check-initial-ms:300000}",
        fixedDelayString = "${tvbox.aggregator.check-interval-ms:86400000}"
    )
    public void checkPlayback() {
        if (!props.enabled()) return;
        int budget = 40;
        List<Map<String, Object>> rows = repo.sampleEpisodes(budget);
        int ok = 0;
        int bad = 0;
        for (Map<String, Object> r : rows) {
            String url = String.valueOf(r.get("URL"));
            if (url.isBlank() || url.startsWith("magnet:") || !url.startsWith("http")) {
                // 网盘/磁力这类不探活，直接标成未知（-2）
                repo.markEpisode(String.valueOf(r.get("SID")), String.valueOf(r.get("VID")),
                    String.valueOf(r.get("FLAG")), ((Number) r.get("IDX")).intValue(), true, -2);
                continue;
            }
            try {
                long ms = client.probe(url);
                repo.markEpisode(String.valueOf(r.get("SID")), String.valueOf(r.get("VID")),
                    String.valueOf(r.get("FLAG")), ((Number) r.get("IDX")).intValue(), true, (int) ms);
                ok++;
            } catch (Exception e) {
                repo.markEpisode(String.valueOf(r.get("SID")), String.valueOf(r.get("VID")),
                    String.valueOf(r.get("FLAG")), ((Number) r.get("IDX")).intValue(), false, -1);
                bad++;
            }
        }
        if (!rows.isEmpty()) log.info("播放地址巡检：抽检 {} 条，可用 {}，失效 {}", rows.size(), ok, bad);
    }
}
