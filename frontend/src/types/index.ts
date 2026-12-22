export type CompanyCode = 'BAIDU' | 'NETEASE' | 'ALIBABA' | 'KUAISHOU' | 'XIAOHONGSHU' | 'MEITUAN' | 'BILIBILI'
export type JobType = 'INTERN' | 'CAMPUS'
export type JobStatus = 'ONLINE' | 'OFFLINE'
export type NotifyChannel = 'FEISHU' | 'EMAIL' | 'WEBHOOK'
export type DeliveryStatus = 'PENDING' | 'SUCCESS' | 'FAILED' | 'DEAD'
export type CrawlStatus = 'RUNNING' | 'SUCCESS' | 'PARTIAL_FAIL' | 'FAILED'

export interface JobPosting {
  id: number
  companyCode: CompanyCode
  externalJobId: string
  title: string
  department: string
  jobType: JobType
  category: string
  cityDisplay: string
  cities: string[]
  techTags: string[]
  description: string
  requirement: string
  applyUrl: string
  /** 官网发布 / 更新时间：百度取 publishDate，网易取 updateTime */
  publishTime: string | null
  contentHash: string
  status: JobStatus
  /** 首次采集发现时间，用于内部去重和采集排查 */
  firstSeenAt: string
  /** 最近一次采集确认在线的时间 */
  lastSeenAt: string
  missCount: number
}

export interface JobPage {
  items: JobPosting[]
  /** keyset 游标：上一页最后一条的 sort_time + id，前端只透传 */
  nextCursor: string | null
  hasMore: boolean
}

export interface JobQueryParams {
  companyCode?: string
  jobType?: string
  city?: string
  keyword?: string
  status?: string
  /** 透传上一页返回的 keyset nextCursor */
  cursor?: string | null
  size?: number
}

export interface HotJobPage {
  items: JobPosting[]
  generatedAt: string
}

export interface SubscriptionRule {
  id: number
  userId: number
  ruleName: string
  companies: CompanyCode[]
  jobTypes: JobType[]
  cities: string[]
  includeTags: string[]
  excludeWords: string[]
  notifyChannel: NotifyChannel
  notifyTarget: string
  aggWindowSec: number
  enabled: boolean
  version: number
  createdAt?: string
  updatedAt?: string
}

export interface RuleDraft {
  ruleName: string
  companies: CompanyCode[]
  jobTypes: JobType[]
  cities: string[]
  includeTags: string[]
  excludeWords: string[]
  notifyChannel: NotifyChannel
  notifyTarget: string
  aggWindowSec: number
  enabled: boolean
}

export interface DeliveryRecord {
  id: number
  idempotencyKey: string
  userId: number
  ruleId: number
  ruleName: string
  jobIds: number[]
  channel: NotifyChannel
  notifyTarget: string
  payloadSummary: string
  status: DeliveryStatus
  retryCount: number
  nextRetryAt?: string | null
  errorMsg?: string
  sentAt?: string | null
  createdAt: string
  updatedAt?: string
}

export interface CrawlRunLog {
  id: number
  companyCode: CompanyCode
  triggerType: string
  status: CrawlStatus
  fetchedCount: number
  insertedCount: number
  updatedCount: number
  offlinedCount: number
  durationMs: number
  errorCode?: string
  errorMsg?: string
  startedAt: string
  finishedAt?: string
}

export interface CrawlRunPage {
  items: CrawlRunLog[]
  total: number
}

export interface CrawlSourceStatus {
  companyCode: CompanyCode
  enabled: boolean
  disabledReason: string
}

export interface ServiceStatus {
  name: string
  description: string
  status: 'UP' | 'DEGRADED' | 'DOWN'
  latencyMs: number
}

export interface Subscriber {
  id: number
  email: string
  confirmed: boolean
  unsubscribed?: boolean
  jobTypes: JobType[]
  cities: string[]
  tags: string[]
  createdAt: string
  lastSentAt?: string | null
  sendCount: number
}

export type SubscriberStatus = 'PENDING' | 'ACTIVE' | 'UNSUBSCRIBED'

export interface AdminSubscriber {
  id: number
  email: string
  status: SubscriberStatus
  confirmed: boolean
  ruleId: number | null
  companies: string[]
  jobTypes: JobType[]
  cities: string[]
  tags: string[]
  excludeWords: string[]
  aggWindowSec: number
  ruleEnabled: boolean
  createdAt: string
  confirmedAt?: string | null
  unsubscribedAt?: string | null
  updatedAt?: string
}

export interface AdminDelivery {
  id: number
  idempotencyKey: string
  userId: number
  ruleId: number | null
  ruleName: string
  jobIds: number[]
  channel: NotifyChannel
  notifyTarget: string
  payloadSummary: string
  status: DeliveryStatus
  retryCount: number
  nextRetryAt?: string | null
  sentAt?: string | null
  errorMsg?: string
  createdAt: string
  updatedAt?: string
}
