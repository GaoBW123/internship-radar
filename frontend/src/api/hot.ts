import axios from 'axios'
import type { HotJobPage } from '../types'

const http = axios.create({
  baseURL: '/api',
  timeout: 20_000,
})

export async function fetchHotJobs(limit = 6): Promise<HotJobPage> {
  const { data } = await http.get<HotJobPage>('/jobs/hot', { params: { limit } })
  return data
}
