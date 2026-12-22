import type { CompanyCode, CrawlStatus, DeliveryStatus, JobType, NotifyChannel } from '../types'

export const COMPANY_META: Record<CompanyCode, { label: string; short: string; color: string; soft: string }> = {
  BAIDU: { label: '百度', short: 'BD', color: '#2563eb', soft: '#eff6ff' },
  NETEASE: { label: '网易', short: 'NE', color: '#dc2626', soft: '#fef2f2' },
  ALIBABA: { label: '阿里', short: 'AL', color: '#ea580c', soft: '#fff7ed' },
  KUAISHOU: { label: '快手', short: 'KS', color: '#f97316', soft: '#fff7ed' },
  XIAOHONGSHU: { label: '小红书', short: 'XHS', color: '#e11d48', soft: '#fff1f2' },
  MEITUAN: { label: '美团', short: 'MT', color: '#ca8a04', soft: '#fefce8' },
  BILIBILI: { label: '哔哩哔哩', short: 'BL', color: '#0284c7', soft: '#f0f9ff' },
}

export const JOB_TYPE_META: Record<JobType, { label: string; color: string; soft: string }> = {
  INTERN: { label: '实习', color: '#0f766e', soft: '#f0fdfa' },
  CAMPUS: { label: '校招', color: '#4338ca', soft: '#eef2ff' },
}

export const CHANNEL_META: Record<NotifyChannel, { label: string; color: string; soft: string }> = {
  FEISHU: { label: '飞书', color: '#0891b2', soft: '#ecfeff' },
  EMAIL: { label: '邮件', color: '#4f46e5', soft: '#eef2ff' },
  WEBHOOK: { label: 'Webhook', color: '#b45309', soft: '#fffbeb' },
}

export const DELIVERY_STATUS_META: Record<
  DeliveryStatus,
  { label: string; type: 'success' | 'warning' | 'danger' | 'info' }
> = {
  SUCCESS: { label: '已送达', type: 'success' },
  PENDING: { label: '待发送', type: 'warning' },
  FAILED: { label: '失败待重试', type: 'danger' },
  DEAD: { label: '死信', type: 'info' },
}

export const CRAWL_STATUS_META: Record<
  CrawlStatus,
  { label: string; type: 'success' | 'warning' | 'danger' | 'info' }
> = {
  RUNNING: { label: '运行中', type: 'warning' },
  SUCCESS: { label: '成功', type: 'success' },
  PARTIAL_FAIL: { label: '部分失败', type: 'warning' },
  FAILED: { label: '失败', type: 'danger' },
}

export const TAG_LABEL: Record<string, string> = {
  java: 'Java',
  python: 'Python',
  go: 'Go',
  cpp: 'C++',
  agent: 'Agent',
  llm: 'LLM',
  backend: '后端',
  data: '数据',
  aiops: '运维',
  security: '安全',
}

export const TAG_OPTIONS = Object.entries(TAG_LABEL).map(([value, label]) => ({ value, label }))

export const CITY_OPTIONS = [
  '北京',
  '上海',
  '深圳',
  '杭州',
  '广州',
  '南京',
  '成都',
  '武汉',
  '西安',
  '苏州',
  '合肥',
  '香港',
]

export const EXCLUDE_OPTIONS = ['前端', '测试', '产品', '运营', '人力资源', '销售', '设计', '市场', '策划']

export const SEND_TIMES = ['09:00', '13:00', '18:00'] as const
export const SEND_TIME_TEXT = SEND_TIMES.join(' / ')

export function tagLabel(tag: string) {
  return TAG_LABEL[tag] ?? tag
}

export function companyLabel(code: string) {
  return COMPANY_META[code as CompanyCode]?.label ?? code
}

export function jobTypeLabel(type: string) {
  return JOB_TYPE_META[type as JobType]?.label ?? type
}

export function channelLabel(channel: string) {
  return CHANNEL_META[channel as NotifyChannel]?.label ?? channel
}
