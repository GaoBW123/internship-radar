<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { companyLabel, jobTypeLabel, tagLabel } from '../constants'
import { useAdminSubscribers } from '../composables/useAdminSubscribers'
import { useAdminStore } from '../stores/admin'
import type { AdminSubscriber } from '../types'
import { formatDateTime } from '../utils/format'

const adminStore = useAdminStore()
const { subscribers, loading, error, needsToken, reload } = useAdminSubscribers()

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

const activeCount = computed(
  () => subscribers.value.filter((item) => item.status === 'ACTIVE').length,
)
const pendingCount = computed(
  () => subscribers.value.filter((item) => item.status === 'PENDING').length,
)
const unsubscribedCount = computed(
  () => subscribers.value.filter((item) => item.status === 'UNSUBSCRIBED').length,
)
const hasData = computed(() => !needsToken.value && !error.value)

function statusOf(item: AdminSubscriber) {
  if (item.status === 'UNSUBSCRIBED') return { label: '已退订', type: 'info' as const }
  if (item.status === 'ACTIVE') return { label: '已确认', type: 'success' as const }
  return { label: '待确认', type: 'warning' as const }
}
</script>

<template>
  <div class="page-stack">
    <section class="subscriber-toolbar">
      <div class="toolbar-text">
        <span class="toolbar-title">真实订阅者</span>
        <span class="muted">用户通过邮件链接确认或退订；新增订阅后页面会自动刷新。</span>
      </div>
      <el-button size="small" :loading="loading" @click="reload">刷新</el-button>
    </section>

    <el-alert
      v-if="needsToken"
      type="warning"
      :closable="false"
      show-icon
      title="需要管理员令牌"
      description="请点击右上角“设置管理员令牌”，填写 X-Admin-Token 后查看真实订阅者。"
    />
    <el-alert v-else-if="error" type="error" :closable="false" show-icon :title="error" />

    <section class="summary-grid">
      <div class="summary-box">
        <span>全部订阅</span>
        <strong>{{ hasData ? subscribers.length : '—' }}</strong>
      </div>
      <div class="summary-box">
        <span>已确认</span>
        <strong>{{ hasData ? activeCount : '—' }}</strong>
      </div>
      <div class="summary-box">
        <span>待确认</span>
        <strong>{{ hasData ? pendingCount : '—' }}</strong>
      </div>
      <div class="summary-box">
        <span>已退订</span>
        <strong>{{ hasData ? unsubscribedCount : '—' }}</strong>
      </div>
    </section>

    <section class="surface-card subscribers-card">
      <el-table
        v-loading="loading"
        :data="subscribers"
        row-key="id"
        :empty-text="needsToken ? '请先设置管理员令牌' : error ? '加载失败，请点击刷新' : '暂无订阅者'"
      >
        <el-table-column label="邮箱" min-width="210">
          <template #default="{ row }">
            <span class="email">{{ row.email }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusOf(row).type" effect="light" round>{{ statusOf(row).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="公司" width="100">
          <template #default="{ row }">
            {{ row.companies.map(companyLabel).join('、') || '不限' }}
          </template>
        </el-table-column>
        <el-table-column label="关注类型" width="110">
          <template #default="{ row }">
            {{ row.jobTypes.map(jobTypeLabel).join('、') || '不限' }}
          </template>
        </el-table-column>
        <el-table-column label="城市" min-width="110">
          <template #default="{ row }">
            {{ row.cities.join('、') || '不限' }}
          </template>
        </el-table-column>
        <el-table-column label="方向" min-width="150">
          <template #default="{ row }">
            <span v-if="row.tags.length" class="tag-list">
              <span v-for="tag in row.tags" :key="tag" class="tag-chip">{{ tagLabel(tag) }}</span>
            </span>
            <span v-else class="muted">不限</span>
          </template>
        </el-table-column>
        <el-table-column label="订阅时间" width="110">
          <template #default="{ row }">
            <span class="muted">{{ formatDateTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="确认时间" width="110">
          <template #default="{ row }">
            <span class="muted">{{ formatDateTime(row.confirmedAt) }}</span>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<style scoped>
.subscriber-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #fafafa;
  font-size: 12px;
}

.toolbar-text {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 10px;
}

.toolbar-title {
  color: var(--ink-2);
  font-weight: 500;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.summary-box {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

.summary-box span {
  color: var(--muted);
  font-size: 12px;
}

.summary-box strong {
  color: var(--ink);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}

.subscribers-card {
  min-width: 0;
  padding: 14px 18px 10px;
  overflow: hidden;
}

.email {
  color: var(--ink-2);
  font-size: 13px;
  word-break: break-all;
}

@media (max-width: 800px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
