-- 订阅者表：公开用户不登录，通过邮件确认链接中的 token 管理订阅
-- id 同时作为 subscription_rule.user_id；user_id=1 保留给现有管理员自用规则
CREATE TABLE IF NOT EXISTS `subscriber` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '订阅者ID，同时作为 subscription_rule.user_id',
  `email` varchar(255) NOT NULL COMMENT '订阅邮箱，统一转为小写',
  `token` varchar(64) NOT NULL COMMENT '确认 / 管理订阅使用的随机 token',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待确认 / ACTIVE 已确认 / UNSUBSCRIBED 已退订',
  `token_expires_at` datetime DEFAULT NULL COMMENT '待确认 token 过期时间',
  `confirmed_at` datetime DEFAULT NULL,
  `unsubscribed_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subscriber_email` (`email`),
  UNIQUE KEY `uk_subscriber_token` (`token`),
  KEY `idx_subscriber_status_updated` (`status`, `updated_at`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='邮件订阅者（免账号登录，邮件 token 管理）';
