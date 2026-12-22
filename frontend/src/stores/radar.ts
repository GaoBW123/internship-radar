import { defineStore } from 'pinia'
import type { CompanyCode, CrawlRunLog, DeliveryRecord, RuleDraft, SubscriptionRule } from '../types'
import { mockCrawlRuns, mockDeliveries, mockRules, buildDemoCrawlRun } from '../mock/demo'
import { checkHealth, triggerAllCrawl, triggerCrawl } from '../api/radar'

interface RadarState {
  rules: SubscriptionRule[]
  deliveries: DeliveryRecord[]
  crawlRuns: CrawlRunLog[]
  backendOnline: boolean | null
  crawlLoading: Record<string, boolean>
}

function readStorage<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key)
    return raw ? (JSON.parse(raw) as T) : fallback
  } catch {
    return fallback
  }
}

function writeStorage(key: string, value: unknown) {
  try {
    window.localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // 浏览器禁用本地存储时忽略，不影响页面演示
  }
}

function nowLocalIso() {
  const date = new Date()
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(
    date.getMinutes(),
  )}:${pad(date.getSeconds())}`
}

function cloneDraft(draft: RuleDraft): RuleDraft {
  return {
    ...draft,
    companies: [...draft.companies],
    jobTypes: [...draft.jobTypes],
    cities: [...draft.cities],
    includeTags: [...draft.includeTags],
    excludeWords: [...draft.excludeWords],
  }
}

export const useRadarStore = defineStore('radar', {
  state: (): RadarState => ({
    rules: readStorage('radar.rules.v1', mockRules),
    deliveries: mockDeliveries.map((item) => ({ ...item, jobIds: [...item.jobIds] })),
    crawlRuns: readStorage('radar.crawlRuns.v1', mockCrawlRuns),
    backendOnline: null,
    crawlLoading: {},
  }),

  getters: {
    activeRuleCount: (state) => state.rules.filter((rule) => rule.enabled).length,
    totalDeliveryCount: (state) => state.deliveries.length,
    successfulDeliveryCount: (state) => state.deliveries.filter((item) => item.status === 'SUCCESS').length,
    pendingDeliveryCount: (state) =>
      state.deliveries.filter((item) => item.status === 'PENDING' || item.status === 'FAILED').length,
    deadDeliveryCount: (state) => state.deliveries.filter((item) => item.status === 'DEAD').length,
  },

  actions: {
    async checkBackend() {
      try {
        this.backendOnline = await checkHealth()
      } catch {
        this.backendOnline = false
      }
    },

    addCrawlRuns(runs: CrawlRunLog[]) {
      this.crawlRuns = [...runs, ...this.crawlRuns].slice(0, 80)
      writeStorage('radar.crawlRuns.v1', this.crawlRuns)
    },

    async triggerCrawl(companyCode: CompanyCode) {
      this.crawlLoading[companyCode] = true
      try {
        const run = await triggerCrawl(companyCode)
        this.backendOnline = true
        this.addCrawlRuns([run])
        return { runs: [run], demo: false }
      } catch {
        this.backendOnline = false
        const runs = [buildDemoCrawlRun(companyCode)]
        this.addCrawlRuns(runs)
        return { runs, demo: true }
      } finally {
        delete this.crawlLoading[companyCode]
      }
    },

    async triggerAllCrawl() {
      this.crawlLoading.ALL = true
      try {
        const runs = await triggerAllCrawl()
        this.backendOnline = true
        this.addCrawlRuns(runs)
        return { runs, demo: false }
      } catch {
        this.backendOnline = false
        const runs = [buildDemoCrawlRun('BAIDU'), buildDemoCrawlRun('NETEASE')]
        this.addCrawlRuns(runs)
        return { runs, demo: true }
      } finally {
        delete this.crawlLoading.ALL
      }
    },

    saveRule(draft: RuleDraft, id?: number) {
      const payload = cloneDraft(draft)
      const timestamp = nowLocalIso()
      if (id) {
        const index = this.rules.findIndex((rule) => rule.id === id)
        if (index >= 0) {
          this.rules[index] = {
            ...this.rules[index],
            ...payload,
            version: this.rules[index].version + 1,
            updatedAt: timestamp,
          }
        }
      } else {
        const nextId = Math.max(0, ...this.rules.map((rule) => rule.id)) + 1
        this.rules.unshift({
          ...payload,
          id: nextId,
          userId: 1,
          version: 1,
          createdAt: timestamp,
          updatedAt: timestamp,
        })
      }
      writeStorage('radar.rules.v1', this.rules)
    },

    deleteRule(id: number) {
      this.rules = this.rules.filter((rule) => rule.id !== id)
      writeStorage('radar.rules.v1', this.rules)
    },

    toggleRule(id: number, enabled: boolean) {
      const rule = this.rules.find((item) => item.id === id)
      if (!rule) return
      rule.enabled = enabled
      rule.updatedAt = nowLocalIso()
      writeStorage('radar.rules.v1', this.rules)
    },

    retryDelivery(id: number) {
      const delivery = this.deliveries.find((item) => item.id === id)
      if (!delivery || delivery.status === 'SUCCESS') return false
      delivery.status = 'SUCCESS'
      delivery.retryCount += 1
      delivery.errorMsg = ''
      delivery.sentAt = nowLocalIso()
      delivery.updatedAt = nowLocalIso()
      return true
    },
  },
})
