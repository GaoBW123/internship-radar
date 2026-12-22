# 实习雷达 v0.2 优化与对比报告

- 对比基线：`v0.1-base`（`5b36e61`）
- 优化版本：`v0.2-optimized`
- 测试日期：2026-12-22
- 数据集、压测脚本和基线口径与 `docs/baseline/BASELINE_REPORT.md` 一致：
  10,000 岗位、1,000 订阅者、1,000 条过滤规则 + 1 条 catch-all 规则，1,001 条启用规则。
- 环境：本地 Windows 开发机，8 逻辑处理器；Java 17；MySQL 8.0.33 本机；RabbitMQ 3.13.7 在 `192.168.56.128` 的 `radar-bench` vhost；Redis 在 `192.168.56.128` 的独立 DB 5。仍不是最终 2 核 4G 部署环境，绝对 QPS 不能直接当作目标服务器结果。

> 后续进展：热门开招榜、四连接池隔离、HikariCP 分池调优、阿里/快手/小红书/美团/哔哩哔哩数据源见 [ROUND3_REPORT.md](ROUND3_REPORT.md)。

## 1. 本轮实现的优化

### 1.1 规则匹配：RoaringBitmap 倒排索引

- 新增 `RuleIndexService`：将启用且可投递的规则重建为内存倒排索引；公司、类型、城市、技术标签各自维护 `RoaringBitmap`，空数组（不限）放入 any 位图。
- 匹配一个岗位时，先按岗位字段合并并交集四个位图，只对候选规则做创建时间、排除词校验；不再把全部 1,001 条规则拉进 Java 循环。
- 索引以不可变快照保存；规则表指纹变化后在后台重建并原子替换当前快照，读取方仍使用旧快照。规则重建版本号递增。
- 规则索引实测：1,001 条规则，位图紧凑数据约 6,720 字节；稳定重建耗时约 41.6–90.6 ms（首次冷启动约 622 ms）。
- 匹配候选写入由逐条 `INSERT IGNORE` 改为单次批量 `INSERT IGNORE`；这个改动是匹配耗时大幅下降的另一半原因，因此下面同时保留“仅索引”和“索引 + 批量写”两阶段数据。

### 1.2 岗位列表：keyset 分页与复合索引

- 迁移 `sql/003_job_keyset_index.sql`：
  - `job_posting.sort_time` 生成列：`COALESCE(publish_time, first_seen_at)`；
  - `idx_job_status_sort (status, sort_time DESC, id DESC)`；
  - `idx_job_company_status_sort`、`idx_job_company_type_status_sort`。
- `/api/jobs` 的 `cursor` 从 offset 改为 keyset 游标（`sort_time + id` 的 URL-safe Base64）；前端只需要透传 `nextCursor`。
- 查询用显式 OR 条件保证优化器走 `(status, sort_time, id)` 的 range 扫描，并避免深分页回表前的 OFFSET 扫描。

### 1.3 多级读缓存：Caffeine + Redis

- Caffeine L1（默认 30 秒、最大 2,000 项）+ Redis L2（默认 60 秒）缓存 `/api/jobs` 页结果。
- Redis 中保存全局缓存版本号；岗位采集成功后会递增版本号并通过 Pub/Sub 广播，所有实例收到消息后清理本地 L1。新版本的 L2 key 与旧版本隔离，旧 key 由 TTL 自然过期。
- 同一实例内对同一 key 的并发 miss 使用 in-flight 合并，只允许一个请求回源 MySQL，避免冷启动/失效瞬间的击穿。
- 配置：`radar.cache.*`（通过 `RADAR_CACHE_*` 覆盖）；Redis 连接使用 `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DATABASE`。

### 1.4 渠道限流：Redis + Lua 令牌桶

- 新增 `ChannelRateLimiter`，Lua 脚本在 Redis 内计算令牌并原子消费；`EMAIL`、`FEISHU`、`WEBHOOK` 使用独立 bucket。
- 默认 QPS：`EMAIL=5`、`FEISHU=10`、`WEBHOOK=20`，突发容量为 QPS × 2；可通过 `radar.rate-limit.*` 调整。
- Redis 不可用时 fail-open，不阻塞邮件/飞书/Webhook 主链路；被限流的投递会进入现有失败重试流程。
- 验证：EMAIL QPS=5、容量 10，连续 20 次探测第一次允许 10、拒绝 10；等待 1.2 秒后再次探测允许 9、拒绝 11。

## 2. 优化前后对比

### 2.1 规则匹配

同一 1,001 条启用规则、同一 500 事件 × 3 轮 + 50 预热：

| 版本 | 平均耗时（ms） | P99（ms） | 500 事件新增候选 |
|---|---:|---:|---:|
| Base：全表规则扫描 | 62.79–71.47 | 116.93–122.42 | 16,452 / 16,468 / 16,452 |
| 仅 RoaringBitmap 索引 | 44.09–49.11 | 70.90–85.07 | 16,452 / 16,468 / 16,452 |
| 索引 + 批量候选写入（最终） | 4.34–7.37 | 7.43–26.33 | 16,452 / 16,468 / 16,452 |

- 三轮候选数完全一致，功能等价。
- 第三轮稳态：平均耗时从 62.79 ms 降到 4.34 ms（约 -93.1%），P99 从 122.42 ms 降到 7.43 ms（约 -93.9%）。
- 三轮总时长从 106.88 秒降到 8.95 秒；Java 进程 CPU 时间从 56.7 秒降到 16.1 秒。
- 索引位图数据 6.72 KB；JVM 工作集 235.9 MB → 277.2 MB（包含运行时对象/JIT/候选写入，不是纯位图占用）。

### 2.2 岗位列表接口

压测参数同基线：20/50 并发，预热 5 秒，测量 20 秒；深分页使用与 base `cursor=9000` 等价的 keyset 位置。

| 场景 | Base QPS / P99 ms | + keyset/复合索引 QPS / P99 ms | + 多级缓存（最终）QPS / P99 ms |
|---|---:|---:|---:|
| 首屏，20 并发 | 72.05 / 382.55 | 1,350.40 / 57.23 | 1,810.00 / 50.95 |
| 深分页，20 并发 | 37.80 / 859.09 | 1,223.50 / 60.95 | 2,449.95 / 27.25 |
| 首屏，50 并发 | 48.35 / 2,688.53 | 1,389.95 / 117.01 | 2,148.25 / 70.05 |
| 深分页，50 并发 | 36.30 / 1,773.72 | 1,290.05 / 136.69 | 1,915.55 / 84.11 |

- 最终版本 20 并发首屏 QPS 约为 base 的 25.1 倍，P99 下降约 86.7%；深分页 QPS 约为 base 的 64.8 倍，P99 下降约 96.8%。
- 50 并发首屏 QPS 约为 base 的 44.4 倍，P99 下降约 97.4%；深分页 QPS 约为 base 的 52.8 倍，P99 下降约 95.3%。
- 所有场景错误数 0。
- 最终缓存阶段统计：L1 命中 200,703 次、L2 命中 83 次、DB 回源 2 次，L1 最终只有 2 个 key；四个场景的单次 DB 回源增量分别为 1 / 1 / 0 / 0，说明并发冷启动被单飞合并。
- 失效验证：两个实例同时热缓存后，由实例 A 触发失效，版本从 2 升至 3，两边的 L1 size 均从 1 降到 0；说明 Pub/Sub 同步失效生效。
- 并发 miss 验证：失效后 20 并发冷启动，DB 回源为 1 次，而不是 20 次（请求合并生效）。

> 说明：缓存单飞/失效和匹配/可靠性回归在加入 bench Redis DB 5 隔离之前采集；最终 API 压测使用 DB 5。数据库编号隔离只改变 Redis key 所在的 DB，不改变算法；匹配、RabbitMQ 和投递代码在最终 API 复测时没有再改动。

### 2.3 异步可靠性（最终版本 RabbitMQ 回归）

| 场景 | Base | 优化后 |
|---|---:|---:|
| 400 条重复 JOB_CHANGED（200 岗位 ×2） | 唯一候选 200，重复 0；恢复 41.19 秒；最大积压 200 | 唯一候选 200，重复 0；恢复 26.91 秒；采样最大积压 0 |
| 50 条重复 NOTIFY_DISPATCH | 实际 Webhook 1 次，重复触达 0；6.55 秒 | 实际 Webhook 1 次，重复触达 0；5.80 秒 |

- 最终版本在开启限流和缓存的情况下，仍保持“重复消息不重复触达”的语义。
- 最终版本的匹配处理更快，400 条消息恢复时间从 41.19 秒降到 26.91 秒；RabbitMQ 管理接口 0.5 秒采样未观察到积压。

## 3. 复现

```powershell
# 1. 重建优化版 bench 数据集（base schema + seed + 优化迁移）
mysql -u root -p -e "DROP DATABASE IF EXISTS internship_radar_bench; CREATE DATABASE internship_radar_bench CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p --default-character-set=utf8mb4 internship_radar_bench -e "SOURCE sql/000_schema.sql"
mysql -u root -p --default-character-set=utf8mb4 internship_radar_bench -e "SOURCE scripts/bench/seed-baseline.sql"
mysql -u root -p internship_radar_bench -e "SOURCE sql/003_job_keyset_index.sql"

# 2. 启动优化版 bench 实例（Redis 压测使用独立 DB 5）
$env:SPRING_PROFILES_ACTIVE = 'dev,bench'
$env:MYSQL_USER = 'root'
$env:MYSQL_PASSWORD = '<mysql-password>'
$env:REDIS_PASSWORD = '<redis-password>'
java -jar target\internship-radar-0.0.1-SNAPSHOT.jar --server.port=18082

# 3. 匹配、接口、缓存/限流验证入口
curl.exe -X POST -H "X-Admin-Token: radar-dev-admin-token" `
  "http://127.0.0.1:18082/api/admin/bench/match?startJobId=1&warmup=50&events=500&passes=3"
python scripts\bench\http_load.py --url "http://127.0.0.1:18082/api/jobs?size=20" `
  --concurrency 20 --duration 20 --warmup 5
curl.exe -X POST -H "X-Admin-Token: radar-dev-admin-token" `
  "http://127.0.0.1:18082/api/admin/bench/cache/stats"
curl.exe -X POST -H "X-Admin-Token: radar-dev-admin-token" `
  "http://127.0.0.1:18082/api/admin/bench/rate-limit/probe?channel=EMAIL&attempts=20"
```

可靠性回归的操作与基线一致，额外以 `--radar.dispatch.mode=rabbit --spring.rabbitmq.virtual-host=radar-bench` 启动实例。

## 4. 原始结果文件

- 匹配：`docs/optimized/results/match-index-only.json`、`match-optimized.json`、`rule-index-rebuild.json`
- 接口：`docs/optimized/results/api-jobs-*-keyset.json`（仅 keyset/索引）与 `api-jobs-*.json`（最终缓存版）、`api-jobs-meta.json`、`api-cache-stats.json`
- 可靠性：`reliability-duplicate-jobs.json`、`reliability-duplicate-notify.json`
- 缓存/限流：`cache-pubsub-regression.json`、`rate-limit-probe.json`、`delivery-regression.json`
- Base 原始数据：`docs/baseline/results/`

## 5. 尚未完成

- JMeter 场景化压测脚本；Docker Compose/资源限制和 GitHub Actions。
- 故障注入开关。
- 四池物理隔离、HikariCP 分池调优和“热门开招榜”逻辑过期 + 异步重建已在第三轮完成，见 [ROUND3_REPORT.md](ROUND3_REPORT.md)。
