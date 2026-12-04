package com.example.tvboxserver.aggregator;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * M2：定时增量。每轮把每个一级分类的前 [pages] 页从各源重抓一遍
 * （upsert，不会重复入库），让 App 打开时基本不用等网络。
 */
@Component
public class AggregatorScheduler {

    private static final Logger log = LoggerFactory.getLogger(AggregatorScheduler.class);

    private final AggregatorProperties props;
    private final AggregatorRepo repo;
    private final CrawlService crawl;

    public AggregatorScheduler(AggregatorProperties props, AggregatorRepo repo, CrawlService crawl) {
        this.props = props;
        this.repo = repo;
        this.crawl = crawl;
    }

    @Scheduled(
        initialDelayString = "${tvbox.aggregator.crawl-initial-delay-ms:120000}",
        fixedDelayString = "${tvbox.aggregator.crawl-interval-ms:1800000}"
    )
    public void warm() {
        if (!props.enabled()) return;
        long started = System.currentTimeMillis();
        int cats = 0;
        int pages = 0;
        for (Map<String, Object> c : repo.categories()) {
            String key = String.valueOf(c.get("K"));
            cats++;
            for (int page = 1; page <= 2; page++) {
                crawl.syncList(key, page, Map.of());
                pages++;
            }
        }
        log.info("增量预热完成：{} 个分类 / {} 页，用时 {} ms", cats, pages, System.currentTimeMillis() - started);
    }
}
