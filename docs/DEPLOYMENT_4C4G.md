# 4 核 4G 部署配置建议

> 仓库已提供 `Dockerfile`、`frontend/Dockerfile`、`docker-compose.yml`、`docker-compose.env.example` 和 GitHub Actions CI（仅测试与构建校验，不自动部署）。以下参数是 4C4G 的起始配置，需在目标环境压测后微调。

## 1. 推荐拓扑

优先方案：**4C4G 运行 Spring Boot + MySQL（可选加 Nginx），RabbitMQ/Redis 放在现有独立 VM 或云托管**。这样应用可以拿到 1.5–2G 的堆，Rabbit 也不会和 MySQL/JVM 抢内存。

如果必须全部放同一台 4C4G（MySQL、Redis、RabbitMQ、后端、Nginx 同机），可以运行，但内存余量很紧，建议严格设置容器/进程内存上限，避免 OOM 连锁故障。

## 2. 全栈同机时的一组保守预算

| 组件 | 容器/进程上限 | 关键参数 |
|---|---:|---|
| OS + Docker | 约 0.7–0.9G | 预留，不分配业务 |
| Spring Boot | 1.5G | `-Xms512m -Xmx1024m -XX:MaxMetaspaceSize=192m -XX:+UseG1GC`，Tomcat max threads=100 |
| MySQL 8 | 1.0G | `innodb_buffer_pool_size=512M`，`max_connections=100` |
| RabbitMQ | 512M | `vm_memory_high_watermark.relative=0.60`，盘上保留至少 1G |
| Redis | 160M | `maxmemory=128mb`，`maxmemory-policy=volatile-lru` |
| Nginx | 64M | 前端静态资源 + `/api`、`/actuator/health` 反向代理 |

以上不是“每项都会同时打满”的承诺；如果 Rabbit 或 MySQL 持续接近上限，优先把 Rabbit/Redis 移到独立 VM，而不是继续压低 JVM 堆。

## 3. 如果 RabbitMQ/Redis 保持独立

- Spring Boot 可给 `-Xms1g -Xmx1536m`，容器上限 2.0–2.5G。
- MySQL 若也在同机，给它约 1.0–1.2G、`innodb_buffer_pool_size=512M–768M`；MySQL 独立时，4C4G 主要留给 Java/Nginx。
- 当前 Hikari 默认池上限合计 19：Web 读 8、采集 3、规则匹配 4、异步触达 4；MinIdle 合计 5。这个规模对 4C4G 够用，不建议一开始把连接数调大；先看连接等待和 MySQL CPU。
- 采集来源并发默认 3（`RADAR_CRAWL_CONCURRENCY=3`），每个来源内部仍按 800ms 分页间隔限速；这个并发主要影响全量采集耗时，不是吞吐瓶颈。

## 4. 生产 profile 中的应用侧配置

- `application-prod.yml` 已设置 Tomcat `max=100 / min-spare=10 / accept-count=100`。
- 四连接池配置在 `radar.data-pools.*`，对应环境变量 `RADAR_DB_WEB_MAX/MIN`、`RADAR_DB_CRAWL_MAX/MIN`、`RADAR_DB_MATCHING_MAX/MIN`、`RADAR_DB_DELIVERY_MAX/MIN`。
- 定时采集默认 `06:00–23:45` 每 15 分钟，00:00–05:59 不采集；`bench` profile 默认关闭定时采集。
- 邮件汇总仍为每天 `09:00 / 13:00 / 18:00`，与采集频率解耦。
- 生产必须覆盖 `MYSQL_*`、`REDIS_*`、`RABBITMQ_*`、`ALIYUN_DM_*`、`RADAR_ADMIN_TOKEN`；`docker-compose.env.example` 只列变量名，不保存密码。

## 5. JDK 与线程

建议 Java 17 + G1GC，启动参数示例（按是否同机二选一）：

```text
# 中间件独立
-Xms1g -Xmx1536m -XX:MaxMetaspaceSize=256m -XX:+UseG1GC -XX:MaxGCPauseMillis=200

# 全栈同机
-Xms512m -Xmx1024m -XX:MaxMetaspaceSize=192m -XX:+UseG1GC -XX:MaxGCPauseMillis=200
```

观察指标：JVM 老年代、GC 停顿、Hikari `connections.pending`/`timeout`、MySQL 连接数、Rabbit 队列深度和 Redis 内存。目标 4C4G 的实际压测数据仍需在部署后补充。

## 6. Docker Compose 启动

```bash
cp docker-compose.env.example .env
# 编辑 .env，至少填写数据库/Redis/RabbitMQ 密码、RADAR_ADMIN_TOKEN、APP_PUBLIC_BASE_URL、DirectMail AccessKey
docker compose up -d --build
docker compose ps
docker compose logs -f backend
```

- Compose 服务：`mysql`、`redis`、`rabbitmq`、`backend`、`frontend`；MySQL 首次启动自动执行 `sql/` 下脚本。
- 默认内存上限：backend 1536m、MySQL 1024m、RabbitMQ 512m、Redis 160m、frontend 64m；全部可在 `.env` 中调整。
- 默认只公开前端 `${HTTP_PORT:-80}`；后端 `127.0.0.1:8080`、Rabbit 管理台 `127.0.0.1:15672` 仅本机可访问。
- 修改 MySQL/RabbitMQ 初始账号密码后，已存在的数据卷不会自动重初始化；需要先调整对应数据库或删除数据卷（删除数据卷会丢全量数据）。
- 已有数据卷升级代码时，`sql/` 下新增迁移不会自动执行；需要在容器内手动执行新增脚本（例如 `004_crawl_run_started_index.sql`）。

## 7. GitHub Actions CI 与手动发布

当前工作流 [ci.yml](../.github/workflows/ci.yml) 在 push / Pull Request 时执行后端单测、后端打包和前端构建校验；它不推送镜像，也不连接服务器，不会自动部署。

服务器更新步骤：

1. 把最新代码上传或拉取到服务器 `~/internship-radar`（保留服务器上的 `.env`）；
2. 在服务器执行：

```bash
cd ~/internship-radar
docker compose build backend frontend
docker compose up -d --no-build backend frontend
docker compose ps
```

3. 如果本次代码包含新的 `sql/` 迁移（例如 `004_crawl_run_started_index.sql`），按第 6 节说明在 MySQL 容器内手动执行。

服务器上的 `.env` 不在代码包中，不会被覆盖。`docker compose build` 需要服务器能访问 Maven、npm 和基础镜像仓库；如果基础镜像已经拉取过，后续构建会复用本地镜像层。
