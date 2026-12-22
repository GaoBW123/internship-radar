-- 岗位列表 keyset 分页：非空排序时间 + 复合索引。
-- 在 v0.1-base 的 job_posting 上执行；需要 MySQL 8.0 的生成列能力。
ALTER TABLE job_posting
  ADD COLUMN sort_time datetime
    GENERATED ALWAYS AS (COALESCE(publish_time, first_seen_at)) STORED
    AFTER first_seen_at,
  ADD KEY idx_job_status_sort (status, sort_time DESC, id DESC),
  ADD KEY idx_job_company_status_sort (company_code, status, sort_time DESC, id DESC),
  ADD KEY idx_job_company_type_status_sort (company_code, job_type, status, sort_time DESC, id DESC);
