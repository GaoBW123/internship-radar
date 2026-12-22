-- 规则匹配产生的待汇总岗位，用于 09:00 / 13:00 / 18:00 的固定汇总发送。
-- 同一个 rule_id + job_id 只保留一条，避免 RabbitMQ 重复消费导致重复触达。
CREATE TABLE IF NOT EXISTS `digest_candidate` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `rule_id` int unsigned NOT NULL,
  `user_id` bigint unsigned NOT NULL,
  `job_id` bigint unsigned NOT NULL,
  `matched_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待汇总 / DISPATCHED 已生成投递',
  `delivery_id` bigint unsigned DEFAULT NULL COMMENT '对应的 delivery_record.id',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_digest_candidate_rule_job` (`rule_id`,`job_id`),
  KEY `idx_digest_candidate_status_rule` (`status`,`rule_id`),
  KEY `idx_digest_candidate_job` (`job_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='规则匹配候选人/待汇总岗位';
