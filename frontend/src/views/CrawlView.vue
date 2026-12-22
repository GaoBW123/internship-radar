<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import CompanyBadge from '../components/CompanyBadge.vue'
import { COMPANY_META, CRAWL_STATUS_META } from '../constants'
import { useAdminCrawlRuns } from '../composables/useAdminCrawlRuns'
import { useRadarStore } from '../stores/radar'
import { fetchCrawlSources } from '../api/radar'
import type { CompanyCode, CrawlRunLog } from '../types'
import { formatDateTime, formatDuration } from '../utils/format'

interface SourceCard {
  code: CompanyCode
  name: string
  tagline: string
  description: string
  filters: string[]
}

const store = useRadarStore()
const sourceStatus = ref<Record<string, { enabled: boolean; disabledReason: string }>>({})
const {
  runs: crawlRuns,
  total: crawlTotal,
  loading: crawlLoading,
  error: crawlError,
  needsToken: crawlNeedsToken,
  reload: reloadCrawlRuns,
} = useAdminCrawlRuns()

let refreshTimer: number | undefined

const sources: SourceCard[] = [
  {
    code: 'BAIDU',
    name: '百度招聘',
    tagline: '校招 + 实习 · 官网技术类',
    description: '按官网 postType=1 只抓取技术类岗位，详情链接使用官网大写类型。',
    filters: ['postType=1 · 技术', 'INTERN / GRADUATE', '20 条/页 · 最多 30 页'],
  },
  {
    code: 'NETEASE',
    name: '网易招聘',
    tagline: '校招 + 实习 · 技术与游戏方向',
    description: '校招按 positionType 筛选技术与人工智能；实习按 postType 筛选技术、游戏程序、游戏测试和人工智能。',
    filters: ['校招 positionType=1/2', '实习 postType=01/03/05/07', 'project 103 · workType=1'],
  },
  {
    code: 'ALIBABA',
    name: '阿里招聘',
    tagline: '校招 + 实习 · 技术类',
    description: '每次先自动发现当前招聘批次，带匿名 XSRF 校验；只抓取技术类，批次与岗位均按 ID 去重。',
    filters: ['批次自动发现', 'subCategories=11 · 技术类', '100 条/页'],
  },
  {
    code: 'KUAISHOU',
    name: '快手招聘',
    tagline: '校招 + 实习 · 算法 + 工程',
    description: '自动发现当前届批次并筛算法/工程类；站点 robots.txt 当前为 Disallow: /，默认关闭，确认授权后才可启用。',
    filters: ['robots.txt 待授权', '当前届批次', 'algorithm + engeering'],
  },
  {
    code: 'XIAOHONGSHU',
    name: '小红书招聘',
    tagline: '校招 + 实习 · 技术方向',
    description: '按官方 tech 职类筛选；campus 与 intern 两池按 positionId 去重，Ace 等实习项目按项目名称归类。',
    filters: ['jobType=tech', 'campus + intern 去重', '100 条/页'],
  },
  {
    code: 'MEITUAN',
    name: '美团招聘',
    tagline: '校招 + 实习 · 技术类',
    description: '列表接口直接含完整 JD；拉取后按 jobFamily=技术类本地过滤，不调用逐条详情接口。',
    filters: ['jobFamily=技术类', 'pageSize=200', '列表含完整 JD'],
  },
  {
    code: 'BILIBILI',
    name: '哔哩哔哩招聘',
    tagline: '校招 + 实习 · 技术类（AI 可选）',
    description: '先获取匿名 CSRF，再用 postCodeList 筛选；默认技术类 01，可配置追加 AI 类 13，无需登录。',
    filters: ['postCodeList=01', '匿名 CSRF', '100 条/页'],
  },
]

function isSourceEnabled(code: CompanyCode) {
  const status = sourceStatus.value[code]
  if (status) return status.enabled
  return code !== 'KUAISHOU'
}

function sourceDisabledReason(code: CompanyCode) {
  const status = sourceStatus.value[code]
  if (status) return status.disabledReason
  return code === 'KUAISHOU' ? '站点 robots.txt 未授权，默认关闭' : ''
}

onMounted(async () => {
  try {
    const list = await fetchCrawlSources()
    sourceStatus.value = Object.fromEntries(
      list.map((item) => [
        item.companyCode,
        { enabled: item.enabled, disabledReason: item.disabledReason },
      ]),
    )
  } catch {
    // 后端离线时保留默认开关：快手关闭，其余按可用来源展示
  }
  refreshTimer = window.setInterval(() => {
    if (!crawlNeedsToken.value) {
      void reloadCrawlRuns()
    }
  }, 30_000)
})

onUnmounted(() => {
  if (refreshTimer) {
    window.clearInterval(refreshTimer)
  }
})

const sortedRuns = computed(() =>
  [...crawlRuns.value].sort((a, b) => b.startedAt.localeCompare(a.startedAt)).slice(0, 100),
)

function lastRun(companyCode: CompanyCode): CrawlRunLog | undefined {
  return sortedRuns.value.find((run) => run.companyCode === companyCode)
}

function triggerLabel(type: string) {
  if (type === 'MANUAL') return '手动'
  if (type === 'SCHEDULED') return '定时'
  if (type === 'DEMO') return '演示'
  return type
}

function isLoading(companyCode: CompanyCode) {
  return Boolean(store.crawlLoading[companyCode] || store.crawlLoading.ALL)
}

function notifyResult(runs: CrawlRunLog[], demo: boolean) {
  if (demo) {
    ElMessage.warning('后端未连接，已生成演示采集记录')
    return
  }
  const totalFetched = runs.reduce((sum, run) => sum + run.fetchedCount, 0)
  const totalInserted = runs.reduce((sum, run) => sum + run.insertedCount, 0)
  ElMessage.success(`采集完成：拉取 ${totalFetched} 条，新增 ${totalInserted} 条`)
}

async function trigger(companyCode: CompanyCode) {
  const result = await store.triggerCrawl(companyCode)
  notifyResult(result.runs, result.demo)
  if (!result.demo) {
    await reloadCrawlRuns()
  }
}

async function triggerAll() {
  const result = await store.triggerAllCrawl()
  notifyResult(result.runs, result.demo)
  if (!result.demo) {
    await reloadCrawlRuns()
  }
}
</script>

<template>
  <div class="page-stack crawl-page">
    <section class="crawl-toolbar">
      <div class="toolbar-left">
        <span class="soft-pill teal"><span class="dot green" /> 手动触发 · 官网筛选参数已生效</span>
        <span class="muted">不同来源按并发度并行采集，单个来源内部分页仍限速；全部采集会等待所有来源完成</span>
      </div>
      <el-button type="primary" :loading="Boolean(store.crawlLoading.ALL)" @click="triggerAll">
        <el-icon><Refresh /></el-icon>
        全部采集
      </el-button>
    </section>

    <el-alert
      v-if="store.backendOnline === false"
      type="warning"
      :closable="false"
      show-icon
      title="后端未连接，采集按钮会生成演示记录"
      description="启动 Spring Boot 后端后刷新页面，采集结果会写入真实的 crawl_run_log 与 job_posting。"
    />

    <section class="source-grid">
      <article v-for="source in sources" :key="source.code" class="surface-card source-card">
        <div class="source-top">
          <div class="source-identity">
            <div
              class="source-emblem"
              :style="{
                color: COMPANY_META[source.code].color,
                backgroundColor: COMPANY_META[source.code].soft,
              }"
            >
              {{ COMPANY_META[source.code].short }}
            </div>
            <div>
              <h3>{{ source.name }}</h3>
              <p>{{ source.tagline }}</p>
            </div>
          </div>
          <CompanyBadge :code="source.code" />
        </div>

        <p class="source-desc">{{ source.description }}</p>

        <div class="filter-pills">
          <span v-for="item in source.filters" :key="item" class="filter-pill">{{ item }}</span>
        </div>

        <div v-if="lastRun(source.code)" class="last-run">
          <div class="last-head">
            <span class="field-label">最近一次采集</span>
            <span class="last-time">{{ formatDateTime(lastRun(source.code)!.startedAt) }}</span>
          </div>
          <div class="last-row">
            <el-tag
              :type="CRAWL_STATUS_META[lastRun(source.code)!.status].type"
              effect="light"
              round
            >
              {{ CRAWL_STATUS_META[lastRun(source.code)!.status].label }}
            </el-tag>
            <span class="last-trigger">{{ triggerLabel(lastRun(source.code)!.triggerType) }}触发</span>
            <span class="last-duration">耗时 {{ formatDuration(lastRun(source.code)!.durationMs) }}</span>
          </div>
          <div class="last-stats">
            <div><span class="stat-num num">{{ lastRun(source.code)!.fetchedCount }}</span><span class="stat-label">拉取</span></div>
            <div><span class="stat-num num">{{ lastRun(source.code)!.insertedCount }}</span><span class="stat-label">新增</span></div>
            <div><span class="stat-num num">{{ lastRun(source.code)!.updatedCount }}</span><span class="stat-label">更新</span></div>
            <div><span class="stat-num num">{{ lastRun(source.code)!.offlinedCount }}</span><span class="stat-label">下线</span></div>
          </div>
        </div>
        <div v-else class="last-run empty-last">尚未执行采集</div>

        <div class="source-foot">
          <span class="muted">
            {{ isSourceEnabled(source.code) ? '单源手动触发' : sourceDisabledReason(source.code) }}
          </span>
          <el-button
            type="primary"
            plain
            :loading="isLoading(source.code)"
            :disabled="Boolean(store.crawlLoading.ALL) || !isSourceEnabled(source.code)"
            @click="trigger(source.code)"
          >
            <el-icon><Refresh /></el-icon>
            {{ isSourceEnabled(source.code) ? '手动采集' : '来源未启用' }}
          </el-button>
        </div>
      </article>
    </section>

    <section class="surface-card history-card">
      <div class="history-head">
        <div>
          <div class="section-kicker">Crawl history</div>
          <h3>采集运行日志</h3>
          <p>对应 crawl_run_log，记录每次采集的拉取量与异常信息</p>
        </div>
        <span class="soft-pill">
          {{ sortedRuns.length === crawlTotal ? `${crawlTotal} 条记录` : `最近 ${sortedRuns.length} / 共 ${crawlTotal} 条` }}
        </span>
      </div>

      <el-table
        v-loading="crawlLoading"
        :data="sortedRuns"
        row-key="id"
        :empty-text="crawlNeedsToken ? '设置管理员令牌后查看采集记录' : crawlError ? '加载采集记录失败' : '暂无采集记录'"
      >
        <el-table-column label="开始时间" width="132">
          <template #default="{ row }">
            <span class="muted">{{ formatDateTime(row.startedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="112">
          <template #default="{ row }">
            <CompanyBadge :code="row.companyCode" />
          </template>
        </el-table-column>
        <el-table-column label="触发" width="78">
          <template #default="{ row }">
            <span class="trigger-pill" :class="{ demo: row.triggerType === 'DEMO' }">
              {{ triggerLabel(row.triggerType) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="92">
          <template #default="{ row }">
            <el-tooltip
              :disabled="!row.errorMsg"
              :content="`${row.errorCode ? row.errorCode + ': ' : ''}${row.errorMsg || ''}`"
              placement="top"
            >
              <el-tag :type="CRAWL_STATUS_META[row.status as keyof typeof CRAWL_STATUS_META].type" effect="light" round>
                {{ CRAWL_STATUS_META[row.status as keyof typeof CRAWL_STATUS_META].label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="拉取" width="68">
          <template #default="{ row }"><span class="num">{{ row.fetchedCount }}</span></template>
        </el-table-column>
        <el-table-column label="新增" width="68">
          <template #default="{ row }"><span class="num">{{ row.insertedCount }}</span></template>
        </el-table-column>
        <el-table-column label="更新" width="68">
          <template #default="{ row }"><span class="num">{{ row.updatedCount }}</span></template>
        </el-table-column>
        <el-table-column label="下线" width="68">
          <template #default="{ row }"><span class="num">{{ row.offlinedCount }}</span></template>
        </el-table-column>
        <el-table-column label="耗时" width="90">
          <template #default="{ row }"><span class="num">{{ formatDuration(row.durationMs) }}</span></template>
        </el-table-column>
        <el-table-column label="错误" min-width="150">
          <template #default="{ row }">
            <span v-if="row.errorMsg" class="error-text" :title="row.errorMsg">
              {{ row.errorCode ? `${row.errorCode} · ` : '' }}{{ row.errorMsg }}
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<style scoped>
.crawl-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.toolbar-left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.source-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}

.source-card {
  display: flex;
  min-width: 0;
  flex-direction: column;
  padding: 22px 22px 18px;
}

.source-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}

.source-identity {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.source-emblem {
  display: grid;
  flex: 0 0 42px;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 13px;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.source-identity h3 {
  color: #0f172a;
  font-size: 17px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.source-identity p {
  margin-top: 3px;
  color: #94a3b8;
  font-size: 11px;
}

.source-desc {
  min-height: 38px;
  margin-top: 16px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.75;
}

.filter-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 12px;
}

.filter-pill {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 9px;
  border: 1px solid #e2e8f0;
  border-radius: 7px;
  color: #475569;
  background: #f8fafc;
  font-size: 10px;
  font-weight: 600;
}

.last-run {
  margin-top: 18px;
  padding: 14px;
  border-radius: 14px;
  background: #f8fafc;
}

.last-run.empty-last {
  color: #94a3b8;
  font-size: 12px;
  text-align: center;
}

.last-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.field-label {
  color: #94a3b8;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.last-time {
  color: #64748b;
  font-size: 10px;
}

.last-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 9px;
  margin-top: 11px;
  font-size: 11px;
}

.last-trigger,
.last-duration {
  color: #64748b;
}

.last-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-top: 13px;
  padding-top: 12px;
  border-top: 1px solid #eef2f7;
}

.last-stats > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stat-num {
  color: #1e293b;
  font-size: 18px;
  font-weight: 800;
  letter-spacing: -0.03em;
  line-height: 1.2;
}

.stat-label {
  color: #94a3b8;
  font-size: 10px;
}

.source-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid #f1f5f9;
  font-size: 11px;
}

.history-card {
  min-width: 0;
  padding: 22px 24px 16px;
}

.history-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.history-head h3 {
  color: #0f172a;
  font-size: 16px;
  font-weight: 700;
}

.history-head p {
  margin-top: 4px;
  color: #94a3b8;
  font-size: 12px;
}

.trigger-pill {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 7px;
  color: #475569;
  background: #f1f5f9;
  font-size: 10px;
  font-weight: 700;
}

.trigger-pill.demo {
  color: #b45309;
  background: #fffbeb;
}

.error-text {
  display: block;
  overflow: hidden;
  color: #be123c;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 1100px) {
  .source-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .source-card,
  .history-card {
    padding: 16px 14px 12px;
  }

  .last-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    row-gap: 12px;
  }

  .source-foot {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
