<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CITY_OPTIONS, SEND_TIME_TEXT, TAG_OPTIONS } from '../constants'
import {
  cancelSubscription,
  getSubscription,
  updateSubscription,
  type SubscriptionRecord,
} from '../services/subscription'
import type { JobType } from '../types'

const route = useRoute()
const token = typeof route.query.token === 'string' ? route.query.token : ''

const loading = ref(true)
const saving = ref(false)
const errorMessage = ref('')
const mode = ref<'api' | 'demo'>('demo')
const subscription = ref<SubscriptionRecord | null>(null)
const unsubscribed = ref(false)

const form = reactive({
  jobTypes: [] as JobType[],
  cities: [] as string[],
  tags: [] as string[],
})

function fillForm(record: SubscriptionRecord) {
  form.jobTypes = [...record.jobTypes]
  form.cities = [...(record.cities ?? [])]
  form.tags = [...(record.tags ?? [])]
}

onMounted(async () => {
  if (!token) {
    loading.value = false
    errorMessage.value = '链接缺少订阅参数'
    return
  }
  try {
    const result = await getSubscription(token)
    mode.value = result.mode
    subscription.value = result.subscription ?? null
    if (!subscription.value) throw new Error('订阅信息不存在')
    fillForm(subscription.value)
    unsubscribed.value = Boolean(subscription.value.unsubscribedAt)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '读取订阅信息失败'
  } finally {
    loading.value = false
  }
})

async function save() {
  if (!subscription.value) return
  if (!form.jobTypes.length) {
    ElMessage.warning('至少选择一种岗位类型')
    return
  }
  saving.value = true
  try {
    const result = await updateSubscription(token, {
      email: subscription.value.email,
      jobTypes: [...form.jobTypes],
      cities: [...form.cities],
      tags: [...form.tags],
    })
    if (result.subscription) {
      subscription.value = result.subscription
      fillForm(result.subscription)
    }
    ElMessage.success('订阅设置已保存')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function cancel() {
  try {
    await ElMessageBox.confirm('取消后将不再收到岗位汇总邮件，可以随时重新订阅。', '取消订阅', {
      type: 'warning',
      confirmButtonText: '取消订阅',
      cancelButtonText: '先不取消',
    })
  } catch {
    return
  }
  try {
    await cancelSubscription(token)
    unsubscribed.value = true
    if (subscription.value) subscription.value.unsubscribedAt = new Date().toISOString()
    ElMessage.success('已取消订阅')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '取消失败，请稍后重试')
  }
}
</script>

<template>
  <div class="result-page">
    <section class="result-card">
      <template v-if="loading">
        <h1>正在读取订阅</h1>
        <p class="result-desc">请稍候。</p>
      </template>

      <template v-else-if="errorMessage">
        <h1>无法打开订阅</h1>
        <p class="result-desc">{{ errorMessage }}</p>
        <div class="result-actions">
          <RouterLink to="/" class="btn primary">返回岗位列表</RouterLink>
        </div>
      </template>

      <template v-else-if="unsubscribed">
        <h1>已取消订阅</h1>
        <p class="result-desc">这个邮箱不会再收到岗位汇总邮件。</p>
        <div class="result-actions">
          <RouterLink to="/" class="btn primary">返回岗位列表</RouterLink>
        </div>
      </template>

      <template v-else-if="subscription">
        <h1>管理订阅</h1>
        <p class="result-desc">
          {{ subscription.email }} · 每天 {{ SEND_TIME_TEXT }} 发送
        </p>

        <div class="manage-form">
          <div class="field">
            <span class="field-label">关注类型</span>
            <el-checkbox-group v-model="form.jobTypes" class="type-checks">
              <el-checkbox value="INTERN">实习</el-checkbox>
              <el-checkbox value="CAMPUS">校招</el-checkbox>
            </el-checkbox-group>
          </div>

          <div class="field">
            <span class="field-label">城市（可选）</span>
            <el-select
              v-model="form.cities"
              multiple
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              placeholder="不限城市"
            >
              <el-option v-for="city in CITY_OPTIONS" :key="city" :label="city" :value="city" />
            </el-select>
          </div>

          <div class="field">
            <span class="field-label">方向（可选）</span>
            <el-select
              v-model="form.tags"
              multiple
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              placeholder="不限方向"
            >
              <el-option v-for="tag in TAG_OPTIONS" :key="tag.value" :label="tag.label" :value="tag.value" />
            </el-select>
          </div>
        </div>

        <p v-if="mode === 'demo'" class="demo-note">
          当前还未接入邮件服务，这里的修改只保存在当前浏览器中。
        </p>

        <div class="result-actions">
          <el-button type="primary" :loading="saving" @click="save">保存修改</el-button>
          <el-button type="danger" plain @click="cancel">取消订阅</el-button>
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

.manage-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label {
  color: var(--ink-2);
  font-size: 12px;
}

.type-checks {
  display: flex;
  gap: 16px;
}

.type-checks :deep(.el-checkbox) {
  margin-right: 0;
}

.manage-form :deep(.el-select) {
  width: 100%;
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

@media (max-width: 640px) {
  .result-page {
    margin-top: 20px;
  }

  .result-card {
    padding: 20px;
  }
}
</style>
