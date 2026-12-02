<template>
  <span class="money num" :class="[`money--${size}`, { 'money--muted': muted, 'money--strong': strong }]">
    {{ text }}
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { formatMoney, formatMoneyCompact, fenToYuan } from '@/utils/money'

/**
 * 金额展示统一出口
 * 目的：避免各页面各写一套 toFixed/toLocaleString，格式化口径不一致。
 * 入参一律为「分」。
 */
const props = defineProps({
  value: { type: [Number, String], default: 0 },
  size: { type: String, default: 'default' }, // default | sm | lg | xl
  compact: { type: Boolean, default: false },
  muted: { type: Boolean, default: false },
  strong: { type: Boolean, default: false },
  symbol: { type: Boolean, default: true },
  decimals: { type: Number, default: 2 }
})

const text = computed(() =>
  props.compact ? formatMoneyCompact(props.value) : formatMoney(props.value, { symbol: props.symbol, decimals: props.decimals })
)
</script>

<style scoped>
.money {
  font-variant-numeric: tabular-nums;
  font-feature-settings: "tnum";
  color: var(--ink);
  font-weight: 600;
  letter-spacing: -0.2px;
}

.money--sm {
  font-size: var(--fs-sm);
  font-weight: 500;
}

.money--lg {
  font-size: 20px;
  font-weight: 700;
}

.money--xl {
  font-size: 28px;
  font-weight: 700;
  letter-spacing: -0.6px;
}

.money--muted {
  color: var(--slate-500);
  font-weight: 500;
}

.money--strong {
  font-weight: 700;
}
</style>
