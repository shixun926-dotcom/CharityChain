<template>
  <div class="empty">
    <svg class="art" viewBox="0 0 120 96" width="120" height="96" aria-hidden="true">
      <rect x="18" y="26" width="84" height="54" rx="8" fill="var(--slate-100)" />
      <rect x="18" y="26" width="84" height="54" rx="8" fill="none" stroke="var(--slate-200)" stroke-width="1" />
      <rect x="32" y="42" width="40" height="5" rx="2.5" fill="var(--slate-300)" />
      <rect x="32" y="54" width="56" height="5" rx="2.5" fill="var(--slate-200)" />
      <rect x="32" y="66" width="26" height="5" rx="2.5" fill="var(--slate-200)" />
      <circle cx="92" cy="24" r="9" fill="var(--slate-200)" />
      <circle cx="92" cy="24" r="3.5" fill="var(--slate-400)" />
    </svg>
    <p class="title">{{ title }}</p>
    <p v-if="desc" class="desc">{{ desc }}</p>
    <div v-if="$slots.default" class="actions">
      <slot />
    </div>
  </div>
</template>

<script setup>
/**
 * 空状态 —— 规范 §5.10
 * 插图只用 slate-200/300/400；不出现彩色插画。
 */
defineProps({
  title: { type: String, default: '暂无数据' },
  desc: { type: String, default: '' }
})
</script>

<style scoped>
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--sp-7) var(--sp-5);
  text-align: center;
}

.art {
  margin-bottom: var(--sp-4);
}

.title {
  font-size: var(--fs-body);
  font-weight: 500;
  color: var(--slate-700);
}

.desc {
  margin-top: 6px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
  max-width: 360px;
  line-height: 1.6;
}

.actions {
  margin-top: var(--sp-4);
}
</style>
