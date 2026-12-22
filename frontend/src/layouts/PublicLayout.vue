<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { SEND_TIME_TEXT } from '../constants'

const route = useRoute()
const isHome = computed(() => route.path === '/')
</script>

<template>
  <div class="public-shell">
    <header class="public-header">
      <div class="public-inner header-inner">
        <RouterLink to="/" class="public-brand">实习雷达</RouterLink>
        <div class="public-head-right">
          <span v-if="isHome" class="header-note">每天 {{ SEND_TIME_TEXT }} 邮件汇总</span>
          <RouterLink v-else to="/" class="header-link">返回岗位列表</RouterLink>
        </div>
      </div>
    </header>

    <main class="public-main">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.public-shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  background: var(--bg);
}

.public-header {
  border-bottom: 1px solid var(--line);
  background: var(--surface);
}

.public-inner {
  width: 100%;
  max-width: 1120px;
  margin: 0 auto;
  padding: 0 20px;
}

.header-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 56px;
}

.public-brand {
  color: var(--ink);
  font-size: 18px;
  font-weight: 600;
}

.public-head-right {
  display: flex;
  align-items: center;
}

.header-note {
  color: var(--muted);
  font-size: 12px;
}

.header-link {
  color: var(--teal);
  font-size: 13px;
}

.header-link:hover {
  text-decoration: underline;
}

.public-main {
  flex: 1;
  width: 100%;
  max-width: 1120px;
  margin: 0 auto;
  padding: 0 20px 40px;
}

@media (max-width: 640px) {
  .public-inner {
    padding: 0 16px;
  }

  .header-note {
    display: none;
  }
}
</style>
