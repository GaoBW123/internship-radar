import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

const STORAGE_KEY = 'radar.admin.token'

export const useAdminStore = defineStore('admin', () => {
  const token = ref(readToken())
  const tokenDialogVisible = ref(false)
  const hasToken = computed(() => Boolean(token.value))

  function readToken() {
    try {
      const stored = window.localStorage.getItem(STORAGE_KEY)
      if (stored) return stored
    } catch {
      // 浏览器禁用 localStorage 时退回开发默认值 / 空令牌
    }
    // 仅本地开发方便调试；生产构建不会自动携带管理令牌
    return import.meta.env.DEV ? 'radar-dev-admin-token' : ''
  }

  function setToken(value: string) {
    const next = value.trim()
    token.value = next
    try {
      if (next) window.localStorage.setItem(STORAGE_KEY, next)
      else window.localStorage.removeItem(STORAGE_KEY)
    } catch {
      // 浏览器禁用 localStorage 时仅保存在当前页面内存
    }
  }

  function clearToken() {
    setToken('')
  }

  function openTokenDialog() {
    tokenDialogVisible.value = true
  }

  function closeTokenDialog() {
    tokenDialogVisible.value = false
  }

  return {
    token,
    hasToken,
    tokenDialogVisible,
    setToken,
    clearToken,
    openTokenDialog,
    closeTokenDialog,
  }
})
