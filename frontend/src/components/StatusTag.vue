<template>
  <span class="tag" :class="`tag--${size}`">
    <i class="dot" :style="{ background: color }" aria-hidden="true" />
    <span>{{ meta.label }}</span>
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { statusMeta, toneColor, PROJECT_STATUS, DONATION_STATUS, EXPENSE_STATUS, CHAIN_TASK_STATUS, CHAIN_RESULT } from '@/utils/constants'

/**
 * 状态标签 —— 规范 §5.5「固定三件套」
 *
 * 底 + 字 + 前置圆点，且：
 * - 底色**统一** --slate-100，不按状态换色（否则一屏 6-8 种色块）
 * - 只有 6px 圆点携带语义色
 * - 文字必须写明状态，不能只靠颜色（§7.5 双通道）
 */
const props = defineProps({
  code: { type: String, default: '' },
  dict: { type: Object, default: null },
  label: { type: String, default: '' },
  tone: { type: String, default: 'gray' },
  size: { type: String, default: 'default' }
})

const ALL = { ...PROJECT_STATUS, ...DONATION_STATUS, ...EXPENSE_STATUS, ...CHAIN_TASK_STATUS, ...CHAIN_RESULT }

const meta = computed(() => {
  if (props.label) return { label: props.label, tone: props.tone }
  const dict = props.dict || ALL
  return statusMeta(dict, props.code)
})

const color = computed(() => toneColor(meta.value.tone))
</script>

<style scoped>
.tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 24px;
  padding: 0 10px;
  background: var(--slate-100);
  color: var(--slate-700);
  border-radius: var(--r-pill);
  font-size: var(--fs-xs);
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
}

.tag--small {
  height: 20px;
  padding: 0 8px;
  gap: 5px;
  font-size: 11px;
}

.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}
</style>
