import { ref, watch } from 'vue'
import { AdminAuthError, fetchAdminCrawlRuns } from '../services/admin'
import { useAdminStore } from '../stores/admin'
import type { CrawlRunLog } from '../types'

export function useAdminCrawlRuns(limit = 100) {
  const adminStore = useAdminStore()
  const runs = ref<CrawlRunLog[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref('')
  const needsToken = ref(false)
  let requestSequence = 0

  async function reload() {
    const sequence = ++requestSequence
    error.value = ''
    needsToken.value = false
    if (!adminStore.token) {
      runs.value = []
      total.value = 0
      needsToken.value = true
      loading.value = false
      return
    }
    loading.value = true
    try {
      const page = await fetchAdminCrawlRuns(adminStore.token, limit)
      if (sequence !== requestSequence) return
      runs.value = page.items
      total.value = page.total
    } catch (caught) {
      if (sequence !== requestSequence) return
      runs.value = []
      total.value = 0
      if (caught instanceof AdminAuthError) {
        needsToken.value = true
      } else {
        error.value = caught instanceof Error ? caught.message : '加载采集记录失败'
      }
    } finally {
      if (sequence === requestSequence) {
        loading.value = false
      }
    }
  }

  watch(
    () => adminStore.token,
    () => {
      void reload()
    },
    { immediate: true },
  )

  return { runs, total, loading, error, needsToken, reload }
}
