
/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `crawl_run_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `crawl_run_log` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `company_code` varchar(32) NOT NULL COMMENT '公司编码：BAIDU / NETEASE',
  `trigger_type` varchar(16) NOT NULL COMMENT '触发方式：SCHEDULED / MANUAL',
  `status` varchar(16) NOT NULL COMMENT 'RUNNING / SUCCESS / PARTIAL_FAIL / FAILED',
  `fetched_count` int unsigned NOT NULL DEFAULT '0' COMMENT '本次拉取原始岗位数',
  `inserted_count` int unsigned NOT NULL DEFAULT '0' COMMENT '本次新增岗位数',
  `updated_count` int unsigned NOT NULL DEFAULT '0' COMMENT '本次指纹变更岗位数',
  `offlined_count` int unsigned NOT NULL DEFAULT '0' COMMENT '本次确认下线岗位数',
  `duration_ms` int unsigned NOT NULL DEFAULT '0' COMMENT '采集总耗时(ms)',
  `error_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归类错误码（如 HTTP_403 / PARSE_ERROR / TIMEOUT）',
  `error_msg` varchar(1000) NOT NULL DEFAULT '' COMMENT '异常详情',
  `started_at` datetime NOT NULL COMMENT '开始时间',
  `finished_at` datetime DEFAULT NULL COMMENT '结束时间',
  PRIMARY KEY (`id`),
  KEY `idx_company_started` (`company_code`,`started_at` DESC),
  KEY `idx_status_started` (`status`,`started_at` DESC)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='官网采集批次运行日志表';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `delivery_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `delivery_record` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `idempotency_key` varchar(128) NOT NULL COMMENT '唯一幂等键：MVP用 u{uid}:j{jid}:{hash前12位}，聚合用 u{uid}:b{batchNo}',
  `user_id` bigint unsigned NOT NULL COMMENT '用户ID',
  `rule_id` int unsigned NOT NULL COMMENT '命中的规则ID',
  `job_ids` json NOT NULL COMMENT '推送涵盖的岗位ID数组，如 [101] 或聚合批次 [101,102]',
  `channel` varchar(16) NOT NULL COMMENT '触达渠道：FEISHU / EMAIL / WEBHOOK',
  `notify_target` varchar(512) NOT NULL COMMENT '实际推送目标',
  `payload_summary` varchar(512) NOT NULL DEFAULT '' COMMENT '推送摘要（便于排查）',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / SUCCESS / FAILED / DEAD',
  `retry_count` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '已重试次数',
  `next_retry_at` datetime DEFAULT NULL COMMENT '下次退避重试时间',
  `error_msg` varchar(512) NOT NULL DEFAULT '' COMMENT '失败原因摘要',
  `sent_at` datetime DEFAULT NULL COMMENT '实际触达成功时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_idempotency_key` (`idempotency_key`),
  KEY `idx_user_created` (`user_id`,`created_at` DESC),
  KEY `idx_status_next_retry` (`status`,`next_retry_at`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通知触达幂等与审计记录表';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `digest_candidate`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `digest_candidate` (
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
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='规则匹配候选人/待汇总岗位';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `job_posting`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `job_posting` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键，同时作为游标分页 cursorId',
  `company_code` varchar(32) NOT NULL COMMENT '公司编码：BAIDU / NETEASE',
  `external_job_id` varchar(128) NOT NULL COMMENT '官网原始岗位ID',
  `title` varchar(255) NOT NULL COMMENT '岗位名称',
  `department` varchar(128) NOT NULL DEFAULT '' COMMENT '事业部/部门（如网易雷火、百度MEG等）',
  `job_type` varchar(16) NOT NULL COMMENT '招聘类型：INTERN(实习) / CAMPUS(校招)',
  `category` varchar(64) NOT NULL DEFAULT '' COMMENT '岗位大类（研发/算法/测试/安全/数据等）',
  `city_display` varchar(128) NOT NULL DEFAULT '' COMMENT '展示用城市串（如 北京,上海）',
  `cities` json NOT NULL COMMENT '标准化城市数组，如 ["北京","上海"]，适配多城市岗位',
  `tech_tags` json NOT NULL COMMENT '清洗后的技术栈标签数组，如 ["java","python","agent"]',
  `description` mediumtext COMMENT '岗位职责原文',
  `requirement` mediumtext COMMENT '任职要求原文',
  `apply_url` varchar(512) NOT NULL COMMENT '官网直达投递链接',
  `publish_time` datetime DEFAULT NULL COMMENT '官网标注发布/更新时间',
  `content_hash` char(64) NOT NULL COMMENT 'SHA-256内容指纹（title+cities+desc+req）',
  `status` varchar(16) NOT NULL DEFAULT 'ONLINE' COMMENT '状态：ONLINE / OFFLINE',
  `first_seen_at` datetime NOT NULL COMMENT '首次抓取发现时间',
  `last_seen_at` datetime NOT NULL COMMENT '最近一次探测到在线的时间',
  `miss_count` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '连续未探测次数，达到阈值置为OFFLINE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_company_ext_id` (`company_code`,`external_job_id`),
  KEY `idx_status_id` (`status`,`id` DESC),
  KEY `idx_status_company_type_id` (`status`,`company_code`,`job_type`,`id` DESC),
  KEY `idx_company_status_miss` (`company_code`,`status`,`miss_count`)
) ENGINE=InnoDB AUTO_INCREMENT=377 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='大厂校招与实习岗位主表';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `outbox_message`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `outbox_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `event_id` varchar(64) NOT NULL COMMENT '全局唯一事件ID（UUID/雪花ID）',
  `event_type` varchar(32) NOT NULL COMMENT '事件类型：JOB_CHANGED / NOTIFY_DISPATCH',
  `exchange_name` varchar(64) NOT NULL COMMENT '目标RabbitMQ交换机',
  `routing_key` varchar(64) NOT NULL COMMENT '目标RoutingKey',
  `payload` json NOT NULL COMMENT '精简消息体（仅传ID/摘要，不塞大段JD）',
  `status` varchar(16) NOT NULL DEFAULT 'NEW' COMMENT 'NEW / SENT / FAILED',
  `retry_count` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '补发重试次数',
  `next_retry_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下次扫表补发时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_status_next_retry` (`status`,`next_retry_at`)
) ENGINE=InnoDB AUTO_INCREMENT=385 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='可靠消息本地发件箱表';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `subscriber`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `subscriber` (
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
  KEY `idx_subscriber_status_updated` (`status`,`updated_at`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='邮件订阅者（免账号登录，邮件 token 管理）';
/*!40101 SET character_set_client = @saved_cs_client */;
DROP TABLE IF EXISTS `subscription_rule`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `subscription_rule` (
  `id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '32位无符号自增ID，二期直接映射为RoaringBitmap位偏移',
  `user_id` bigint unsigned NOT NULL COMMENT '用户ID（MVP可先固定自用ID=1）',
  `rule_name` varchar(64) NOT NULL COMMENT '规则名称，如 百度网易Java与Agent实习',
  `companies` json NOT NULL COMMENT '关注公司编码，空数组[]表示不限，如 ["BAIDU","NETEASE"]',
  `job_types` json NOT NULL COMMENT '关注类型，如 ["INTERN"]',
  `cities` json NOT NULL COMMENT '关注城市，空数组[]表示不限，如 ["南京","上海","杭州"]',
  `include_tags` json NOT NULL COMMENT '关注技术栈标签（命中其一即可），如 ["java","agent","llm"]',
  `exclude_words` json NOT NULL COMMENT '排除关键词（标题或正文命中即过滤），如 ["前端","测试","外包"]',
  `notify_channel` varchar(16) NOT NULL COMMENT '触达渠道：FEISHU / EMAIL / WEBHOOK',
  `notify_target` varchar(512) NOT NULL COMMENT 'Webhook URL 或 接收邮箱',
  `agg_window_sec` int unsigned NOT NULL DEFAULT '0' COMMENT '聚合窗口秒数（MVP=0立即推，二期可设300s防骚扰聚合）',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否启用：1启用 / 0停用',
  `version` int unsigned NOT NULL DEFAULT '1' COMMENT '规则版本号，用于二期双缓冲热更新与校验',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_enabled` (`user_id`,`enabled`),
  KEY `idx_enabled_version` (`enabled`,`version`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户岗位订阅规则表';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

