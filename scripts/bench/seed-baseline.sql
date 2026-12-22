-- 实习雷达 v0.1 baseline 数据集：10000 个岗位、1000 条启用规则、1000 个订阅者、1 条 catch-all 规则。
-- 仅用于 internship_radar_bench 独立库；依赖 sql/000_schema.sql 先建表。
SET NAMES utf8mb4;

-- 用 4 位十进制数表生成 1..10000，避免依赖递归 CTE 深度配置。
DROP TEMPORARY TABLE IF EXISTS bench_seq;
CREATE TEMPORARY TABLE bench_seq (
  n INT NOT NULL,
  PRIMARY KEY (n)
);

INSERT INTO bench_seq (n)
SELECT a.d + 10 * b.d + 100 * c.d + 1000 * e.d + 1
FROM (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
      UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) a
CROSS JOIN (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
            UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) b
CROSS JOIN (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
            UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) c
CROSS JOIN (SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
            UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) e;

-- 1000 个 ACTIVE 订阅者，订阅者 ID 从 10001 开始，与规则 user_id 对应。
INSERT INTO subscriber
  (id, email, token, status, token_expires_at, confirmed_at, unsubscribed_at, created_at, updated_at)
SELECT
  10000 + n,
  CONCAT('bench-sub-', n, '@bench.local'),
  SHA2(CONCAT('bench-token-', n), 256),
  'ACTIVE',
  NULL,
  DATE_SUB(NOW(), INTERVAL 2 DAY),
  NULL,
  DATE_SUB(NOW(), INTERVAL 2 DAY),
  NOW()
FROM bench_seq
WHERE n <= 1000;

-- 1000 条带过滤条件的启用规则：公司、类型、城市、单标签、部分排除词。
INSERT INTO subscription_rule
  (id, user_id, rule_name, companies, job_types, cities, include_tags, exclude_words,
   notify_channel, notify_target, agg_window_sec, enabled, version, created_at, updated_at)
SELECT
  n,
  10000 + n,
  CONCAT('bench-rule-', n),
  IF(MOD(n, 2) = 0, JSON_ARRAY('BAIDU'), JSON_ARRAY('NETEASE')),
  IF(MOD(n, 10) < 7, JSON_ARRAY('INTERN'), JSON_ARRAY('INTERN', 'CAMPUS')),
  JSON_ARRAY(ELT(MOD(n - 1, 6) + 1, '北京', '上海', '深圳', '杭州', '南京', '广州')),
  JSON_ARRAY(ELT(MOD(n - 1, 8) + 1, 'java', 'python', 'agent', 'rag', 'ai', 'go', '数据', '算法')),
  CASE MOD(n, 5)
    WHEN 0 THEN JSON_ARRAY('外包')
    WHEN 1 THEN JSON_ARRAY('测试')
    WHEN 2 THEN JSON_ARRAY('前端')
    ELSE JSON_ARRAY()
  END,
  'WEBHOOK',
  CONCAT('https://bench.invalid/hook/', n),
  0,
  1,
  1,
  DATE_SUB(NOW(), INTERVAL 2 DAY),
  NOW()
FROM bench_seq
WHERE n <= 1000;

-- 额外 1 条 catch-all 规则，用于重复消息/重复候选验证。
INSERT INTO subscription_rule
  (id, user_id, rule_name, companies, job_types, cities, include_tags, exclude_words,
   notify_channel, notify_target, agg_window_sec, enabled, version, created_at, updated_at)
VALUES
  (1001, 10001, 'bench-catch-all',
   JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(), JSON_ARRAY(),
   'WEBHOOK', 'https://bench.invalid/hook/catch-all', 0, 1, 1,
   DATE_SUB(NOW(), INTERVAL 2 DAY), NOW());

-- 10000 个 ONLINE 岗位；公司/类型/城市/标签与规则分布相交，排除词用于覆盖过滤分支。
INSERT INTO job_posting
  (id, company_code, external_job_id, title, department, job_type, category, city_display,
   cities, tech_tags, description, requirement, apply_url, publish_time, content_hash,
   status, first_seen_at, last_seen_at, miss_count)
SELECT
  n,
  IF(MOD(n, 2) = 0, 'BAIDU', 'NETEASE'),
  CONCAT('bench-', n),
  CONCAT('基准岗位 ', n, IF(MOD(n, 17) = 0, ' 测试开发', '')),
  CONCAT('基准部门', MOD(n, 50) + 1),
  IF(MOD(n, 4) = 0, 'CAMPUS', 'INTERN'),
  ELT(MOD(n - 1, 8) + 1, '后端', '算法', '数据', '安全', '前端', '测试', '运维', '产品'),
  ELT(MOD(n - 1, 6) + 1, '北京', '上海', '深圳', '杭州', '南京', '广州'),
  JSON_ARRAY(ELT(MOD(n - 1, 6) + 1, '北京', '上海', '深圳', '杭州', '南京', '广州')),
  JSON_ARRAY(
    ELT(MOD(n - 1, 8) + 1, 'java', 'python', 'agent', 'rag', 'ai', 'go', '数据', '算法'),
    ELT(MOD(n + 2, 8) + 1, 'java', 'python', 'agent', 'rag', 'ai', 'go', '数据', '算法')
  ),
  CONCAT(
    '岗位职责：参与核心业务研发，负责需求分析、方案设计和代码实现。',
    IF(MOD(n, 11) = 0, '本岗位为外包驻场岗位。', ''),
    IF(MOD(n, 13) = 0, '负责前端页面开发与交互优化。', ''),
    '岗位编号 ', n, '。'
  ),
  CONCAT(
    '任职要求：计算机相关专业，具备良好的编程基础和沟通能力。',
    IF(MOD(n, 17) = 0, '有测试经验优先。', ''),
    '岗位编号 ', n, '。'
  ),
  CONCAT('https://bench.invalid/job/', n),
  DATE_SUB(NOW(), INTERVAL MOD(n * 37, 20000) MINUTE),
  SHA2(CONCAT('bench-job-', n), 256),
  'ONLINE',
  DATE_SUB(NOW(), INTERVAL 12 HOUR),
  NOW(),
  0
FROM bench_seq
WHERE n <= 10000;

ANALYZE TABLE subscriber, subscription_rule, job_posting;
