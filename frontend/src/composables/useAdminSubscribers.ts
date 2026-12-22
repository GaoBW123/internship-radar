import { ref, watch } from 'vue'
import { AdminAuthError, fetchAdminSubscribers } from '../services/admin'
import { useAdminStore } from '../stores/admin'
import type { AdminSubscriber } from '../types'

export function useAdminSubscribers() {
  const adminStore = useAdminStore()
  const subscribers = ref<AdminSubscriber[]>([])
  const loading = ref(false)
  const error = ref('')
  const needsToken = ref(false)
  let requestSequence = 0

  async function reload() {
    const sequence = ++requestSequence
    error.value = ''
    needsToken.value = false
    if (!adminStore.token) {
      subscribers.value = []
      needsToken.value = true
      loading.value = false
      return
    }
    loading.value = true
    try {
      const rows = await fetchAdminSubscribers(adminStore.token)
      if (sequence !== requestSequence) return
      subscribers.value = rows
    } catch (caught) {
      if (sequence !== requestSequence) return
      subscribers.value = []
      if (caught instanceof AdminAuthError) {
        needsToken.value = true
      } else {
        error.value = caught instanceof Error ? caught.message : '加载订阅者失败'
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

  return { subscribers, loading, error, needsToken, reload }
}
