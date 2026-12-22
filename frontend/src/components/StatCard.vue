<script setup lang="ts">
import type { Component } from 'vue'

withDefaults(
  defineProps<{
    label: string
    value: string
    hint?: string
    trend?: string
    tone?: 'teal' | 'indigo' | 'amber' | 'rose' | 'slate'
    icon: Component
  }>(),
  { tone: 'teal', hint: '', trend: '' },
)
</script>

<template>
  <div class="stat-card" :class="`tone-${tone}`">
    <div class="stat-top">
      <span class="stat-label">{{ label }}</span>
      <span class="stat-icon">
        <component :is="icon" />
      </span>
    </div>
    <div class="stat-value num">{{ value }}</div>
    <div class="stat-foot">
      <span v-if="trend" class="stat-trend">{{ trend }}</span>
      <span v-if="hint" class="stat-hint">{{ hint }}</span>
    </div>
  </div>
</template>

<style scoped>
.stat-card {
  padding: 16px 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

.tone-teal {
  --tone: #0f766e;
}

.tone-indigo {
  --tone: #4b5563;
}

.tone-amber {
  --tone: #b45309;
}

.tone-rose {
  --tone: #b91c1c;
}

.tone-slate {
  --tone: #6b7280;
}

.stat-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.stat-label {
  color: var(--muted);
  font-size: 12px;
}

.stat-icon {
  display: grid;
  width: 28px;
  height: 28px;
  place-items: center;
  border-radius: 6px;
  color: var(--tone);
  background: #f3f4f6;
  font-size: 15px;
}

.stat-icon :deep(svg) {
  width: 15px;
  height: 15px;
}

.stat-value {
  margin-top: 6px;
  color: var(--ink);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.25;
}

.stat-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  margin-top: 8px;
  font-size: 11px;
}

.stat-trend {
  color: var(--tone);
  font-weight: 500;
}

.stat-hint {
  color: var(--muted-2);
}
</style>
