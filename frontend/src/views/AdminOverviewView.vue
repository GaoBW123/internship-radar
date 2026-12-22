<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import {
  CHANNEL_META,
  CRAWL_STATUS_META,
  DELIVERY_STATUS_META,
  SEND_TIME_TEXT,
  companyLabel,
} from '../constants'
import { useAdminDeliveries } from '../composables/useAdminDeliveries'
import { useAdminCrawlRuns } from '../composables/useAdminCrawlRuns'
import { useAdminSubscribers } from '../composables/useAdminSubscribers'
import { formatDateTime, formatDuration, maskTarget } from '../utils/format'

const { subscribers, needsToken: subscribersNeedToken } = useAdminSubscribers()
const {
  deliveries,
  error: deliveriesError,
  needsToken: deliveriesNeedToken,
} = useAdminDeliveries()
const {
  runs: crawlRuns,
  total: crawlTotal,
  error: crawlError,
  needsToken: crawlNeedsToken,
  reload: reloadCrawlRuns,
} = useAdminCrawlRuns()

let refreshTimer: number | undefined

onMounted(() => {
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

const activeSubscribers = computed(
  () => subscribers.value.filter((item) => item.status !== 'UNSUBSCRIBED').length,
)
const confirmedSubscribers = computed(
  () => subscribers.value.filter((item) => item.status === 'ACTIVE').length,
)

const latestCrawl = computed(
  () => [...crawlRuns.value].sort((a, b) => b.startedAt.localeCompare(a.startedAt))[0] ?? null,
)

const recentRuns = computed(
  () => [...crawlRuns.value].sort((a, b) => b.startedAt.localeCompare(a.startedAt)).slice(0, 5),
)

const crawlUsable = computed(() => !crawlNeedsToken.value && !crawlError.value)
const recentDeliveries = computed(() => deliveries.value.slice(0, 5))
const successfulDeliveries = computed(
  () => deliveries.value.filter((item) => item.status === 'SUCCESS').length,
)
const pendingDeliveries = computed(
  () => deliveries.value.filter((item) => item.status === 'PENDING' || item.status === 'FAILED').length,
)
const deadDeliveries = computed(
  () => deliveries.value.filter((item) => item.status === 'DEAD').length,
)
const deliveriesUsable = computed(() => !deliveriesNeedToken.value && !deliveriesError.value)

const metrics = computed(() => [
  {
    label: '订阅用户',
    value: subscribersNeedToken.value ? '—' : activeSubscribers.value,
    hint: subscribersNeedToken.value ? '需设置管理员令牌' : `已确认 ${confirmedSubscribers.value}`,
  },
  {
    label: '采集记录',
    value: crawlUsable.value ? crawlTotal.value : '—',
    hint: crawlNeedsToken.value
      ? '需设置管理员令牌'
      : crawlError.value
        ? '采集记录加载失败'
        : latestCrawl.value
          ? `最近${CRAWL_STATUS_META[latestCrawl.value.status].label}`
          : '暂无采集记录',
  },
  {
    label: '发送记录',
    value: deliveriesUsable.value ? deliveries.value.length : '—',
    hint: deliveriesUsable.value ? `成功 ${successfulDeliveries.value}` : '需设置管理员令牌',
  },
  {
    label: '待处理发送',
    value: deliveriesUsable.value ? pendingDeliveries.value : '—',
    hint: `死信 ${deadDeliveries.value}`,
  },
])
</script>

<template>
  <div class="page-stack">
    <section class="overview-note">
      固定发送时间：每天 {{ SEND_TIME_TEXT }}（北京时间）。订阅用户、采集记录与发送记录来自真实接口，
      需要管理员令牌；运行监控仍包含演示/模拟数据。
    </section>

    <section class="metric-grid">
      <div v-for="item in metrics" :key="item.label" class="metric-box">
        <span class="metric-label">{{ item.label }}</span>
        <strong class="metric-value num">{{ item.value }}</strong>
        <span class="metric-hint">{{ item.hint }}</span>
      </div>
    </section>

    <section class="overview-grid">
      <div class="surface-card card-pad">
        <div class="section-head">
          <div>
            <h3>最近采集</h3>
            <p>官网岗位采集运行记录</p>
          </div>
          <RouterLink to="/admin/crawl" class="more-link">全部</RouterLink>
        </div>
        <div class="recent-list">
          <div v-for="run in recentRuns" :key="run.id" class="recent-row">
            <div>
              <div class="row-title">{{ companyLabel(run.companyCode) }} · {{ run.fetchedCount }} 条</div>
              <div class="row-sub">
                {{ formatDateTime(run.startedAt) }} · {{ formatDuration(run.durationMs) }}
              </div>
            </div>
            <el-tag :type="CRAWL_STATUS_META[run.status].type" effect="light" round>
              {{ CRAWL_STATUS_META[run.status].label }}
            </el-tag>
          </div>
          <p v-if="!recentRuns.length" class="empty-note">
            {{ crawlNeedsToken ? '设置管理员令牌后查看采集记录' : '暂无采集记录' }}
          </p>
        </div>
      </div>

      <div class="surface-card card-pad">
        <div class="section-head">
          <div>
            <h3>最近发送</h3>
            <p>真实汇总发送与失败重试记录</p>
          </div>
          <RouterLink to="/admin/deliveries" class="more-link">全部</RouterLink>
        </div>
        <div class="recent-list">
          <div v-for="item in recentDeliveries" :key="item.id" class="recent-row">
            <div class="row-main">
              <div class="row-title">{{ item.ruleName }}</div>
              <div class="row-sub">
                {{ CHANNEL_META[item.channel].label }} · {{ maskTarget(item.notifyTarget) }} ·
                {{ formatDateTime(item.sentAt || item.createdAt) }}
              </div>
            </div>
            <el-tag :type="DELIVERY_STATUS_META[item.status].type" effect="light" round>
              {{ DELIVERY_STATUS_META[item.status].label }}
            </el-tag>
          </div>
          <p v-if="!recentDeliveries.length" class="empty-note">暂无发送记录</p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.overview-note {
  padding: 10px 12px;
  border: 1px solid #fde68a;
  border-radius: 6px;
  color: #92400e;
  background: #fffbeb;
  font-size: 12px;
  line-height: 1.7;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.metric-box {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

.metric-label {
  color: var(--muted);
  font-size: 12px;
}

.metric-value {
  color: var(--ink);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
}

.metric-hint {
  color: var(--muted-2);
  font-size: 11px;
}

.overview-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.more-link {
  color: var(--teal);
  font-size: 12px;
  white-space: nowrap;
}

.more-link:hover {
  text-decoration: underline;
}

.recent-list {
  display: flex;
  flex-direction: column;
}

.recent-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 0;
  border-top: 1px solid #f0f1f3;
}

.recent-row:first-child {
  border-top: 0;
  padding-top: 0;
}

.row-main {
  min-width: 0;
}

.row-title {
  overflow: hidden;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-sub {
  margin-top: 3px;
  overflow: hidden;
  color: var(--muted-2);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 960px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .metric-grid {
    grid-template-columns: 1fr;
  }
}
</style>
