import axios from 'axios'
import type { AdminDelivery, AdminSubscriber, CrawlRunPage } from '../types'

export class AdminAuthError extends Error {}

const adminApi = axios.create({ baseURL: '/api/admin', timeout: 10000 })

function errorMessage(error: unknown, fallback: string) {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string } | undefined
    return data?.message || error.message || fallback
  }
  return error instanceof Error ? error.message : fallback
}

export async function fetchAdminSubscribers(token: string): Promise<AdminSubscriber[]> {
  try {
    const { data } = await adminApi.get<AdminSubscriber[]>('/subscribers', {
      headers: token ? { 'X-Admin-Token': token } : undefined,
    })
    return data
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      throw new AdminAuthError('管理员令牌未设置或无效')
    }
    throw new Error(errorMessage(error, '加载订阅者失败'))
  }
}

export async function fetchAdminDeliveries(token: string): Promise<AdminDelivery[]> {
  try {
    const { data } = await adminApi.get<AdminDelivery[]>('/deliveries', {
      headers: token ? { 'X-Admin-Token': token } : undefined,
    })
    return data
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      throw new AdminAuthError('管理员令牌未设置或无效')
    }
    throw new Error(errorMessage(error, '加载发送记录失败'))
  }
}

export async function fetchAdminCrawlRuns(token: string, limit = 100): Promise<CrawlRunPage> {
  try {
    const { data } = await adminApi.get<CrawlRunPage>('/crawl-runs', {
      params: { limit },
      headers: token ? { 'X-Admin-Token': token } : undefined,
    })
    return data
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      throw new AdminAuthError('管理员令牌未设置或无效')
    }
    throw new Error(errorMessage(error, '加载采集记录失败'))
  }
}

export async function retryAdminDelivery(token: string, id: number): Promise<void> {
  try {
    await adminApi.post(`/deliveries/${id}/retry`, null, {
      headers: token ? { 'X-Admin-Token': token } : undefined,
    })
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      throw new AdminAuthError('管理员令牌未设置或无效')
    }
    throw new Error(errorMessage(error, '重试投递失败'))
  }
}
