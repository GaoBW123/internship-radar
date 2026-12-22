-- 可靠性基线 B：50 条重复 NOTIFY_DISPATCH 指向同一个待发送 Webhook 投递。
-- 先启动本地 mock_webhook.py（默认 19101/ok），并确保 bench 实例连接 radar-bench vhost。
-- 仅用于 internship_radar_bench。
DELETE FROM outbox_message WHERE event_id LIKE 'bench-dup-notify-%';
DELETE FROM delivery_record WHERE idempotency_key = 'bench-notify-duplicate';
DELETE FROM subscription_rule WHERE id = 2001;

INSERT INTO subscription_rule
  (id, user_id, rule_name, companies, job_types, cities, include_tags, exclude_words,
   notify_channel, notify_target, agg_window_sec, enabled, version, created_at, updated_at)
VALUES
  (2001, 10001, 'bench-notify-duplicate',
   JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(),
   'WEBHOOK', 'http://127.0.0.1:19101/ok', 0, 1, 1, NOW(), NOW());

INSERT INTO delivery_record
  (idempotency_key, user_id, rule_id, job_ids, channel, notify_target, payload_summary,
   status, retry_count, created_at, updated_at)
VALUES
  ('bench-notify-duplicate', 10001, 2001, JSON_ARRAY(9001), 'WEBHOOK',
   'http://127.0.0.1:19101/ok', 'bench duplicate dispatch', 'PENDING', 0, NOW(), NOW());

SET @bench_delivery_id = LAST_INSERT_ID();

DROP TEMPORARY TABLE IF EXISTS bench_reliability_seq;
CREATE TEMPORARY TABLE bench_reliability_seq (n INT NOT NULL, PRIMARY KEY (n));
INSERT INTO bench_reliability_seq (n)
SELECT a.d + 10 * b.d + 1
FROM (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
      UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) a
CROSS JOIN (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4) b;

INSERT INTO outbox_message
  (event_id, event_type, exchange_name, routing_key, payload, status, retry_count, next_retry_at)
SELECT
  CONCAT('bench-dup-notify-', n),
  'NOTIFY_DISPATCH',
  'radar.notify.exchange',
  'notify.dispatch',
  JSON_OBJECT('deliveryId', @bench_delivery_id),
  'NEW',
  0,
  NOW()
FROM bench_reliability_seq
WHERE n <= 50;

SELECT @bench_delivery_id AS deliveryId, COUNT(*) AS duplicateNotifyMessages
FROM outbox_message
WHERE event_id LIKE 'bench-dup-notify-%';
