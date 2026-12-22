import axios from 'axios'
import type { JobType } from '../types'

export interface SubscriptionPreferences {
  email: string
  jobTypes: JobType[]
  cities: string[]
  tags: string[]
}

export interface SubscriptionRecord extends SubscriptionPreferences {
  token?: string
  confirmed: boolean
  createdAt?: string
  updatedAt?: string
  unsubscribedAt?: string | null
  lastSentAt?: string | null
  sendCount?: number
}

export interface SubscriptionResult {
  mode: 'api' | 'demo'
  token?: string
  subscription?: SubscriptionRecord
}

const STORAGE_KEY = 'radar.demo.subscriptions.v1'
const api = axios.create({ baseURL: '/api', timeout: 8000 })

function nowLocalIso() {
  const date = new Date()
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(
    date.getMinutes(),
  )}:${pad(date.getSeconds())}`
}

function createToken() {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID().replace(/-/g, '')
  }
  return `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`
}

function readDemoSubscriptions(): SubscriptionRecord[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as SubscriptionRecord[]) : []
  } catch {
    return []
  }
}

function writeDemoSubscriptions(list: SubscriptionRecord[]) {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(list))
  } catch {
    // 浏览器禁用本地存储时仍允许页面预览，只是不持久化
  }
}

/** 后端未启动或接口不可达时，自动回退到浏览器本地演示流程 */
function isUnavailable(error: unknown) {
  if (!axios.isAxiosError(error)) return false
  if (!error.response) return true
  return error.response.status === 404 || error.response.status === 405
}

function errorMessage(error: unknown, fallback: string) {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string } | undefined
    return data?.message || error.message || fallback
  }
  return error instanceof Error ? error.message : fallback
}

function payloadFrom(preferences: SubscriptionPreferences): SubscriptionPreferences {
  return {
    email: preferences.email.trim(),
    jobTypes: [...preferences.jobTypes],
    cities: [...preferences.cities],
    tags: [...preferences.tags],
  }
}

export async function requestSubscription(preferences: SubscriptionPreferences): Promise<SubscriptionResult> {
  const payload = payloadFrom(preferences)
  try {
    const { data } = await api.post('/subscriptions', payload)
    return { mode: 'api', token: data?.token }
  } catch (error) {
    if (!isUnavailable(error)) throw new Error(errorMessage(error, '提交失败，请稍后重试'))
    const list = readDemoSubscriptions()
    const timestamp = nowLocalIso()
    const existing = list.find((item) => item.email === payload.email && !item.unsubscribedAt)
    if (existing) {
      Object.assign(existing, payload, {
        token: createToken(),
        confirmed: false,
        unsubscribedAt: null,
        updatedAt: timestamp,
      })
      writeDemoSubscriptions(list)
      return { mode: 'demo', token: existing.token }
    }
    const record: SubscriptionRecord = {
      ...payload,
      token: createToken(),
      confirmed: false,
      createdAt: timestamp,
      updatedAt: timestamp,
      unsubscribedAt: null,
    }
    list.push(record)
    writeDemoSubscriptions(list)
    return { mode: 'demo', token: record.token }
  }
}

export async function confirmSubscription(token: string): Promise<SubscriptionResult> {
  try {
    const { data } = await api.get('/subscriptions/confirm', { params: { token } })
    return { mode: 'api', subscription: data as SubscriptionRecord }
  } catch (error) {
    if (!isUnavailable(error)) throw new Error(errorMessage(error, '确认失败，请稍后重试'))
    const list = readDemoSubscriptions()
    const record = list.find((item) => item.token === token)
    if (!record) throw new Error('确认链接无效或已失效')
    record.confirmed = true
    record.unsubscribedAt = null
    record.updatedAt = nowLocalIso()
    writeDemoSubscriptions(list)
    return { mode: 'demo', subscription: record }
  }
}

export async function getSubscription(token: string): Promise<SubscriptionResult> {
  try {
    const { data } = await api.get('/subscriptions/manage', { params: { token } })
    return { mode: 'api', subscription: data as SubscriptionRecord }
  } catch (error) {
    if (!isUnavailable(error)) throw new Error(errorMessage(error, '读取订阅信息失败'))
    const record = readDemoSubscriptions().find((item) => item.token === token)
    if (!record) throw new Error('订阅链接无效或已失效')
    return { mode: 'demo', subscription: record }
  }
}

export async function updateSubscription(
  token: string,
  preferences: SubscriptionPreferences,
): Promise<SubscriptionResult> {
  const payload = payloadFrom(preferences)
  try {
    const { data } = await api.put('/subscriptions/manage', payload, { params: { token } })
    return { mode: 'api', subscription: data as SubscriptionRecord }
  } catch (error) {
    if (!isUnavailable(error)) throw new Error(errorMessage(error, '保存订阅设置失败'))
    const list = readDemoSubscriptions()
    const record = list.find((item) => item.token === token)
    if (!record) throw new Error('订阅链接无效或已失效')
    Object.assign(record, payload, { updatedAt: nowLocalIso() })
    writeDemoSubscriptions(list)
    return { mode: 'demo', subscription: record }
  }
}

export async function cancelSubscription(token: string): Promise<{ mode: 'api' | 'demo' }> {
  try {
    await api.delete('/subscriptions/manage', { params: { token } })
    return { mode: 'api' }
  } catch (error) {
    if (!isUnavailable(error)) throw new Error(errorMessage(error, '取消订阅失败'))
    const list = readDemoSubscriptions()
    const record = list.find((item) => item.token === token)
    if (!record) throw new Error('订阅链接无效或已失效')
    record.unsubscribedAt = nowLocalIso()
    record.updatedAt = nowLocalIso()
    writeDemoSubscriptions(list)
    return { mode: 'demo' }
  }
}

export function listDemoSubscriptions(): SubscriptionRecord[] {
  return readDemoSubscriptions()
}
