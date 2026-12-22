# 实习雷达第三轮：热门榜、四池隔离与新数据源

- 前置版本：`v0.2-optimized`（`ef65b6d`）
- 测试日期：2026-12-22
- 环境：本地 Windows 开发机，8 逻辑处理器；MySQL 8.0.33；Redis 在 `192.168.56.128` 的 bench DB 5；压测通过 `dev,bench` profile。
- 范围：热门开招榜逻辑过期 + 异步重建、Web读/采集/匹配/触达四连接池、HikariCP 分池调优、新增阿里/快手/小红书/美团/哔哩哔哩五个来源。

## 1. 热门开招榜

### 1.1 接口与排序口径

- 新接口：`GET /api/jobs/hot?limit=10`，`limit` 范围 1–30，默认 10。
- 返回 `items` 与 `generatedAt`；前端首页新增“热门开招”榜单。
- 当前没有用户点击/投递行为数据，榜单口径是**最近开招的 ONLINE 岗位**（`sort_time DESC, id DESC`），不伪造点击热度。后续如有真实曝光数据，只需替换 `HotJobCacheService` 的 loader 查询。

### 1.2 逻辑过期与异步重建

- `HotJobCacheService` 使用 Caffeine `LoadingCache`：
  - 物理 TTL 默认 120 秒，逻辑 TTL 默认 10 秒；bench profile 缩短逻辑 TTL 到 2 秒便于验证。
  - 条目仍在物理 TTL 内但超过逻辑 TTL 时，请求**立即返回旧值**，同时通过独立刷新线程池调用 `cache.refresh(limit)` 异步重建；同一 key 的刷新由 Caffeine 去重。
  - 冷启动条目不存在时，由当前请求等待 Caffeine 合并后的首次加载，避免并发冷启动击穿。
  - 物理 TTL 到期（长时间无请求后的冷启动）回退到同步加载。
- 热门榜的 loader 复用 `JobQueryService`，因此底层仍享受已有的 Caffeine L1 + Redis L2 列表缓存；热门榜单层额外负责“逻辑过期 + stale-while-revalidate”。
- 配置项：
  - `radar.hot-cache.logical-ttl-seconds`（默认 10）
  - `radar.hot-cache.physical-ttl-seconds`（默认 120）
  - `radar.hot-cache.max-entries`（默认 32）
  - `radar.hot-cache.default-limit` / `max-limit`（默认 10 / 30）
  - `radar.hot-cache.refresh-threads`（默认 2）
- 运行观测（仅 bench 开启）：`GET /api/admin/bench/hot-cache/stats`、`POST /api/admin/bench/hot-cache/invalidate`。

### 1.3 验证结果

数据来源：[hot-cache-logical-expiry.json](results/hot-cache-logical-expiry.json)。bench logical TTL = 2 秒：

| 步骤 | 结果 |
|---|---|
| 首次请求 `limit=5` | 加载 1 次，返回 5 条，生成时间 T0 |
| 等待 3 秒后再请求 | 返回旧值 T0，逻辑过期判定为 stale；该请求耗时 8.5 ms，后台 load 增至 2 次 |
| 等待 0.8 秒后再次请求 | 返回新值 T3，确认异步刷新完成 |

最终缓存统计：hit=2、miss=2、loadSuccess=2、loadFailure=0、cacheSize=1。首次后台加载总耗时 47 ms；冷启动之外的逻辑过期请求没有等待这次 DB 查询完成。

## 2. 四连接池与 HikariCP 调优

### 2.1 池布局

新增 `WorkloadPool`、`WorkloadContext`、`WorkloadRoutingDataSource`、`DataSourcePoolProperties`、`MultiPoolDataSourceConfig`。`spring.datasource` 仍只保存基础 URL/账号/密码，四个池通过 `radar.data-pools.*` 分别调优。

| 池 | Hikari poolName | max | minIdle | connectionTimeout | 用途 |
|---|---|---:|---:|---:|---|
| Web 读/同步请求 | `RadarWebReadPool` | 8 | 2 | 3000 ms | 岗位列表、订阅/管理读、缓存回源等默认流量 |
| 定时采集 | `RadarCrawlPool` | 3 | 1 | 5000 ms | `JobCrawlService` 的采集/对账短事务 |
| 规则匹配 | `RadarMatchingPool` | 4 | 1 | 5000 ms | `MatchingService`、规则索引指纹/重建、匹配基准 |
| 异步触达 | `RadarDeliveryPool` | 4 | 1 | 5000 ms | outbox 发布、汇总落库、投递、重试 |

共性参数：idleTimeout=300000 ms，maxLifetime=1200000 ms，validationTimeout=1000 ms。四个池合计 max=19、min=5；在 2C4G 目标上给 MySQL 留出连接余量，同时把“采集慢事务”“匹配批量写”“推送渠道调用”与 Web 读隔离，避免一个工作负载占满总连接池。

### 2.2 路由实现

- `WorkloadRoutingDataSource` 默认路由 `WEB_READ`；没有显式上下文的线程（包括热门榜后台刷新线程）走 Web 池。
- 关键边界显式设置上下文：
  - `JobCrawlService`：单源采集整体在 `CRAWL` 中，`TransactionTemplate` 创建事务时已经持有采集上下文。
  - `MatchingService`：`matchJob` 外层包 `MATCHING`；`BaselineBenchmarkService` 的整次匹配基准也在 `MATCHING` 中，连基准准备查询也不落到 Web 池。
  - `RuleIndexService`：规则表指纹读取和规则加载包 `MATCHING`。
  - `DispatchMessageService`：在进入 `DeliveryService` 的 `@Transactional` 之前设置 `DELIVERY`，保证事务连接来自触达池。
  - `OutboxPublisher`、`DigestDispatchService`、`DeliveryRetryService`：显式在 `DELIVERY` 中执行；`DeliveryRetryService` 改为在上下文内用 `TransactionTemplate` 开事务，避免事务开启早于路由上下文。
- Hikari 指标可通过 `GET /actuator/metrics/hikaricp.connections.acquire?tag=pool:<poolName>` 查看；四个池会以各自 `pool` tag 暴露。

### 2.3 验证结果

数据来源：[hikari-pool-verification.json](results/hikari-pool-verification.json)。使用进程内 `hikaricp.connections.acquire` 计数在动作前后做差：

| 触发动作 | WebRead | Crawl | Matching | Delivery |
|---|---:|---:|---:|---:|
| `GET /api/jobs?size=20` | +1 | 0 | 0 | 0 |
| 小规模匹配基准（5 事件） | 0 | 0 | +14 | 0 |
| `POST /api/crawl/MEITUAN`（306 条技术岗） | 0 | +3 | +1 | +1 |
| 重复 NOTIFY_DISPATCH 投递（Webhook） | 0 | 0 | +3 | +102 |

采集和投递动作里出现少量匹配/触达池获取，来自同一时间窗口内后台规则刷新、outbox/投递消费者等并发任务，不是该动作本身的主路由；各主动作只命中自己的目标池。采集与投递均成功：Meituan fetched=306，deliveryId=9 状态 `SUCCESS`。

## 3. 新数据源

### 3.1 接入结果

新增适配器：`AlibabaJobAdapter`、`KuaishouJobAdapter`、`XiaohongshuJobAdapter`、`MeituanJobAdapter`、`BilibiliJobAdapter`。新增 `PublicApiHttp` 复用 JSON HTTP 错误处理和分页限速；前端增加公司标签、筛选项、采集源卡片及“来源状态”展示。

数据来源：[source-integration.json](results/source-integration.json)、[crawl-sources.json](results/crawl-sources.json)。

| 公司 | 默认启用 | 技术类筛选 | 本次抓取数量 | 备注 |
|---|---|---:|---:|---|
| 阿里 `ALIBABA` | 是 | `subCategories=11` | 793 | 自动发现当前批次；CSRF Cookie + `X-XSRF-TOKEN` |
| 小红书 `XIAOHONGSHU` | 是 | `jobType=tech` | 261 | intern + campus 两池按 `positionId` 去重 |
| 美团 `MEITUAN` | 是 | `jobFamily=技术类` | 306 | 列表含完整 JD，按部门/职类本地过滤，不逐条请求详情 |
| 哔哩哔哩 `BILIBILI` | 是 | `postCodeList=[01]` | 115 | 匿名 CSRF；CSRF 失效时刷新重试一次 |
| 快手 `KUAISHOU` | **否** | `algorithm + engeering` | 0（未访问） | `campus.kuaishou.cn/robots.txt` 当前为 `Disallow: /`；默认关闭 |

`GET /api/crawl/sources` 返回 7 个来源及 enabled 状态；快手直接调用会立即返回 `SOURCE_DISABLED`（1 ms），不会发起 HTTP 访问。确认站点授权后才通过 `RADAR_CRAWL_KUAISHOU_ENABLED=true` 开启。

### 3.2 各来源实现要点

- **阿里**：先 GET 官方校园页拿 HttpOnly 的 `XSRF-TOKEN`，后续 `listBatch` / `position/search` 均同时带 Cookie 和 `X-XSRF-TOKEN`；每次运行动态发现当前批次（按年份合并 topTalentPlan，批次 ID 去重）；筛选字段必须是字符串 `subCategories`（数组会 400），实习批次保留无年份的日常/研究型项目。
- **快手**：通过公开 sub-project 列表取各类型最大年份批次，按 `projectType` 和年份自动选当前批次；技术岗用 `positionCategoryCodes=["algorithm","engeering"]`（`tech` 在字典里已停用）。由于 robots 限制，代码保留但生产默认禁用。
- **小红书**：`campus` 池包含一部分实习，先加载 `intern` 池再按 `positionId` 合并，避免重复；不能仅按 projectId 过滤，只用官方 `jobType=tech` 筛选；实习项目（如 Ace）从 campus 池按项目/标题中的“实习”归类为 `INTERN`，链接使用对应 campus 路径。
- **美团**：请求 `jobType[].code=1/2`（校招/实习），`pageSize=200`；接口无服务端技术类筛选，拉取后按 `jobFamily=技术类` 本地过滤；`jobDuty/jobRequirement` 列表已带，故不调用详情接口。
- **哔哩哔哩**：先取匿名 CSRF，再请求 `positionList`；`postCodeList=["01"]` 为技术类（`postCodeName` 均应为技术类），校招/实习分别请求；描述字段混合职责与要求，按“任职要求/工作要求/岗位要求…”标记拆分；CSRF 流程不存登录态。
- **前端**：首页公司筛选项由 `COMPANY_META` 驱动；新增热门榜区域；采集页有 7 个来源卡片，快手卡片根据来源状态禁用并显示原因。后端 `SubscriptionService` 默认公司集合已扩展。

### 3.3 验证与限制

- 阿里/小红书/美团/B站均已实际调用官网接口并成功落库（压测库）；快手未发起采集。美团、B站测试库在本次过滤前已有上一轮全类目样本，所以本轮 `insertedCount=0`，但最终 `fetchedCount` 为 306/115，与官方技术类快照一致。
- 内部接口均无公开稳定契约；后续站点改版可能调整字段或路径，需要观察 `failure` 比例和接口结构。
- 美团/快手/小红书缺少可用部门字段，B站也无结构化部门；当前保留原始类别/方向，不伪造部门。
- 阿里 `circleNames` 可能是多业务线列表，部门字段会拼接多个业务线名称。

## 4. 测试与剩余事项

- 已通过：`mvn -o -q -DskipTests package`；`npm.cmd run typecheck`；`npm.cmd run build`。
- 已复测：热门榜逻辑过期/异步刷新；四池 acquire 计数路由；`GET /api/crawl/sources`；新来源真实采集；快手禁用路径。
- 未在本轮重新做完整 HTTP QPS/P99 对比。本轮新来源在压测库增加了约 2,000 行岗位数据（且美团/B站保留上一轮全类目样本），旧性能报告的数据口径已改变；四池与缓存改动带来的吞吐回归应使用干净压测库或目标 2C4G 环境重新跑一轮，并与 `docs/optimized/OPTIMIZATION_REPORT.md` 分开展示。
- 仍需完成：快手授权确认、JMeter 场景化压测、Docker/CI/CD、故障注入开关、目标环境最终复测。热门榜目前按开招时间排序；如要真实“人气”榜，需要后续引入曝光/点击数据。
- 仍待处理：旧 DirectMail AccessKey 轮换；本地新提交与标签尚未推送到 GitHub（本会话没有 GitHub 凭据）。

## 5. 补充：定时采集

- 新增 `CrawlScheduler`，默认每天 `06:00–23:45` 每 15 分钟（cron `0 */15 6-23 * * *`，`Asia/Shanghai`）触发 `JobCrawlService.crawlAll("SCHEDULED")`；`00:00–05:59` 不采集。`crawlAll` 使用独立线程池按 `radar.crawl.concurrency`（默认 3）并发采集不同来源，每个来源内部仍按分页间隔限速；同一来源用独立锁防重入，`crawlAll` 与手工单源通过全量锁/来源锁协调。单源失败只写该源的 `crawl_run_log`，不会中断后续来源。快手来源处于禁用状态时会在 `crawlAll` 中被跳过。
- 采集频率与邮件汇总解耦：`DigestScheduler` 仍为 `09:00 / 13:00 / 18:00`，网站实时刷新频率提高不会增加邮件次数；新增/变更岗位先由采集触发的 outbox 与匹配链路处理，在下一次汇总时发送。
- `bench` profile 默认关闭定时采集，避免影响压测。可通过 `RADAR_CRAWL_SCHEDULE_ENABLED`、`RADAR_CRAWL_SCHEDULE_CRON`、`RADAR_CRAWL_SCHEDULE_ZONE` 覆盖。
- 运行时验证：临时把 cron 改为当天 `14:34`，实例于 14:34:00 自动触发，按顺序执行 6 个启用来源，耗时 116.6 秒；5 个成功，B站因 CSRF 接口临时超时失败。失败没有阻塞后面的美团、网易、小红书；随后手工重试 B站成功（115 条）。结果见 [scheduled-crawl-verification.json](results/scheduled-crawl-verification.json)。
- 定时任务未对瞬时网络错误自动重试整源；失败记录保留在采集日志中，当前策略是下一次定时周期再补采。
- 来源并发验证：全量手工触发 `/api/crawl/all`，默认并发 3，6 个启用来源全部成功，总耗时约 32 秒（单个来源耗时 4.9–31.8 秒，存在明显重叠）；结果见 [parallel-crawl-verification.json](results/parallel-crawl-verification.json)。

## 6. 真实 DirectMail 订阅端到端验证

- 使用 IDEA 运行配置中的真实 DirectMail AccessKey，启动 `dev,bench` 实例、真实 RabbitMQ `radar-bench` vhost 和 5173 前端。
- 流程结果：创建邮箱订阅（PENDING、规则停用）→ DirectMail 真实提交确认邮件 → 用户在邮箱中点击确认链接（规则启用、订阅 ACTIVE）→ 通过匹配生成待汇总候选 → `/api/admin/digests/run` 生成汇总投递 → outbox + RabbitMQ 消费 → DirectMail 真实发送汇总邮件 → 用户确认两封邮件均收到、管理/退订链接可用。
- 结果文件：[subscription-e2e-verification.json](results/subscription-e2e-verification.json)。测试邮箱已脱敏；测试数据只在 bench 库中。
- 说明：为避免等待一次新抓取，匹配环节使用了一条 NETEASE 模拟测试岗位触发候选；真实采集、outbox 与匹配链路的验证见前文及历史结果。
