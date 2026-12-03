-- 自建点播源（聚合层）表结构；H2 文件库，容器里落在 /app/data
CREATE TABLE IF NOT EXISTS src (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  k VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(80),
  api VARCHAR(300),
  ua VARCHAR(200)
);

-- 对 App 暴露的一级分类
CREATE TABLE IF NOT EXISTS cat (
  k VARCHAR(40) PRIMARY KEY,
  name VARCHAR(60) NOT NULL,
  sort INT DEFAULT 0
);

-- 源站分类 tid -> 我的分类 k
CREATE TABLE IF NOT EXISTS src_cat (
  src VARCHAR(40) NOT NULL,
  tid VARCHAR(40) NOT NULL,
  cat VARCHAR(40) NOT NULL,
  PRIMARY KEY (src, tid)
);

CREATE TABLE IF NOT EXISTS vod (
  sid VARCHAR(40) NOT NULL,
  vid VARCHAR(80) NOT NULL,
  name VARCHAR(200),
  pic VARCHAR(600),
  content CLOB,
  actor VARCHAR(600),
  yr VARCHAR(10),
  area VARCHAR(40),
  remarks VARCHAR(200),
  cat VARCHAR(40),
  typ VARCHAR(60),
  upd BIGINT,
  fetched BIGINT,
  PRIMARY KEY (sid, vid)
);
CREATE INDEX IF NOT EXISTS ix_vod_cat ON vod (cat, upd DESC);
CREATE INDEX IF NOT EXISTS ix_vod_yr ON vod (yr, area);

CREATE TABLE IF NOT EXISTS ep (
  sid VARCHAR(40) NOT NULL,
  vid VARCHAR(80) NOT NULL,
  flag VARCHAR(60) NOT NULL,
  idx INT NOT NULL,
  name VARCHAR(120),
  url VARCHAR(1000),
  PRIMARY KEY (sid, vid, flag, idx)
);

CREATE TABLE IF NOT EXISTS crawl_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  src VARCHAR(40),
  act VARCHAR(20),
  ok BOOLEAN,
  status INT,
  cost BIGINT,
  at BIGINT,
  err VARCHAR(300)
);
