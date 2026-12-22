<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { useAdminStore } from '../stores/admin'

const route = useRoute()
const adminStore = useAdminStore()
const tokenDraft = ref('')

const pageTitle = computed(() => (route.meta.title as string) || '管理')
const pageSubtitle = computed(() => (route.meta.subtitle as string) || '')

const navItems = [
  { path: '/admin', label: '概览' },
  { path: '/admin/crawl', label: '采集任务' },
  { path: '/admin/deliveries', label: '发送记录' },
  { path: '/admin/subscribers', label: '订阅者' },
  { path: '/admin/monitor', label: '运行监控' },
]

function isActive(path: string) {
  if (path === '/admin') return route.path === '/admin'
  return route.path === path || route.path.startsWith(`${path}/`)
}

function openTokenDialog() {
  tokenDraft.value = adminStore.token
  adminStore.openTokenDialog()
}

function saveToken() {
  if (!tokenDraft.value.trim()) {
    ElMessage.warning('请输入管理员令牌')
    return
  }
  adminStore.setToken(tokenDraft.value)
  adminStore.closeTokenDialog()
  ElMessage.success('管理员令牌已保存')
}

function clearToken() {
  adminStore.clearToken()
  tokenDraft.value = ''
  adminStore.closeTokenDialog()
  ElMessage.success('管理员令牌已清除')
}
</script>

<template>
  <div class="admin-shell">
    <header class="admin-header">
      <div class="admin-inner">
        <div class="admin-brand">
          <RouterLink to="/admin">实习雷达</RouterLink>
          <span>管理</span>
        </div>
        <nav class="admin-nav" aria-label="管理导航">
          <RouterLink
            v-for="item in navItems"
            :key="item.path"
            :to="item.path"
            class="admin-nav-item"
            :class="{ active: isActive(item.path) }"
          >
            {{ item.label }}
          </RouterLink>
        </nav>
        <button
          type="button"
          class="token-button"
          :class="{ set: adminStore.hasToken }"
          @click="openTokenDialog"
        >
          {{ adminStore.hasToken ? '管理员令牌：已设置' : '设置管理员令牌' }}
        </button>
        <RouterLink to="/" class="back-link">返回前台</RouterLink>
      </div>
    </header>

    <el-dialog v-model="adminStore.tokenDialogVisible" title="管理员令牌" width="440px">
      <p class="token-tip">
        管理员令牌只用于访问管理接口，不是用户账号登录。令牌会保存在当前浏览器中。
      </p>
      <el-input
        v-model="tokenDraft"
        type="password"
        show-password
        placeholder="请输入 X-Admin-Token"
        @keyup.enter="saveToken"
      />
      <template #footer>
        <el-button v-if="adminStore.hasToken" type="danger" plain @click="clearToken">清除</el-button>
        <el-button @click="adminStore.closeTokenDialog()">取消</el-button>
        <el-button type="primary" @click="saveToken">保存</el-button>
      </template>
    </el-dialog>

    <main class="admin-main">
      <div class="admin-page-head">
        <h1>{{ pageTitle }}</h1>
        <p v-if="pageSubtitle">{{ pageSubtitle }}</p>
      </div>
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.admin-shell {
  min-height: 100vh;
  background: var(--bg);
}

.admin-header {
  border-bottom: 1px solid var(--line);
  background: var(--surface);
}

.admin-inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px 24px;
  width: 100%;
  max-width: 1200px;
  min-height: 56px;
  margin: 0 auto;
  padding: 8px 20px;
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-right: 8px;
  color: var(--ink);
  font-size: 16px;
  font-weight: 600;
  white-space: nowrap;
}

.admin-brand span {
  padding-left: 8px;
  border-left: 1px solid var(--line);
  color: var(--muted);
  font-size: 12px;
  font-weight: 400;
}

.admin-nav {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
  flex: 1;
}

.admin-nav-item {
  padding: 6px 10px;
  border-radius: 6px;
  color: var(--ink-2);
  font-size: 13px;
  white-space: nowrap;
}

.admin-nav-item:hover {
  background: #f3f4f6;
}

.admin-nav-item.active {
  color: var(--teal);
  background: var(--teal-soft);
  font-weight: 500;
}

.back-link {
  color: var(--muted);
  font-size: 12px;
  white-space: nowrap;
}

.back-link:hover {
  color: var(--teal);
}

.token-button {
  padding: 6px 10px;
  border: 1px solid var(--line);
  border-radius: 6px;
  color: var(--muted);
  background: var(--surface);
  font-size: 12px;
  cursor: pointer;
  white-space: nowrap;
}

.token-button:hover {
  color: var(--teal);
  border-color: #99f6e4;
}

.token-button.set {
  color: var(--teal);
  border-color: #99f6e4;
  background: var(--teal-soft);
}

.token-tip {
  margin-bottom: 14px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.7;
}

.admin-main {
  width: 100%;
  max-width: 1200px;
  margin: 0 auto;
  padding: 22px 20px 48px;
}

.admin-page-head {
  margin-bottom: 18px;
}

.admin-page-head h1 {
  color: var(--ink);
  font-size: 20px;
  font-weight: 600;
}

.admin-page-head p {
  margin-top: 4px;
  color: var(--muted);
  font-size: 13px;
}

@media (max-width: 640px) {
  .admin-inner {
    padding: 8px 16px;
  }

  .admin-main {
    padding: 18px 16px 36px;
  }
}
</style>
