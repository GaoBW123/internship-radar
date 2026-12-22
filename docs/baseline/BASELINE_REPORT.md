# 实习雷达 v0.1 Base 性能基线报告

- 采集日期：2026-12-22
- 代码基线：`v0.1-base`
- 测试库：`internship_radar_bench`（独立于生产开发库 `internship_radar`）
- 注意：本轮在本地 Windows 开发机采集，**不是最终目标 2 核 4G 云服务器环境**。做优化前后对比时应使用同一台机器和同一脚本；如最终数值要写入简历/文档，建议在目标部署环境用同样流程复测。

## 1. 测试数据

初始测试数据集由 `scripts/bench/seed-baseline.sql` 生成：

| 数据项 | 数量 | 说明 |
|---|---:|---|
| `job_posting` | 10,000 | 百度/网易、实习/校招、6 个城市、8 个技术标签；含与排除词对应的描述 |
| `subscriber` | 1,000 | 全部为 ACTIVE，合成邮箱 |
| `subscription_rule` | 1,000 + 1 | 1000 条公司/类型/城市/标签/排除词过滤规则，加 1 条 catch-all 规则（id=1001） |
| 启用规则 | 1,001 | 匹配基准运行时 activeRules=1001 |
| `digest_candidate`（初始） | 0 | 每个基准场景开始前清理 |
| `delivery_record`（初始） | 0 | 只用于可靠性测试 |

数据生成代码：`scripts/bench/seed-baseline.sql`；完整表结构：`sql/000_schema.sql`。

## 2. 测试环境

| 组件 | 配置 |
|---|---|
| 测试运行机 | 本地 Windows 开发机，8 个逻辑处理器；服务器与压测客户端同机 |
| 后端 | Java 17 (`17+35-LTS-2724`)，Spring Boot 4.2.1 |
| MySQL | 8.0.33，本机 `127.0.0.1:3306` |
| RabbitMQ | 3.13.7，虚拟机 `192.168.56.128:5672`，基准测试使用独立 vhost `radar-bench` |
| Redis | 未参与本轮 base 基线；当前 base 版本没有 Redis 依赖 |
| 匹配基准实例 | `SPRING_PROFILES_ACTIVE=dev,bench`，端口 `18082`，dispatch=`direct` |
| 异步可靠性实例 | 同上，额外开启 `--radar.dispatch.mode=rabbit --spring.rabbitmq.virtual-host=radar-bench` |
| HTTP 压测 | `scripts/bench/http_load.py`（Python 标准库，持久连接） |

## 3. 规则匹配基线

测试入口：`POST /api/admin/bench/match?startJobId=1&warmup=50&events=500&passes=3`。

匹配执行路径为当前 base 的实现：每个 `JOB_CHANGED` 都会从 MySQL 读取全部启用规则（1001 条），在 Java 中逐条过滤，命中后写入 `digest_candidate`；未开启缓存、倒排索引或位图。

| 轮次 | 事件数 | 新增候选数 | 平均 ms | P50 ms | P95 ms | P99 ms | Max ms |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 500 | 16,452 | 71.47 | 76.96 | 101.60 | 116.93 | 166.67 |
| 2 | 500 | 16,468 | 66.86 | 71.31 | 101.16 | 117.46 | 132.46 |
| 3 | 500 | 16,452 | 62.79 | 68.99 | 92.46 | 122.42 | 152.59 |

- 预热：50 个事件，产生 1667 个候选。
- 平均每个事件约 32.9 次规则命中；包含规则读取、规则过滤和候选幂等写入。
- 匹配调用期间 Java 进程平均占用约 0.531 个核：累计 CPU 56.7 秒 / 总耗时 106.88 秒。
- 常驻内存（Working Set）：测试前 228.4 MB → 测试后 258.2 MB。
- JVM 已用堆：测试前 51 MB → 测试后 45 MB（无规则索引，仅有运行时缓存/对象）。
- 原始结果：`docs/baseline/results/match-baseline.json`、`match-baseline-meta.json`。

**当前基线特征：** 规则数和岗位数线性扫描；每事件一次 `SELECT` 全量启用规则。后续 RoaringBitmap 优化应重点比较同一场景的 P99、平均耗时和内存。

## 4. 岗位读接口基线

测试入口：`GET /api/jobs?size=20` 及 `GET /api/jobs?size=20&cursor=9000`。当前 base 的 `cursor` 实际是 OFFSET（`LIMIT offset, size`），排序为 `COALESCE(publish_time, first_seen_at) DESC, id DESC`，尚无 keyset 游标和联合索引优化。

压测参数：每个场景并发连接 20/50，预热 5 秒，测 20 秒；客户端和服务端同机，所以绝对数值会低于独立压测机。

| 场景 | 并发 | 请求数 | 错误数 | QPS | P50 ms | P95 ms | P99 ms |
|---|---:|---:|---:|---:|---:|---:|---:|
| 首屏 `/api/jobs?size=20` | 20 | 1,441 | 0 | 72.05 | 275.86 | 337.01 | 382.55 |
| 深分页 `cursor=9000` | 20 | 756 | 0 | 37.80 | 499.82 | 741.61 | 859.09 |
| 首屏 `/api/jobs?size=20` | 50 | 967 | 0 | 48.35 | 983.13 | 1,570.29 | 2,688.53 |
| 深分页 `cursor=9000` | 50 | 726 | 0 | 36.30 | 1,361.59 | 1,710.51 | 1,773.72 |

- 在 20 并发下，首屏 Java 进程平均约 0.6 个核，深分页约 0.31 个核；50 并发时 QPS 反而下降，说明后端/数据库已开始排队。
- 同机 `/actuator/health` 50 并发微基准达到约 368.6 QPS、P99 约 428 ms，说明接口 QPS 不是单纯由 Python 压测客户端上限造成，但同机竞争仍然会影响 P99。
- 原始结果：`docs/baseline/results/api-jobs-first-c20.json`、`api-jobs-deep9000-c20.json`、`api-jobs-first-c50.json`、`api-jobs-deep9000-c50.json`、`api-jobs-meta.json`。

## 5. 异步可靠性基线

测试使用 RabbitMQ 独立 vhost `radar-bench`，消费者默认单线程；基准实例关闭定时汇总（cron 设为远期），只测试消息链路。

### 5.1 重复 JOB_CHANGED 消息

注入 400 条 `JOB_CHANGED` outbox 消息，对应 200 个岗位、每岗位重复 2 次。

| 指标 | 结果 |
|---|---:|
| 注入消息数 | 400 |
| 唯一岗位数 | 200 |
| catch-all 规则（id=1001）唯一候选数 | 200 |
| 重复候选数 | 0 |
| 被去重吸收的消息数 | 200 |
| RabbitMQ 最大积压（ready+unacked） | 200 |
| 从投递消息到队列清空/候选稳定耗时 | 41.19 秒 |
| 结束时未发送 outbox 数 | 0 |

结论：当前 base 已通过 `digest_candidate(rule_id, job_id)` 唯一键保证候选幂等；重复消息没有产生重复候选。

### 5.2 重复 NOTIFY_DISPATCH 消息

向同一个待发送 Webhook 投递注入 50 条重复 `NOTIFY_DISPATCH` 消息，本地 Webhook 接收器只允许 `/ok` 返回 200。

| 指标 | 结果 |
|---|---:|
| 重复通知消息数 | 50 |
| 实际 Webhook 请求次数 | 1 |
| 重复触达次数 | 0 |
| 投递最终状态 | SUCCESS |
| 队列清空耗时 | 6.55 秒 |

结论：当前 base 通过投递状态检查，在 RabbitMQ 单消费者顺序消费下，重复 `NOTIFY_DISPATCH` 没有产生重复触达。

原始结果：`docs/baseline/results/reliability-duplicate-jobs.json`、`reliability-duplicate-notify.json`。

> 本轮没有跑自动重试直到死信的全链路时长，也未接入 Redis 限流；这些在优化版/后续压测中补充。base 版 RabbitMQ 消费并发默认为 1，优化版若提高并发，需要重新验证 5.2 的重复投递条件。

## 6. 复现步骤

从仓库根目录执行（密码用环境变量或交互输入，不要写入仓库）：

```powershell
$mysql = 'mysql'
& $mysql -u root -p -e "DROP DATABASE IF EXISTS internship_radar_bench; CREATE DATABASE internship_radar_bench CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
& $mysql -u root -p --default-character-set=utf8mb4 internship_radar_bench -e "SOURCE sql/000_schema.sql"
& $mysql -u root -p --default-character-set=utf8mb4 internship_radar_bench -e "SOURCE scripts/bench/seed-baseline.sql"
```

启动基准实例：

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev,bench'
$env:MYSQL_USER = 'root'
$env:MYSQL_PASSWORD = '<mysql-password>'
java -jar target\internship-radar-0.0.1-SNAPSHOT.jar --server.port=18082
```

匹配基准：

```powershell
curl.exe -X POST -H "X-Admin-Token: radar-dev-admin-token" `
  "http://127.0.0.1:18082/api/admin/bench/match?startJobId=1&warmup=50&events=500&passes=3"
```

HTTP 压测示例：

```powershell
python scripts\bench\http_load.py --url "http://127.0.0.1:18082/api/jobs?size=20" `
  --concurrency 20 --duration 20 --warmup 5
```

可靠性测试需创建独立 vhost、以 `--radar.dispatch.mode=rabbit --spring.rabbitmq.virtual-host=radar-bench` 启动实例，并依次执行 `scripts/bench/seed-duplicate-jobs.sql`、启动 `scripts/bench/mock_webhook.py`、执行 `scripts/bench/seed-duplicate-notify.sql`。测试脚本和时间测量说明见仓库 `scripts/bench/`。

## 7. 基线待优化项

| 方向 | 当前 base 状态 | 优化后目标 |
|---|---|---|
| 规则匹配 | 每个事件读 1001 条规则并 Java 循环 | 内存倒排索引 + RoaringBitmap + 热更新 |
| 读接口分页 | `cursor` 是 OFFSET，无联合索引 | keyset 游标 + 复合索引 |
| 读缓存 | 直接读 MySQL | Caffeine + Redis 多级缓存 |
| 推送限流 | 无 | Redis + Lua 按渠道令牌桶 |
| 运行环境 | 本地开发机 | 2C4G 目标环境 + Docker/CI |
| 压测工具 | 本次是 Python 固定脚本 | JMeter 场景化压测，保留同一数据集/口径 |

## 8. 优化后对比记录模板

| 指标 | Base | 优化后 | 变化 |
|---|---:|---:|---:|
| 规则匹配平均耗时（ms） | 62.79–71.47 |  |  |
| 规则匹配 P99（ms） | 116.93–122.42 |  |  |
| 首屏 20 并发 QPS / P99（ms） | 72.05 / 382.55 |  |  |
| 深分页 20 并发 QPS / P99（ms） | 37.80 / 859.09 |  |  |
| 重复 JOB_CHANGED 候选重复数 | 0 |  |  |
| 重复 NOTIFY_DISPATCH 重复触达数 | 0 |  |  |
| 积压恢复（400 条消息） | 41.19 秒 |  |  |

优化后的对比结果与复现命令见 [`docs/optimized/OPTIMIZATION_REPORT.md`](../optimized/OPTIMIZATION_REPORT.md)。
