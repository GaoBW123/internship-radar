-- 可靠性基线 A：200 个岗位 × 2 条重复 JOB_CHANGED = 400 条 outbox 消息。
-- 仅用于 internship_radar_bench；需先执行 seed-baseline.sql。
DELETE FROM outbox_message WHERE event_id LIKE 'bench-dup-job-%';

INSERT INTO outbox_message
  (event_id, event_type, exchange_name, routing_key, payload, status, retry_count, next_retry_at)
SELECT
  CONCAT('bench-dup-job-', j.id, '-', d.copy),
  'JOB_CHANGED',
  'radar.job.exchange',
  'job.changed',
  JSON_OBJECT(
    'jobId', j.id,
    'action', 'BENCH_DUPLICATE',
    'companyCode', j.company_code,
    'contentHash', j.content_hash
  ),
  'NEW',
  0,
  NOW()
FROM job_posting j
CROSS JOIN (SELECT 1 AS copy UNION ALL SELECT 2 AS copy) d
WHERE j.id BETWEEN 9001 AND 9200;

SELECT COUNT(*) AS duplicateJobMessages
FROM outbox_message
WHERE event_id LIKE 'bench-dup-job-%';
