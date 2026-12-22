import axios from 'axios'
import type { CompanyCode, CrawlRunLog, CrawlSourceStatus, JobPage, JobQueryParams } from '../types'

const http = axios.create({
  baseURL: '/api',
  timeout: 20_000,
})

const rootHttp = axios.create({ timeout: 5_000 })

export async function fetchJobs(params: JobQueryParams): Promise<JobPage> {
  const query: Record<string, string | number> = {}
  if (params.companyCode) query.companyCode = params.companyCode
  if (params.jobType) query.jobType = params.jobType
  if (params.city) query.city = params.city
  if (params.keyword) query.keyword = params.keyword
  if (params.status) query.status = params.status
  if (params.cursor !== undefined && params.cursor !== null) query.cursor = params.cursor
  if (params.size) query.size = params.size

  const { data } = await http.get<JobPage>('/jobs', { params: query })
  return data
}

export async function triggerCrawl(companyCode: CompanyCode): Promise<CrawlRunLog> {
  const { data } = await http.post<CrawlRunLog>(`/crawl/${companyCode}`, null, {
    timeout: 180_000,
  })
  return data
}

export async function triggerAllCrawl(): Promise<CrawlRunLog[]> {
  const { data } = await http.post<CrawlRunLog[]>('/crawl/all', null, {
    timeout: 240_000,
  })
  return data
}

export async function fetchCrawlSources(): Promise<CrawlSourceStatus[]> {
  const { data } = await http.get<CrawlSourceStatus[]>('/crawl/sources')
  return data
}

export async function checkHealth(): Promise<boolean> {
  const { data } = await rootHttp.get<{ status?: string }>('/actuator/health')
  return data?.status === 'UP'
}
