# 实习雷达

多源官网岗位监控、异步订阅与触达平台。

- 数据源：百度、网易、阿里、小红书、美团、哔哩哔哩默认启用；快手适配器已实现但默认关闭（站点 `robots.txt` 限制）。
- 采集：每天 `06:00–23:45` 每 15 分钟全量增量采集，来源级并发默认 3，内容指纹更新与下线生命周期管理。
- 查询：岗位列表、热门开招榜、Caffeine + Redis 多级缓存、RoaringBitmap 规则匹配。
- 订阅与触达：邮箱订阅确认/管理/退订，每天 `09:00 / 13:00 / 18:00` 汇总，通过 outbox + RabbitMQ 异步投递 DirectMail / 飞书 / Webhook。
- 运维优化：四连接池隔离、HikariCP 调优、Redis + Lua 渠道限流和 bench 运维接口。

> 当前公开订阅为邮箱订阅；飞书/Webhook 作为后台规则投递渠道保留，不提供前端飞书订阅窗口。

## 本地启动

环境：Java 17、MySQL 8，数据库中已有 `internship_radar` 的建表 SQL。

开发环境默认连接本机 MySQL，可通过环境变量覆盖账号密码：

```powershell
$env:MYSQL_USER = "root"
$env:MYSQL_PASSWORD = "123456"
```

启动：

```powershell
.\mvnw.cmd spring-boot:run
```

或先打包再运行：

```powershell
.\mvnw.cmd -DskipTests package
java -jar target\internship-radar-0.0.1-SNAPSHOT.jar
```

默认端口为 `8080`。

## Docker Compose 部署

仓库提供完整单机栈：`mysql`、`redis`、`rabbitmq`、`backend`（Spring Boot）和 `frontend`（Nginx 静态站点 + `/api` 反向代理）。4C4G 默认内存上限已经写进 Compose，可通过 `.env` 调整。
目标机需要 Docker Engine 和 Docker Compose v2；首次构建需要能访问镜像仓库、Maven 仓库和 npm 仓库。

```powershell
Copy-Item docker-compose.env.example .env
# 编辑 .env：填写数据库/Redis/RabbitMQ/管理员 token、APP_PUBLIC_BASE_URL 和 DirectMail 密钥
docker compose up -d --build
docker compose ps
docker compose logs -f backend
```

- 首次启动时 MySQL 容器会自动执行 `sql/` 下的初始化脚本；已有 `mysql_data` 卷不会再执行。
- 前端默认映射 `${HTTP_PORT:-80}`；后端和 RabbitMQ 管理台只绑定服务器 `127.0.0.1:8080` 和 `127.0.0.1:15672`，不直接对公网开放。
- Nginx 对外代理 `/api/` 和 `/actuator/health`；其余 `/actuator/*` 和数据库/Redis/Rabbit 端口不对外暴露。HTTPS/域名仍需后续补充。
- `docker compose down` 保留数据卷；只有显式加 `-v` 才会删除 MySQL/RabbitMQ 数据。

## CI/CD / 自动部署

已提供 GitHub Actions 流水线 [ci-cd.yml](.github/workflows/ci-cd.yml)：推送 `main` 后自动跑后端单测、前端构建，构建并推送镜像（默认 GHCR，也支持通过 `IMAGE_REGISTRY` 切换到腾讯云 TCR），再通过 SSH 更新服务器上的 `backend` / `frontend` 容器。

首次需要配置仓库 secrets（`SERVER_HOST`、`SERVER_USER`、`SERVER_SSH_KEY`，可选 `SERVER_PORT`），把部署 SSH 公钥加入服务器，并把 GHCR package 设为 Public。完整步骤、回滚和限制见 [CI_CD.md](docs/CI_CD.md)。

数据库迁移目前仍需在服务器手动执行；流水线不会自动跑 `sql/` 下的新脚本。

## 前端

前端源码在 `frontend/`，技术栈：Vue 3 + Vite + TypeScript + Element Plus + ECharts。

用户页面（不需要注册登录）：

- `/`：岗位列表 + 邮箱订阅，岗位列表对接真实 `/api/jobs`，按官网发布 / 更新时间倒序
- `/subscribe/confirm?token=...`：打开确认邮件链接后确认订阅
- `/subscribe/manage?token=...`：修改关注条件或取消订阅

管理页面（单独入口 `/admin`，不放在用户页面导航中）：

- `/admin`：管理概览
- `/admin/crawl`：采集任务
- `/admin/deliveries`：发送记录
- `/admin/subscribers`：订阅者
- `/admin/monitor`：运行监控

订阅流程：用户填写邮箱，选择关注类型、城市、技术方向（后两项可选）→ 发送确认邮件 → 用户点击确认链接后订阅生效 → 每天 `09:00 / 13:00 / 18:00`（北京时间）汇总发送 → 邮件里的 token 链接可以管理或退订。用户端不做账号登录，用户只通过邮箱和邮件中的 token 管理订阅。

当前实现状态：

- 岗位列表、采集任务已接真实后端接口。
- 订阅确认、管理、退订接口和 DirectMail 确认邮件已实现，订阅者保存在 MySQL 的 `subscriber` 表。
- 每天 `09:00 / 13:00 / 18:00` 的固定汇总已接入异步触达链路：`JOB_CHANGED` 通过 outbox + RabbitMQ 触发规则匹配，生成待汇总候选；到点后生成投递批次，再经过 RabbitMQ 分发到 DirectMail / 飞书 / Webhook。
- 2026-12-22 已使用真实 DirectMail 与测试邮箱完成一轮订阅端到端验证：确认邮件、确认链接、匹配、RabbitMQ 汇总投递和汇总邮件均通过，管理/退订链接可用；详细记录见 [`docs/optimized/results/subscription-e2e-verification.json`](docs/optimized/results/subscription-e2e-verification.json)。
- 投递失败会自动退避重试，超过最大重试次数后进入 `DEAD`，管理端可以手动重试。
- 确认邮件和岗位汇总邮件会附带实习雷达主站链接；主站地址由 `radar.subscription.public-base-url`（环境变量 `APP_PUBLIC_BASE_URL`）控制。
- 前端在 `/api/subscriptions` 不可达时仍会回退到浏览器本地演示流程。
- 管理后台的订阅者页面、发送记录页面、管理概览和采集页已接真实接口，支持自动刷新和手动重试；概览和采集页的采集记录来自 `crawl_run_log`，后端定时采集产生的 `SCHEDULED` 记录也会显示，不再依赖浏览器本地演示记录。运行监控页仍包含演示/模拟故障内容，故障注入开关尚未实现。
- 管理 API 用 `X-Admin-Token` 保护，管理页面右上角可以设置管理员令牌；开发模式前端自动使用 `radar-dev-admin-token`，生产构建需要手动填写。

![用户主页预览](frontend/docs/preview-home.png)

![管理概览预览](frontend/docs/preview-admin.png)

![管理端发送记录预览](frontend/docs/preview-deliveries.png)

本地启动：

```powershell
cd frontend
npm install
npm run dev
```

访问 `http://127.0.0.1:5173`。Vite 会把 `/api` 和 `/actuator` 代理到 `http://127.0.0.1:8080`，所以需要先启动 Spring Boot。生产构建：

```powershell
npm run build
```

构建产物位于 `frontend/dist`。

后端启动前至少需要按 `.env.example` 准备 MySQL、RabbitMQ、Redis 和 DirectMail 相关环境变量；优化版必须执行 `sql/003_job_keyset_index.sql`。启动命令示例：

```powershell
$env:REDIS_PASSWORD = '<redis-password>'
java -jar target\internship-radar-0.0.1-SNAPSHOT.jar
```

### 订阅与规则后端

建表脚本：`sql/000_schema.sql`（完整 base 结构）、`sql/001_subscriber.sql`、`sql/002_digest_candidate.sql`、`sql/003_job_keyset_index.sql`（优化版岗位列表排序/keyset 索引）、`sql/004_crawl_run_started_index.sql`（采集记录时间查询索引）。订阅者 `id` 同时作为 `subscription_rule.user_id`；`user_id=1` 保留给现有管理员自用规则，首个订阅者 id 从 2 开始。

公开订阅接口：

- `POST /api/subscriptions`：创建或更新订阅，生成 token 并通过 DirectMail 发送确认邮件
- `GET /api/subscriptions/confirm?token=...`：确认订阅
- `GET /api/subscriptions/manage?token=...`：查询订阅
- `PUT /api/subscriptions/manage?token=...`：修改关注条件
- `DELETE /api/subscriptions/manage?token=...`：退订

管理接口（请求头 `X-Admin-Token`）：

- `GET/POST /api/admin/rules`、`GET/PUT/DELETE /api/admin/rules/{id}`：规则 CRUD
- `GET /api/admin/subscribers`：订阅者列表及对应规则
- `GET /api/admin/deliveries`：真实发送记录
- `GET /api/admin/crawl-runs?limit=100`：最近采集运行记录及总数（包括定时采集 `SCHEDULED`）
- `POST /api/admin/deliveries/{id}/retry`：人工重试失败/死信投递
- `POST /api/admin/digests/run?ruleId=`：立即执行一次待汇总批次生成（不传 `ruleId` 处理全部启用规则）

开发环境默认管理员 token 为 `radar-dev-admin-token`，可通过环境变量 `RADAR_ADMIN_TOKEN` 覆盖；生产 profile 要求显式配置该变量。确认链接的前端地址由 `radar.subscription.public-base-url`（环境变量 `APP_PUBLIC_BASE_URL`）控制，本地默认 `http://127.0.0.1:5173`。

DirectMail 配置使用 `aliyun.dm.*`（endpoint、发件地址和发件人别名），AccessKey 只从环境变量读取：

- `ALIYUN_DM_ACCESS_KEY_ID`
- `ALIYUN_DM_ACCESS_KEY_SECRET`

本地开发可在 IDE 运行配置或终端中设置这两个变量；生产环境使用部署平台环境变量或 GitHub Actions Secrets。仓库中不保存 AccessKey。`.env.example` 只提供变量名清单，Spring Boot 不会自动加载 `.env` 文件。

**安全提醒：** 旧版 `application.yml` 曾包含明文 AccessKey 并推送到 GitHub，旧 AccessKey 应视为已泄露：应先在阿里云控制台禁用并轮换，再继续使用新 Key。仅从当前文件删除不能清除 Git 历史中的旧值；需要清理历史时可以另行重写提交并强制推送。

### 异步触达与定时汇总

- RabbitMQ 交换机/队列：`radar.job.exchange` / `radar.job.queue`（`job.changed`）和 `radar.notify.exchange` / `radar.notify.queue`（`notify.dispatch`）。
- `OutboxPublisher` 定时投递 `NEW/FAILED` 消息，开启 Publisher Confirm，发布失败会退避重发；直接模式下会调用本地消息处理器，便于没有 RabbitMQ 的开发机联调。
- `JOB_CHANGED` 消费后按启用规则匹配公司、类型、城市、包含标签和排除词，并写入 `digest_candidate`（`rule_id + job_id` 唯一去重）。
- 每天 `09:00 / 13:00 / 18:00`（`Asia/Shanghai`）由 `DigestScheduler` 将 `PENDING` 候选按规则聚合为 `delivery_record`，再通过 outbox + RabbitMQ 投递。
- `DeliveryService` 按渠道调用 DirectMail、飞书 Webhook 或通用 Webhook；失败按 30s 起的指数退避重试，默认超过 5 次进入死信。
- 开发环境的 RabbitMQ 地址配置在 `application-dev.yml`（`192.168.56.128:5672`，默认账号 `guest/guest`），生产使用 `RABBITMQ_*` 环境变量。
- 可用 `RADAR_DISPATCH_MODE=direct` 在没有 RabbitMQ 的环境下启动；生产默认使用 `rabbit`。

### 定时采集

- `CrawlScheduler` 默认在每天 `06:00–23:45` 每 `15` 分钟触发一次（`00:00–05:59` 不采集），调用 `JobCrawlService.crawlAll("SCHEDULED")`；不同来源按 `radar.crawl.concurrency`（默认 3）并行采集，每个来源内部仍按 `requestIntervalMs` 逐页限速；快手来源默认关闭，会被跳过。网站新增岗位最多延迟一个采集周期，`JobCrawlService` 成功后立即失效岗位列表缓存。
- 采集频率只影响网站数据刷新；邮件汇总仍由 `radar.digest.cron` 控制，维持每天 `09:00 / 13:00 / 18:00`，短时新增岗位会在下一次汇总中发出。
- 白天每 15 分钟全量扫描会增加外部站点请求量；当前正常一轮约几十秒，15 分钟间隔有余量。若某个来源频繁超时或限流，可通过 `RADAR_CRAWL_SCHEDULE_CRON` 调大全局间隔或调整采集时段，后续也可按来源拆分频率。
- `crawlAll` 与单来源手工采集通过“全局全量采集锁 + 每来源独立锁”协调：不同来源可以并行，同一来源不会被手工/定时重复并发抓取。每个来源的失败会写入 `crawl_run_log`，不会中断其他来源。
- 可通过 `RADAR_CRAWL_SCHEDULE_ENABLED`、`RADAR_CRAWL_SCHEDULE_CRON`、`RADAR_CRAWL_SCHEDULE_ZONE` 覆盖开关、cron 和时区；`bench` profile 默认关闭定时采集。

### 优化版链路

- 匹配引擎：`RuleIndexService` 将启用规则重建为内存倒排索引（公司、类型、城市、技术标签分别建 `RoaringBitmap`），候选集合通过位运算求交；规则表指纹变化时在后台重建并原子替换快照，读取方继续使用旧快照。匹配候选写入改为单次批量 `INSERT IGNORE`。
- 岗位列表：`cursor` 改为 keyset 游标（`sort_time + id` 的 base64url 编码）；`job_posting.sort_time` 是 `COALESCE(publish_time, first_seen_at)` 的生成列，配套复合索引见 `sql/003_job_keyset_index.sql`。前端只透传 `nextCursor`。
- 多级缓存：Caffeine L1 + Redis L2 缓存岗位列表页；Redis 版本号 + Pub/Sub 广播失效，L1 另有 TTL 兜底；同一实例内用 in-flight 请求合并防止冷启动/击穿。
- 渠道限流：Redis + Lua 令牌桶按 `EMAIL` / `FEISHU` / `WEBHOOK` 渠道独立限流；Redis 故障时 fail-open，触发限流的投递进入失败重试链路。`radar.rate-limit.*` 可配置。
- 热门开招榜：`GET /api/jobs/hot?limit=10`；`HotJobCacheService` 在通用列表缓存之上再叠加“逻辑过期（默认 10 秒）+ 异步重建（默认物理 TTL 120 秒）”。超过逻辑 TTL 时先返回旧值并异步刷新，同一 key 刷新互斥；bench profile 把逻辑 TTL 缩短为 2 秒。当前榜单口径是最近开招时间倒序。
- 四连接池：`WorkloadContext` + `WorkloadRoutingDataSource` 将 Web 读、采集、规则匹配、异步触达分别路由到 `RadarWebReadPool`、`RadarCrawlPool`、`RadarMatchingPool`、`RadarDeliveryPool`；默认 max/minIdle 分别为 8/2、3/1、4/1、4/1，可用 `RADAR_DB_*` 覆盖。Hikari 池配置在 `radar.data-pools.*`，不再使用单池 `spring.datasource.hikari.*`。
- 公司来源：百度、网易、阿里、小红书、美团、哔哩哔哩默认启用；快手适配器已实现但默认关闭，因为 `campus.kuaishou.cn/robots.txt` 当前为 `Disallow: /`。`GET /api/crawl/sources` 返回各来源状态与禁用原因；确认站点授权后设置 `RADAR_CRAWL_KUAISHOU_ENABLED=true` 才开启。
- 压测/运维接口（仅 `radar.bench.enabled=true` 时存在）：`/api/admin/bench/match`、`/api/admin/bench/rule-index/rebuild`、`/api/admin/bench/cache/stats`、`/api/admin/bench/cache/invalidate`、`/api/admin/bench/hot-cache/stats`、`/api/admin/bench/hot-cache/invalidate`、`/api/admin/bench/rate-limit/probe`。
- Redis 配置从 `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DATABASE` 读取；bench profile 使用独立 Redis DB 5，避免压测缓存污染开发数据。

优化后对比结果见 [`docs/optimized/OPTIMIZATION_REPORT.md`](docs/optimized/OPTIMIZATION_REPORT.md)；第三轮热门榜/四池/新来源的实现与验证见 [`docs/optimized/ROUND3_REPORT.md`](docs/optimized/ROUND3_REPORT.md)。

尚未接入的后续工作：JMeter 场景化压测、Docker/CI/CD、故障注入开关；快手源需要站点授权确认；最终吞吐回归需在干净压测库和 2 核 4G 目标环境复测。

### 性能基线与优化前数据

代码冻结为 `v0.1-base` 前已完成第一轮基线采集。详细结果、环境说明、原始 JSON 和复现命令见 [`docs/baseline/BASELINE_REPORT.md`](docs/baseline/BASELINE_REPORT.md)。

- 独立压测库：`internship_radar_bench`，由 `sql/000_schema.sql` + `scripts/bench/seed-baseline.sql` 生成。
- 数据集：10,000 个岗位、1,000 个订阅者、1,000 条过滤规则 + 1 条 catch-all 规则。
- `application-bench.yml` 是压测 profile 配置；`radar.bench.enabled` 默认关闭，只有 benchmark 实例开启。
- 匹配基线通过 `POST /api/admin/bench/match` 采集；接口压测使用 `scripts/bench/http_load.py`。
- 本轮在本地开发机采集，不是最终 2 核 4G 云服务器；优化前后对比应保持相同数据、环境、脚本和 warmup 口径。

## 手动采集

```powershell
# 百度（仅技术类：实习 + 校招）
curl.exe -X POST http://127.0.0.1:8080/api/crawl/BAIDU

# 网易（校招 + 实习）
curl.exe -X POST http://127.0.0.1:8080/api/crawl/NETEASE

# 其他可用来源
curl.exe -X POST http://127.0.0.1:8080/api/crawl/ALIBABA
curl.exe -X POST http://127.0.0.1:8080/api/crawl/XIAOHONGSHU
curl.exe -X POST http://127.0.0.1:8080/api/crawl/MEITUAN
curl.exe -X POST http://127.0.0.1:8080/api/crawl/BILIBILI

# 全部默认启用来源（快手默认跳过）
curl.exe -X POST http://127.0.0.1:8080/api/crawl/all

# 来源启用状态
curl.exe http://127.0.0.1:8080/api/crawl/sources
```

接口返回本次的 `crawl_run_log` 记录，包含 `status`、`fetchedCount`、`insertedCount`、`updatedCount`、`offlinedCount` 等字段。

## 岗位查询

```text
GET /api/jobs
    ?companyCode=BAIDU
    &jobType=INTERN
    &city=北京
    &keyword=算法
    &status=ONLINE
    &size=20
    &cursor=
```

参数说明：

- `companyCode`：`BAIDU` / `NETEASE` / `ALIBABA` / `KUAISHOU` / `XIAOHONGSHU` / `MEITUAN` / `BILIBILI`
- `jobType`：`INTERN` / `CAMPUS`
- `city`：按标准化城市做 JSON 数组匹配
- `keyword`：匹配岗位名称、部门、岗位类别
- `status`：默认 `ONLINE`，传 `ALL` 查全部
- `cursor`：上一页返回的 `nextCursor`，不传则从第一页开始；优化版为 keyset 游标，不再接受数字 offset
- `size`：默认 20，最大 100

列表默认按官网发布 / 更新时间倒序；没有官网时间时回退到首次发现时间。

返回结构：

```json
{
  "items": [],
  "nextCursor": null,
  "hasMore": false
}
```

## 采集说明

- 百度列表接口 `recruitType` 使用 `INTERN` / `GRADUATE`（业务侧仍记为 `INTERN` / `CAMPUS`），单页上限 20 条。
- 百度岗位详情链接使用大写类型：`/jobs/detail/INTERN/<postId>` 或 `/jobs/detail/GRADUATE/<postId>`。
- 网易校招走 `GET https://campus.163.com/api/campuspc/position/getJobList`，`projectId=103` 为网易互联网 2027 届校园招聘。
- 官网职位类别筛选已经接到采集请求里：
  - 百度：`postType=1` 表示技术类。
  - 网易校招：`positionType` 为 `1`（技术）和 `2`（人工智能），接口单次只能传一个类别，适配器按配置分别请求。
  - 网易实习：`postType` 支持逗号多选，配置为 `01`（技术）、`03`（游戏程序）、`05`（游戏测试）、`07`（人工智能）。
- 官网没有单独的“后端”职位类别；细分技术栈（Java/后端/算法等）仍由本地 `tech_tags` 归一化，供后续订阅匹配使用。`keyWord` 搜索也只适合补充，不能代替完整的技术类抓取。
- 本地关键词过滤默认关闭（`radar.crawl.local-computer-filter-enabled: false`），避免对官网已筛出的技术类岗位做二次误杀；需要兜底时可在配置中改为 `true`。
- 网易实习走 `POST https://hr.163.com/api/hr163/position/queryPage`（`workType=1`，每页 100 条），岗位详情页为 `https://hr.163.com/job-detail.html?id=<id>`；为避免与校招数字 ID 冲突，实习岗位的 `external_job_id` 以 `HR:` 开头。
- **部门字段说明**：网易校招接口（列表和详情）和百度校招接口（`GRADUATE`）都不返回部门，因此这两类岗位的 `department` 为空；百度实习会返回 `bgShortName`（如 MEG/ACG），网易实习会返回 `firstDepName`（如有道事业群），这两类可以正常填充。
- 百度、网易两个官网接口失败时 HTTP 仍可能返回 200，因此适配器会校验百度 `status=ok`、网易 `code=200`，失败时记录为 `FAILED`；新来源则校验各自信封（阿里 `success=true`、快手 `code=0`、小红书 `statusCode=200`、美团 `status=1`、B站 `code=0`）。

### 新来源说明（阿里 / 快手 / 小红书 / 美团 / 哔哩哔哩）

- 阿里：匿名 GET 校园页取 `XSRF-TOKEN`，列表 POST 同时带 `Cookie: XSRF-TOKEN=...` 和 `X-XSRF-TOKEN`；每次运行先调 `searchCondition/listBatch` 自动发现批次，按批次 ID 去重，只请求技术类 `subCategories=11`。
- 快手：公开 sub-project 列表按 `projectType` 的年份自动选当前批次（2027 实习/应届生），岗位接口按 `algorithm` + `engeering` 两类筛选；`campus.kuaishou.cn/robots.txt` 当前为 `Disallow: /`，因此默认关闭。确认站点授权后才设置 `RADAR_CRAWL_KUAISHOU_ENABLED=true`，否则源状态接口显示禁用且不会发起请求。
- 小红书：`intern` 与 `campus` 两个池按 `positionId` 去重，campus 中剩余的实习项目按项目/标题中的“实习”归类；官方 `jobType=tech` 筛选技术类。
- 美团：列表接口直接返回 `jobDuty` / `jobRequirement`，不调用逐条详情；按 `jobFamily=技术类` 在适配器内过滤，`pageSize=200`。
- 哔哩哔哩：先匿名获取 CSRF，再按 `postCodeList=["01"]` 请求；CSRF 失效（code=-3）时刷新并重试一次；描述字段中职责与要求混排，适配器按“任职要求/工作要求/岗位要求”等标记拆分。
- 详细来源字段、官方接口限制与验证结果见 [`docs/optimized/ROUND3_REPORT.md`](docs/optimized/ROUND3_REPORT.md)。

## 部署配置（目标 4 核 4G）

- 4C4G 的 JVM、Tomcat、Hikari、MySQL、Redis、RabbitMQ 资源配置建议和两种部署拓扑见 [`docs/DEPLOYMENT_4C4G.md`](docs/DEPLOYMENT_4C4G.md)。
- 目前公开订阅仍是邮箱订阅；飞书/Webhook 作为投递渠道保留在后端规则接口中，不新增前端飞书订阅窗口。
