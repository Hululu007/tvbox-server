package com.example.tvboxserver.aggregator;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * 采集：按需把源站数据搬进本地库（M1 先做「用到才抓」）。
 * 分类映射来自 AggregatorProperties.sources[].categories（源站 tid -> 我的分类）。
 */
@Service
public class CrawlService {

    private static final Logger log = LoggerFactory.getLogger(CrawlService.class);

    /** 搜索时等源站的总预算：超过就先返回库里已有的结果，慢的那批稍后自己入库。 */
    private static final long SEARCH_BUDGET_MS = 3_000L;

    private final AggregatorProperties props;
    private final AggregatorRepo repo;
    private final CmsClient client;
    private volatile boolean sourcesSaved = false;

    /** 搜索专用线程池：多个源并发，谁慢谁超时，不再串行等三家。 */
    private final ExecutorService searchPool = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "agg-search");
        t.setDaemon(true);
        return t;
    });

    public CrawlService(AggregatorProperties props, AggregatorRepo repo, CmsClient client) {
        this.props = props;
        this.repo = repo;
        this.client = client;
    }

    public AggregatorProperties.SourceDef source(String key) {
        return props.sources().stream().filter(s -> s.key().equals(key)).findFirst().orElse(null);
    }

    private void ensureSourcesSaved() {
        if (sourcesSaved) return;
        props.sources().forEach(repo::saveSource);
        sourcesSaved = true;
    }

    /** 拉每个源的 class 列表，建好分类与映射。 */
    public void syncCategories() {
        ensureSourcesSaved();
        for (AggregatorProperties.SourceDef s : props.sources()) {
            try {
                JsonNode root = client.getJson(s.api() + "?ac=list", s.ua());
                JsonNode classes = root.get("class");
                if (classes == null || !classes.isArray()) continue;
                List<String[]> cats = new ArrayList<>();
                for (JsonNode c : classes) {
                    String tid = c.path("type_id").asString("");
                    String name = c.path("type_name").asString("");
                    if (tid.isBlank() || name.isBlank()) continue;
                    String cat = s.categories() == null ? "other" : s.categories().getOrDefault(tid, "other");
                    cats.add(new String[]{cat, CategoryNames.of(cat, name)});
                    repo.saveSourceCat(s.key(), tid, cat);
                }
                repo.saveCategories(cats);
                repo.markOk(s.key());
            } catch (Exception e) {
                repo.markErr(s.key(), e.getMessage());
                log.warn("同步分类失败 {}: {}", s.key(), e.getMessage());
            }
        }
    }

    /** 某个分类的一页：所有映射到该分类的源并行抓（M1 顺序抓，量小）。 */
    public void syncList(String cat, int page, Map<String, String> filters) {
        syncCategories();
        for (AggregatorProperties.SourceDef s : props.sources()) {
            if (s.categories() == null) continue;
            if (repo.isCooling(s.key())) continue;
            for (Map.Entry<String, String> e : s.categories().entrySet()) {
                if (!e.getValue().equals(cat)) continue;
                try {
                    String url = s.api() + "?ac=videolist&t=" + enc(e.getKey()) + "&pg=" + page;
                    if (filters != null) {
                        if (notBlank(filters.get("area"))) url += "&area=" + enc(filters.get("area"));
                        if (notBlank(filters.get("year"))) url += "&year=" + enc(filters.get("year"));
                    }
                    JsonNode root = client.getJson(url, s.ua());
                    saveList(s, root, cat);
                    repo.markOk(s.key());
                } catch (Exception ex) {
                    repo.markErr(s.key(), ex.getMessage());
                    log.warn("抓列表失败 {}/{}: {}", s.key(), cat, ex.getMessage());
                }
            }
        }
    }

    public boolean syncDetail(String sid, String vid) {
        AggregatorProperties.SourceDef s = source(sid);
        if (s == null) return false;
        try {
            JsonNode root = client.getJson(s.api() + "?ac=detail&ids=" + enc(vid), s.ua());
            JsonNode list = root.get("list");
            if (list == null || !list.isArray() || list.isEmpty()) return false;
            saveDetail(s, list.get(0));
            repo.markOk(s.key());
            return true;
        } catch (Exception e) {
            repo.markErr(sid, e.getMessage());
            log.warn("抓详情失败 {}/{}: {}", sid, vid, e.getMessage());
            return false;
        }
    }

    public void syncSearch(String keyword) {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (AggregatorProperties.SourceDef s : props.sources()) {
            if (repo.isCooling(s.key())) continue;
            futures.add(CompletableFuture
                .runAsync(() -> searchOne(s, keyword), searchPool)
                .orTimeout(SEARCH_BUDGET_MS, TimeUnit.MILLISECONDS)
                .exceptionally(e -> null));
        }
        if (futures.isEmpty()) return;
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.warn("并发搜索收尾异常: {}", e.getMessage());
        }
    }

    private void searchOne(AggregatorProperties.SourceDef s, String keyword) {
        try {
            JsonNode root = client.getJson(s.api() + "?ac=detail&wd=" + enc(keyword), s.ua());
            String cat = s.categories() == null || s.categories().isEmpty()
                ? "other"
                : s.categories().values().iterator().next();
            saveList(s, root, cat);
            repo.markOk(s.key());
        } catch (Exception e) {
            log.warn("搜索失败 {}: {}", s.key(), e.getMessage());
            repo.markErr(s.key(), e.getMessage());
        }
    }

    private void saveList(AggregatorProperties.SourceDef s, JsonNode root, String cat) {
        JsonNode list = root.get("list");
        if (list == null || !list.isArray()) return;
        for (JsonNode v : list) {
            String vid = v.path("vod_id").asString("");
            if (vid.isBlank()) continue;
            repo.upsertVod(
                s.key(), vid,
                v.path("vod_name").asString(""),
                v.path("vod_pic").asString(""),
                null,
                v.path("vod_actor").asString(""),
                v.path("vod_year").asString(""),
                v.path("vod_area").asString(""),
                v.path("vod_remarks").asString(""),
                cat,
                v.path("type_name").asString(""),
                System.currentTimeMillis()
            );
        }
    }

    private void saveDetail(AggregatorProperties.SourceDef s, JsonNode v) {
        String vid = v.path("vod_id").asString("");
        if (vid.isBlank()) return;
        String from = v.path("vod_play_from").asString("");
        String urls = v.path("vod_play_url").asString("");
        String cat = s.categories() == null || s.categories().isEmpty()
            ? "other"
            : s.categories().values().iterator().next();
        repo.upsertVod(
            s.key(), vid,
            v.path("vod_name").asString(""),
            v.path("vod_pic").asString(""),
            v.path("vod_content").asString(v.path("vod_blurb").asString("")),
            v.path("vod_actor").asString(v.path("vod_actors").asString("")),
            v.path("vod_year").asString(""),
            v.path("vod_area").asString(""),
            v.path("vod_remarks").asString(""),
            cat,
            v.path("type_name").asString(""),
            System.currentTimeMillis()
        );
        repo.replaceEpisodes(s.key(), vid, splitEpisodes(from, urls));
    }

    /** vod_play_from = "线路1$$$线路2"；vod_play_url = "第1集$url#第2集$url$$$..." */
    static List<Object[]> splitEpisodes(String from, String urls) {
        List<Object[]> out = new ArrayList<>();
        if (urls == null || urls.isBlank()) return out;
        String[] flags = (from == null || from.isBlank() ? "线路1" : from).split("\\$\\$\\$");
        String[] blocks = urls.split("\\$\\$\\$");
        for (int f = 0; f < blocks.length; f++) {
            String flag = f < flags.length ? flags[f] : "线路" + (f + 1);
            String[] items = blocks[f].split("#");
            for (int i = 0; i < items.length; i++) {
                String item = items[i];
                if (item.isBlank()) continue;
                int dollar = item.indexOf('$');
                String name = dollar > 0 ? item.substring(0, dollar) : ("第" + (i + 1) + "集");
                String url = dollar > 0 ? item.substring(dollar + 1) : item;
                if (url.isBlank()) continue;
                out.add(new Object[]{flag, i, name, url});
            }
        }
        return out;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
