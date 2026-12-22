<script setup lang="ts">
import { computed } from 'vue'
import { COMPANY_META } from '../constants'
import type { CompanyCode } from '../types'

const props = defineProps<{ code: CompanyCode; compact?: boolean }>()

const meta = computed(() => COMPANY_META[props.code] ?? COMPANY_META.BAIDU)
</script>

<template>
  <span
    class="company-badge"
    :class="{ compact }"
    :style="{ color: meta.color, backgroundColor: meta.soft }"
  >
    <span class="company-mark" :style="{ backgroundColor: meta.color }">{{ meta.short }}</span>
    <span v-if="!compact">{{ meta.label }}</span>
  </span>
</template>

<style scoped>
.company-badge {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 26px;
  padding: 0 9px 0 5px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.company-badge.compact {
  padding-right: 5px;
}

.company-mark {
  display: inline-grid;
  width: 18px;
  height: 18px;
  place-items: center;
  border-radius: 50%;
  color: #ffffff;
  font-size: 8px;
  font-weight: 800;
  letter-spacing: -0.03em;
}
</style>
