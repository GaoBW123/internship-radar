<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { fetchJobs } from '../api/radar'
import { fetchHotJobs } from '../api/hot'
import {
  CITY_OPTIONS,
  COMPANY_META,
  SEND_TIME_TEXT,
  TAG_OPTIONS,
  companyLabel,
  jobTypeLabel,
  tagLabel,
} from '../constants'
import { mockJobs } from '../mock/demo'
import { requestSubscription } from '../services/subscription'
import type { JobPosting, JobQueryParams, JobType } from '../types'
import { formatDateTime } from '../utils/format'

const PAGE_SIZE = 10

const filters = reactive({
  keyword: '',
  companyCode: '',
  jobType: '',
  city: '',
})

const items = ref<JobPosting[]>([])
const hotJobs = ref<JobPosting[]>([])
const loading = ref(false)
const usingDemo = ref(false)
const pageIndex = ref(1)
const currentCursor = ref<string | null>(null)
const nextCursor = ref<string | null>(null)
const cursorStack = ref<Array<string | null>>([])
const hasMore = ref(false)
const detailVisible = ref(false)
const selectedJob = ref<JobPosting | null>(null)

const subscribeForm = reactive({
  email: '',
  jobTypes: ['INTERN', 'CAMPUS'] as JobType[],
  cities: [] as string[],
  tags: [] as string[],
})
const submitting = ref(false)
const submitError = ref('')
const submitted = ref(false)
const submitMode = ref<'api' | 'demo' | null>(null)
const demoToken = ref('')
const submittedEmail = ref('')

function filterMockJobs() {
  const keyword = filters.keyword.trim().toLowerCase()
  return [...mockJobs]
    .filter((job) => {
      if (job.status !== 'ONLINE') return false
      if (filters.companyCode && job.companyCode !== filters.companyCode) return false
      if (filters.jobType && job.jobType !== filters.jobType) return false
      if (filters.city && !job.cities.includes(filters.city)) return false
      if (keyword) {
        const corpus = [job.title, job.department, job.category, ...job.techTags].join(' ').toLowerCase()
        if (!corpus.includes(keyword)) return false
      }
      return true
    })
    .sort((a, b) => {
      const aTime = (a.publishTime ?? a.firstSeenAt).replace('T', ' ')
      const bTime = (b.publishTime ?? b.firstSeenAt).replace('T', ' ')
      return bTime.localeCompare(aTime) || b.id - a.id
    })
}

function loadDemoPage() {
  usingDemo.value = true
  const filtered = filterMockJobs()
  const start = (pageIndex.value - 1) * PAGE_SIZE
  items.value = filtered.slice(start, start + PAGE_SIZE)
  hasMore.value = start + PAGE_SIZE < filtered.length
  nextCursor.value = null
}

async function loadCurrent() {
  loading.value = true
  try {
    const params: JobQueryParams = {
      ...filters,
      status: 'ONLINE',
      cursor: currentCursor.value,
      size: PAGE_SIZE,
    }
    const page = await fetchJobs(params)
    items.value = page.items
    nextCursor.value = page.nextCursor
    hasMore.value = page.hasMore
    usingDemo.value = false
  } catch {
    loadDemoPage()
  } finally {
    loading.value = false
  }
}

async function loadHotJobs() {
  try {
    const page = await fetchHotJobs(6)
    hotJobs.value = page.items
  } catch {
    hotJobs.value = []
  }
}

async function search() {
  pageIndex.value = 1
  currentCursor.value = null
  cursorStack.value = []
  await loadCurrent()
}

function resetFilters() {
  filters.keyword = ''
  filters.companyCode = ''
  filters.jobType = ''
  filters.city = ''
  search()
}

async function goNext() {
  if (!hasMore.value || loading.value) return
  if (usingDemo.value) {
    pageIndex.value += 1
    const filtered = filterMockJobs()
    const start = (pageIndex.value - 1) * PAGE_SIZE
    items.value = filtered.slice(start, start + PAGE_SIZE)
    hasMore.value = start + PAGE_SIZE < filtered.length
    return
  }
  if (nextCursor.value === null) return
  cursorStack.value.push(currentCursor.value)
  currentCursor.value = nextCursor.value
  pageIndex.value += 1
  await loadCurrent()
}

async function goPrev() {
  if (pageIndex.value <= 1 || loading.value) return
  if (usingDemo.value) {
    pageIndex.value -= 1
    loadDemoPage()
    return
  }
  currentCursor.value = cursorStack.value.pop() ?? null
  pageIndex.value -= 1
  await loadCurrent()
}

function openJob(job: JobPosting) {
  selectedJob.value = job
  detailVisible.value = true
}

function openApply(job: JobPosting) {
  window.open(job.applyUrl, '_blank', 'noopener,noreferrer')
}

function jobTimeText(job: JobPosting) {
  if (!job.publishTime) return `发现 ${formatDateTime(job.firstSeenAt)}`
  const formatted = formatDateTime(job.publishTime)
  if (formatted === '—') return `发现 ${formatDateTime(job.firstSeenAt)}`
  const text = formatted.endsWith(' 00:00') ? formatted.slice(0, -6) : formatted
  const source = job.companyCode === 'NETEASE' ? '官网更新' : '官网发布'
  return `${source} ${text}`
}

async function submitSubscription() {
  submitError.value = ''
  const email = subscribeForm.email.trim()
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    submitError.value = '请输入正确的邮箱地址'
    return
  }
  if (!subscribeForm.jobTypes.length) {
    submitError.value = '至少选择一种岗位类型'
    return
  }
  submitting.value = true
  try {
    const result = await requestSubscription({
      email,
      jobTypes: [...subscribeForm.jobTypes],
      cities: [...subscribeForm.cities],
      tags: [...subscribeForm.tags],
    })
    submitMode.value = result.mode
    demoToken.value = result.token ?? ''
    submittedEmail.value = email
    submitted.value = true
  } catch (error) {
    submitError.value = error instanceof Error ? error.message : '提交失败，请稍后再试'
  } finally {
    submitting.value = false
  }
}

function restartSubscription() {
  submitted.value = false
  submitMode.value = null
  demoToken.value = ''
  submittedEmail.value = ''
  submitError.value = ''
}

onMounted(() => {
  search()
  loadHotJobs()
})
</script>

<template>
  <div class="home-page">
    <section class="home-intro">
      <h1>校招与实习岗位</h1>
      <p>聚合多家互联网公司官网技术类校招与实习岗位。每天 {{ SEND_TIME_TEXT }} 汇总发送到邮箱，不用注册账号。</p>
    </section>

    <div class="home-layout">
      <section class="jobs-panel">
        <div class="panel-head">
          <h2>在招岗位</h2>
          <span class="panel-note">{{ usingDemo ? '演示数据' : '官网实时数据' }} · 按官网时间倒序</span>
        </div>

        <div v-if="hotJobs.length" class="hot-board">
          <div class="hot-board-head">
            <span class="hot-board-title">热门开招</span>
            <span class="hot-board-note">最近放出的岗位</span>
          </div>
          <div class="hot-list">
            <button
              v-for="job in hotJobs"
              :key="`hot-${job.id}`"
              type="button"
              class="hot-chip"
              @click="openJob(job)"
            >
              <span class="hot-company">{{ companyLabel(job.companyCode) }}</span>
              <span class="hot-title">{{ job.title }}</span>
            </button>
          </div>
        </div>

        <div class="job-filters">
          <el-input
            v-model="filters.keyword"
            class="keyword-input"
            clearable
            placeholder="搜索岗位或技术方向"
            @keyup.enter="search"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
          <el-select v-model="filters.companyCode" class="filter-select" clearable placeholder="全部公司" @change="search">
            <el-option
              v-for="(meta, code) in COMPANY_META"
              :key="code"
              :label="meta.label"
              :value="code"
            />
          </el-select>
          <el-select v-model="filters.jobType" class="filter-select" clearable placeholder="全部类型" @change="search">
            <el-option label="实习" value="INTERN" />
            <el-option label="校招" value="CAMPUS" />
          </el-select>
          <el-select v-model="filters.city" class="filter-select" clearable filterable placeholder="全部城市" @change="search">
            <el-option v-for="city in CITY_OPTIONS" :key="city" :label="city" :value="city" />
          </el-select>
          <el-button type="primary" @click="search">筛选</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>

        <div v-if="usingDemo" class="demo-notice">
          后端未连接，当前展示演示岗位；启动后端后刷新即可查看真实数据。
        </div>

        <div v-loading="loading" class="job-list">
          <article v-for="job in items" :key="job.id" class="job-row">
            <div class="job-main">
              <button type="button" class="job-title" @click="openJob(job)">{{ job.title }}</button>
              <div class="job-meta">
                <span>{{ companyLabel(job.companyCode) }}</span>
                <span>·</span>
                <span>{{ jobTypeLabel(job.jobType) }}</span>
                <span>·</span>
                <span>{{ job.cityDisplay || '城市未知' }}</span>
                <span v-if="job.category">· {{ job.category }}</span>
              </div>
              <div v-if="job.techTags.length" class="job-tags">
                <span v-for="tag in job.techTags.slice(0, 5)" :key="tag" class="job-tag">{{ tagLabel(tag) }}</span>
                <span v-if="job.techTags.length > 5" class="job-tag">+{{ job.techTags.length - 5 }}</span>
              </div>
            </div>
            <div class="job-side">
              <span class="job-date">{{ jobTimeText(job) }}</span>
              <a class="job-link" :href="job.applyUrl" target="_blank" rel="noopener">官网查看</a>
            </div>
          </article>
          <div v-if="!items.length && !loading" class="empty-state">暂无符合条件的岗位</div>
        </div>

        <div class="jobs-footer">
          <span>第 {{ pageIndex }} 页</span>
          <div class="pager-buttons">
            <el-button size="small" :disabled="pageIndex <= 1 || loading" @click="goPrev">上一页</el-button>
            <el-button size="small" :disabled="!hasMore || loading" @click="goNext">下一页</el-button>
          </div>
        </div>
      </section>

      <aside id="subscribe" class="subscribe-card">
        <h2>订阅岗位提醒</h2>
        <p>填写邮箱，确认后每天 {{ SEND_TIME_TEXT }} 收到新岗位汇总。邮件底部可以随时退订。</p>

        <div v-if="!submitted" class="subscribe-form">
          <div class="field">
            <label class="field-label" for="subscribe-email">邮箱</label>
            <el-input id="subscribe-email" v-model="subscribeForm.email" placeholder="name@example.com" clearable />
          </div>

          <div class="field">
            <span class="field-label">关注类型</span>
            <el-checkbox-group v-model="subscribeForm.jobTypes" class="type-checks">
              <el-checkbox value="INTERN">实习</el-checkbox>
              <el-checkbox value="CAMPUS">校招</el-checkbox>
            </el-checkbox-group>
          </div>

          <div class="field">
            <span class="field-label">城市（可选）</span>
            <el-select
              v-model="subscribeForm.cities"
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
              v-model="subscribeForm.tags"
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

          <p v-if="submitError" class="form-error">{{ submitError }}</p>
          <el-button type="primary" class="submit-btn" :loading="submitting" @click="submitSubscription">
            发送确认邮件
          </el-button>

          <p class="schedule-note">
            固定发送时间：{{ SEND_TIME_TEXT }}。<br />
            提交后请到邮箱点击确认链接，确认后才会开始发送。
          </p>
        </div>

        <div v-else class="submit-result" :class="{ demo: submitMode === 'demo' }">
          <template v-if="submitMode === 'api'">
            已向 {{ submittedEmail }} 发送确认邮件，请打开邮件并点击确认链接完成订阅。
          </template>
          <template v-else>
            当前未接入邮件服务，订阅信息已保存在本地用于演示。可以打开确认页面继续预览：
            <div class="result-actions">
              <RouterLink
                class="result-link"
                :to="{ name: 'subscribe-confirm', query: { token: demoToken } }"
              >
                打开确认页面
              </RouterLink>
            </div>
          </template>
          <div class="result-actions">
            <button type="button" class="result-link" @click="restartSubscription">使用其他邮箱</button>
          </div>
        </div>
      </aside>
    </div>

    <el-dialog v-model="detailVisible" title="岗位详情" width="640px">
      <div v-if="selectedJob" class="job-detail">
        <h3>{{ selectedJob.title }}</h3>
        <div class="detail-meta">
          <span>{{ companyLabel(selectedJob.companyCode) }}</span>
          <span>·</span>
          <span>{{ jobTypeLabel(selectedJob.jobType) }}</span>
          <span>·</span>
          <span>{{ selectedJob.cityDisplay || '城市未知' }}</span>
          <span v-if="selectedJob.category">· {{ selectedJob.category }}</span>
          <span v-if="selectedJob.department">· {{ selectedJob.department }}</span>
          <span>· {{ jobTimeText(selectedJob) }}</span>
        </div>
        <div v-if="selectedJob.techTags.length" class="detail-tags">
          <span v-for="tag in selectedJob.techTags" :key="tag" class="job-tag">{{ tagLabel(tag) }}</span>
        </div>
        <div class="detail-section">
          <h4>岗位职责</h4>
          <p>{{ selectedJob.description || '暂无描述' }}</p>
        </div>
        <div class="detail-section">
          <h4>任职要求</h4>
          <p>{{ selectedJob.requirement || '暂无要求' }}</p>
        </div>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button v-if="selectedJob" type="primary" @click="openApply(selectedJob)">查看官网</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.home-page {
  padding-bottom: 24px;
}

.home-intro {
  padding: 28px 0 20px;
  border-bottom: 1px solid var(--line);
}

.home-intro h1 {
  color: var(--ink);
  font-size: 24px;
  font-weight: 600;
}

.home-intro p {
  max-width: 680px;
  margin-top: 8px;
  color: var(--muted);
  font-size: 14px;
  line-height: 1.8;
}

.home-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  align-items: start;
  gap: 24px;
  margin-top: 22px;
}

.jobs-panel,
.subscribe-card {
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

.jobs-panel {
  min-width: 0;
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 18px 20px 0;
}

.panel-head h2 {
  font-size: 17px;
  font-weight: 600;
}

.panel-note {
  color: var(--muted-2);
  font-size: 12px;
}

.hot-board {
  margin: 12px 20px 0;
  padding: 11px 13px 12px;
  border: 1px solid #dbeafe;
  border-radius: 10px;
  background: linear-gradient(135deg, #eff6ff, #f8fafc);
}

.hot-board-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.hot-board-title {
  color: #1e3a8a;
  font-size: 12px;
  font-weight: 700;
}

.hot-board-note {
  color: #94a3b8;
  font-size: 11px;
}

.hot-list {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.hot-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 5px 9px;
  border: 1px solid #dbeafe;
  border-radius: 999px;
  color: #334155;
  background: #fff;
  cursor: pointer;
  font: inherit;
  font-size: 11px;
}

.hot-chip:hover {
  border-color: #60a5fa;
  color: #1d4ed8;
}

.hot-company {
  color: #2563eb;
  font-weight: 700;
  white-space: nowrap;
}

.hot-title {
  overflow: hidden;
  max-width: 210px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.job-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 14px 20px;
  border-bottom: 1px solid var(--line);
}

.keyword-input {
  flex: 1 1 170px;
  min-width: 150px;
}

.filter-select {
  width: 104px;
}

.demo-notice {
  margin: 12px 20px 0;
  padding: 8px 10px;
  border: 1px solid #fde68a;
  border-radius: 6px;
  color: #92400e;
  background: #fffbeb;
  font-size: 12px;
}

.job-list {
  min-height: 180px;
}

.job-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 16px 20px;
  border-bottom: 1px solid #f0f1f3;
}

.job-row:last-child {
  border-bottom: 0;
}

.job-main {
  min-width: 0;
}

.job-title {
  display: block;
  padding: 0;
  border: 0;
  color: var(--ink);
  background: transparent;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.5;
  text-align: left;
  cursor: pointer;
}

.job-title:hover {
  color: var(--teal);
}

.job-meta,
.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 6px;
  margin-top: 5px;
  color: var(--muted);
  font-size: 12px;
}

.job-tags,
.detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.job-tag {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 7px;
  border-radius: 4px;
  color: #4b5563;
  background: #f3f4f6;
  font-size: 11px;
}

.job-side {
  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.job-date {
  color: var(--muted-2);
  font-size: 12px;
  white-space: nowrap;
}

.job-link {
  color: var(--teal);
  font-size: 12px;
  white-space: nowrap;
}

.job-link:hover {
  text-decoration: underline;
}

.empty-state {
  padding: 48px 20px;
  color: var(--muted-2);
  font-size: 13px;
  text-align: center;
}

.jobs-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 20px;
  border-top: 1px solid var(--line);
  color: var(--muted);
  font-size: 12px;
}

.pager-buttons {
  display: flex;
  gap: 6px;
}

.subscribe-card {
  position: sticky;
  top: 72px;
  padding: 20px;
}

.subscribe-card h2 {
  font-size: 17px;
  font-weight: 600;
}

.subscribe-card > p {
  margin-top: 6px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.7;
}

.subscribe-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 16px;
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

.subscribe-card :deep(.el-select) {
  width: 100%;
}

.submit-btn {
  width: 100%;
}

.form-error {
  color: #b91c1c;
  font-size: 12px;
}

.schedule-note {
  margin: 0;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  color: var(--muted);
  font-size: 11px;
  line-height: 1.7;
}

.submit-result {
  margin-top: 16px;
  padding: 12px;
  border: 1px solid #d1fae5;
  border-radius: 6px;
  color: #065f46;
  background: #f0fdfa;
  font-size: 12px;
  line-height: 1.7;
}

.submit-result.demo {
  border-color: #fde68a;
  color: #92400e;
  background: #fffbeb;
}

.result-actions {
  display: flex;
  gap: 10px;
  margin-top: 8px;
}

.result-link {
  padding: 0;
  border: 0;
  color: var(--teal);
  background: transparent;
  font-size: 12px;
  text-decoration: underline;
  cursor: pointer;
}

.job-detail h3 {
  color: var(--ink);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.5;
}

.detail-section {
  margin-top: 18px;
}

.detail-section h4 {
  margin-bottom: 6px;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
}

.detail-section p {
  color: var(--muted);
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}

@media (max-width: 960px) {
  .home-layout {
    grid-template-columns: 1fr;
  }

  .subscribe-card {
    position: static;
    order: -1;
  }
}

@media (max-width: 640px) {
  .home-intro {
    padding-top: 20px;
  }

  .home-intro h1 {
    font-size: 21px;
  }

  .job-filters {
    padding: 12px 14px;
  }

  .keyword-input,
  .filter-select {
    flex: 1 1 100%;
    width: 100%;
  }

  .job-row {
    padding: 14px;
  }

  .job-side {
    align-items: flex-start;
    flex-direction: row;
    flex-wrap: wrap;
  }

  .job-row {
    flex-direction: column;
    gap: 8px;
  }

  .panel-head,
  .jobs-footer {
    padding-right: 14px;
    padding-left: 14px;
  }
}
</style>
