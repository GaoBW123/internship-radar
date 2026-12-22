-- 管理端采集记录按开始时间倒序查询，按需增加索引，避免记录增长后全表排序。
ALTER TABLE crawl_run_log
  ADD KEY idx_crawl_run_started (started_at DESC, id DESC);
