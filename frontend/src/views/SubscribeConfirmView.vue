<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { SEND_TIME_TEXT, jobTypeLabel, tagLabel } from '../constants'
import { confirmSubscription, type SubscriptionRecord } from '../services/subscription'

const route = useRoute()
const token = typeof route.query.token === 'string' ? route.query.token : ''

const state = ref<'loading' | 'success' | 'error'>('loading')
const errorMessage = ref('')
const mode = ref<'api' | 'demo'>('demo')
const subscription = ref<SubscriptionRecord | null>(null)

onMounted(async () => {
  if (!token) {
    state.value = 'error'
    errorMessage.value = '链接缺少确认参数'
    return
  }
  try {
    const result = await confirmSubscription(token)
    mode.value = result.mode
    subscription.value = result.subscription ?? null
    state.value = 'success'
  } catch (error) {
    state.value = 'error'
    errorMessage.value = error instanceof Error ? error.message : '确认失败，请稍后重试'
  }
})
</script>

<template>
  <div class="result-page">
    <section class="result-card">
      <template v-if="state === 'loading'">
        <h1>正在确认订阅</h1>
        <p class="result-desc">请稍候，正在验证确认链接。</p>
      </template>

      <template v-else-if="state === 'error'">
        <h1>无法确认订阅</h1>
        <p class="result-desc">{{ errorMessage }}</p>
        <p class="result-desc">可以返回岗位列表重新填写邮箱获取新的确认链接。</p>
        <div class="result-actions">
          <RouterLink to="/" class="btn primary">返回岗位列表</RouterLink>
        </div>
      </template>

      <template v-else>
        <h1>订阅已确认</h1>
        <p class="result-desc">之后会在每天 {{ SEND_TIME_TEXT }} 把新岗位汇总发送到你的邮箱。</p>

        <dl v-if="subscription" class="summary">
          <div>
            <dt>邮箱</dt>
            <dd>{{ subscription.email }}</dd>
          </div>
          <div>
            <dt>关注类型</dt>
            <dd>{{ subscription.jobTypes.map(jobTypeLabel).join('、') || '不限' }}</dd>
          </div>
          <div>
            <dt>城市</dt>
            <dd>{{ subscription.cities.join('、') || '不限' }}</dd>
          </div>
          <div>
            <dt>方向</dt>
            <dd>{{ subscription.tags.map(tagLabel).join('、') || '不限' }}</dd>
          </div>
          <div>
            <dt>发送时间</dt>
            <dd>每天 {{ SEND_TIME_TEXT }}</dd>
          </div>
        </dl>

        <p v-if="mode === 'demo'" class="demo-note">
          当前还未接入邮件服务，这次确认只保存在当前浏览器中，用于预览页面流程。
        </p>

        <div class="result-actions">
          <RouterLink to="/" class="btn primary">查看岗位</RouterLink>
          <RouterLink
            :to="{ name: 'subscribe-manage', query: { token } }"
            class="btn secondary"
          >
            管理 / 退订
          </RouterLink>
        </div>
      </template>
    </section>
  </div>
</template>

<style scoped>
.result-page {
  max-width: 640px;
  margin: 36px auto 0;
}

.result-card {
  padding: 28px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

.result-card h1 {
  font-size: 20px;
  font-weight: 600;
}

.result-desc {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.8;
}

.summary {
  display: grid;
  grid-template-columns: 80px minmax(0, 1fr);
  gap: 10px 12px;
  margin: 22px 0 0;
  padding: 16px 0 0;
  border-top: 1px solid var(--line);
}

.summary > div {
  display: contents;
}

.summary dt {
  color: var(--muted);
  font-size: 12px;
}

.summary dd {
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
  word-break: break-word;
}

.demo-note {
  margin-top: 16px;
  padding: 9px 10px;
  border: 1px solid #fde68a;
  border-radius: 6px;
  color: #92400e;
  background: #fffbeb;
  font-size: 12px;
  line-height: 1.7;
}

.result-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 22px;
}

.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid transparent;
  border-radius: 6px;
  font-size: 13px;
}

.btn.primary {
  color: #ffffff;
  background: var(--teal);
}

.btn.secondary {
  border-color: var(--line);
  color: var(--ink-2);
  background: var(--surface);
}

.btn:hover {
  opacity: 0.88;
}

@media (max-width: 640px) {
  .result-page {
    margin-top: 20px;
  }

  .result-card {
    padding: 20px;
  }
}
</style>
