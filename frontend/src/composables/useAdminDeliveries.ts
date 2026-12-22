import { ref, watch } from 'vue'
import { AdminAuthError, fetchAdminDeliveries } from '../services/admin'
import { useAdminStore } from '../stores/admin'
import type { AdminDelivery } from '../types'

export function useAdminDeliveries() {
  const adminStore = useAdminStore()
  const deliveries = ref<AdminDelivery[]>([])
  const loading = ref(false)
  const error = ref('')
  const needsToken = ref(false)
  let requestSequence = 0

  async function reload() {
    const sequence = ++requestSequence
    error.value = ''
    needsToken.value = false
    if (!adminStore.token) {
      deliveries.value = []
      needsToken.value = true
      loading.value = false
      return
    }
    loading.value = true
    try {
      const rows = await fetchAdminDeliveries(adminStore.token)
      if (sequence !== requestSequence) return
      deliveries.value = rows
    } catch (caught) {
      if (sequence !== requestSequence) return
      deliveries.value = []
      if (caught instanceof AdminAuthError) {
        needsToken.value = true
      } else {
        error.value = caught instanceof Error ? caught.message : '加载发送记录失败'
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

  return { deliveries, loading, error, needsToken, reload }
}
