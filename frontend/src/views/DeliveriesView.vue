<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CircleCheckFilled, Promotion, Timer, WarningFilled } from '@element-plus/icons-vue'
import StatCard from '../components/StatCard.vue'
import { CHANNEL_META, DELIVERY_STATUS_META } from '../constants'
import { useAdminDeliveries } from '../composables/useAdminDeliveries'
import { AdminAuthError, retryAdminDelivery } from '../services/admin'
import { useAdminStore } from '../stores/admin'
import type { AdminDelivery } from '../types'
import { formatDateTime, maskTarget } from '../utils/format'

const adminStore = useAdminStore()
const { deliveries, loading, error, needsToken, reload } = useAdminDeliveries()
const keyword = ref('')
const statusFilter = ref('ALL')
const channelFilter = ref('ALL')
const retryingId = ref<number | null>(null)

let refreshTimer: number | undefined

onMounted(() => {
  refreshTimer = window.setInterval(() => {
    if (adminStore.token && !needsToken.value) {
      void reload()
    }
  }, 20_000)
})

onUnmounted(() => {
  if (refreshTimer) {
    window.clearInterval(refreshTimer)
  }
})

const hasData = computed(() => !needsToken.value && !error.value)

const filtered = computed(() =>
  [...deliveries.value]
    .filter((item) => {
      if (statusFilter.value !== 'ALL' && item.status !== statusFilter.value) return false
      if (channelFilter.value !== 'ALL' && item.channel !== channelFilter.value) return false
      const kw = keyword.value.trim().toLowerCase()
      if (kw) {
        const corpus = [item.ruleName, item.payloadSummary, item.idempotencyKey, item.errorMsg ?? '']
          .join(' ')
          .toLowerCase()
        if (!corpus.includes(kw)) return false
      }
      return true
    })
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
)

const stats = computed(() => {
  const all = deliveries.value
  const success = all.filter((item) => item.status === 'SUCCESS').length
  const pending = all.filter((item) => item.status === 'PENDING' || item.status === 'FAILED').length
  const dead = all.filter((item) => item.status === 'DEAD').length
  return [
    {
      label: '发送批次',
      value: hasData.value ? String(all.length) : '—',
      trend: '幂等去重',
      hint: '规则 + 时间窗 + 批次',
      tone: 'teal' as const,
      icon: Promotion,
    },
    {
      label: '成功发送',
      value: hasData.value ? String(success) : '—',
      trend: `${Math.round((success / Math.max(1, all.length)) * 100)}% 成功率`,
      hint: '邮件 / 飞书 / Webhook',
      tone: 'indigo' as const,
      icon: CircleCheckFilled,
    },
    {
      label: '待重试',
      value: hasData.value ? String(pending) : '—',
      trend: '阶梯退避',
      hint: '失败后自动重试',
      tone: 'amber' as const,
      icon: Timer,
    },
    {
      label: '死信隔离',
      value: hasData.value ? String(dead) : '—',
      trend: '待人工处理',
      hint: '超过最大重试次数',
      tone: 'rose' as const,
      icon: WarningFilled,
    },
  ]
})

async function retryDelivery(item: AdminDelivery) {
  if (!adminStore.token) {
    adminStore.openTokenDialog()
    return
  }
  retryingId.value = item.id
  try {
    await retryAdminDelivery(adminStore.token, item.id)
    ElMessage.success(`已提交重试 #${item.id}`)
    await reload()
  } catch (caught) {
    if (caught instanceof AdminAuthError) {
      adminStore.openTokenDialog()
    } else {
      ElMessage.error(caught instanceof Error ? caught.message : '重试发送失败')
    }
  } finally {
    retryingId.value = null
  }
}
</script>

<template>
  <div class="page-stack deliveries-page">
    <section class="delivery-toolbar">
      <div class="delivery-summary">
        <span class="soft-pill teal">真实发送记录</span>
        <span class="muted">
          汇总发送时间 09:00 / 13:00 / 18:00；失败后按阶梯退避自动重试，超过上限进入死信
        </span>
      </div>
      <el-button size="small" :loading="loading" @click="reload">刷新</el-button>
    </section>

    <el-alert
      v-if="needsToken"
      type="warning"
      :closable="false"
      show-icon
      title="需要管理员令牌"
      description="请点击右上角“设置管理员令牌”，填写 X-Admin-Token 后查看真实发送记录。"
    />
    <el-alert v-else-if="error" type="error" :closable="false" show-icon :title="error" />

    <section class="kpi-grid">
      <StatCard
        v-for="item in stats"
        :key="item.label"
        :label="item.label"
        :value="item.value"
        :trend="item.trend"
        :hint="item.hint"
        :tone="item.tone"
        :icon="item.icon"
      />
    </section>

    <section class="surface-card delivery-card">
      <div class="delivery-card-head">
        <div>
          <div class="section-kicker">Delivery audit</div>
          <h3>发送明细</h3>
          <p>每次汇总发送都记录目标、状态、重试次数与错误摘要</p>
        </div>
        <div class="filter-row">
          <el-input v-model="keyword" class="keyword-input" clearable placeholder="搜索规则、幂等键或摘要">
            <template #prefix>
              <el-icon><Promotion /></el-icon>
            </template>
          </el-input>
          <el-select v-model="statusFilter" class="filter-select">
            <el-option label="全部状态" value="ALL" />
            <el-option label="待发送" value="PENDING" />
            <el-option label="已发送" value="SUCCESS" />
            <el-option label="失败待重试" value="FAILED" />
            <el-option label="死信" value="DEAD" />
          </el-select>
          <el-select v-model="channelFilter" class="filter-select">
            <el-option label="全部渠道" value="ALL" />
            <el-option
              v-for="(meta, channel) in CHANNEL_META"
              :key="channel"
              :label="meta.label"
              :value="channel"
            />
          </el-select>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="filtered"
        row-key="id"
        :empty-text="needsToken ? '请先设置管理员令牌' : error ? '加载失败，请点击刷新' : '暂无发送记录'"
      >
        <el-table-column label="记录" min-width="165">
          <template #default="{ row }">
            <div class="record-cell">
              <span class="record-id mono">#{{ row.id }}</span>
              <span class="record-key mono">{{ row.idempotencyKey }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="规则" min-width="195">
          <template #default="{ row }">
            <div class="record-cell">
              <span class="rule-name">{{ row.ruleName }}</span>
              <span class="payload">{{ row.payloadSummary }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="岗位" width="60">
          <template #default="{ row }">
            <span class="job-count num">{{ row.jobIds.length }}</span>
          </template>
        </el-table-column>
        <el-table-column label="渠道" width="82">
          <template #default="{ row }">
            <span
              class="channel-chip"
              :style="{
                color: CHANNEL_META[row.channel as keyof typeof CHANNEL_META].color,
                backgroundColor: CHANNEL_META[row.channel as keyof typeof CHANNEL_META].soft,
              }"
            >
              {{ CHANNEL_META[row.channel as keyof typeof CHANNEL_META].label }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="通知目标" min-width="165">
          <template #default="{ row }">
            <span class="target mono" :title="row.notifyTarget">{{ maskTarget(row.notifyTarget) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="112">
          <template #default="{ row }">
            <el-tooltip :disabled="!row.errorMsg" :content="row.errorMsg || ''" placement="top">
              <el-tag
                :type="DELIVERY_STATUS_META[row.status as keyof typeof DELIVERY_STATUS_META].type"
                effect="light"
                round
              >
                {{ DELIVERY_STATUS_META[row.status as keyof typeof DELIVERY_STATUS_META].label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="重试" width="64">
          <template #default="{ row }">
            <span class="retry-count num">{{ row.retryCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="110">
          <template #default="{ row }">
            <span class="muted">{{ formatDateTime(row.sentAt || row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="86" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status !== 'SUCCESS'"
              size="small"
              plain
              type="primary"
              :loading="retryingId === row.id"
              @click="retryDelivery(row)"
            >
              重试
            </el-button>
            <span v-else class="done-mark">已完成</span>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<style scoped>
.delivery-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.delivery-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.delivery-card {
  min-width: 0;
  padding: 22px 24px 16px;
}

.delivery-card-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.delivery-card-head h3 {
  color: #0f172a;
  font-size: 16px;
  font-weight: 700;
}

.delivery-card-head p {
  margin-top: 4px;
  color: #94a3b8;
  font-size: 12px;
}

.filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
}

.keyword-input {
  width: 235px;
}

.filter-select {
  width: 122px;
}

.record-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.record-id {
  color: #0f766e;
  font-size: 11px;
  font-weight: 700;
}

.record-key {
  overflow: hidden;
  max-width: 180px;
  color: #94a3b8;
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rule-name {
  overflow: hidden;
  color: #334155;
  font-size: 12px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.payload {
  overflow: hidden;
  color: #94a3b8;
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.job-count {
  display: inline-grid;
  width: 25px;
  height: 25px;
  place-items: center;
  border-radius: 8px;
  color: #0f766e;
  background: #f0fdfa;
  font-size: 11px;
  font-weight: 700;
}

.channel-chip {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 9px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 700;
  white-space: nowrap;
}

.target {
  display: block;
  overflow: hidden;
  color: #64748b;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.retry-count {
  display: inline-grid;
  width: 25px;
  height: 25px;
  place-items: center;
  border-radius: 8px;
  color: #64748b;
  background: #f1f5f9;
  font-size: 11px;
  font-weight: 700;
}

.done-mark {
  color: #94a3b8;
  font-size: 11px;
}

@media (max-width: 1160px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }

  .delivery-card {
    padding: 16px 14px 12px;
  }

  .filter-row,
  .keyword-input,
  .filter-select {
    width: 100%;
  }
}
</style>
