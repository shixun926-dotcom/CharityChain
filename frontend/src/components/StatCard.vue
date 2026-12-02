<template>
  <div class="stat" :style="{ color: emphasis ? 'var(--slate-600)' : 'var(--slate-500)' }">
    <div class="deco" aria-hidden="true" />
    <div class="head">
      <div class="ic">
        <el-icon :size="18"><component :is="icon" /></el-icon>
      </div>
      <span class="label">{{ label }}</span>
    </div>
    <div class="value">
      <slot>
        <span class="num">{{ value }}</span>
        <span v-if="unit" class="unit">{{ unit }}</span>
      </slot>
    </div>
    <div v-if="hint" class="hint">{{ hint }}</div>
  </div>
</template>

<script setup>
/**
 * 指标卡 —— 规范 §5.8
 *
 * 红线：多张卡**不得**用红/橙/蓝/绿区分（颜色不编码含义，纯噪音）。
 * 统一 slate 色相，靠图标语义、文案与数值区分。
 * 若确需强调优先级，用明度（升到 --slate-600），不引入新色相。
 */
defineProps({
  label: { type: String, required: true },
  value: { type: [String, Number], default: '' },
  unit: { type: String, default: '' },
  hint: { type: String, default: '' },
  icon: { type: String, default: 'DataLine' },
  emphasis: { type: Boolean, default: false }
})
</script>

<style scoped>
.stat {
  position: relative;
  overflow: hidden;
  background: var(--card);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-1);
  padding: var(--sp-5);
}

.deco {
  position: absolute;
  right: -28px;
  top: -28px;
  width: 104px;
  height: 104px;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.06;
  pointer-events: none;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ic {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: var(--slate-100);
  color: var(--slate-600);
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  font-weight: 500;
}

.value {
  margin-top: var(--sp-4);
  font-size: 26px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.6px;
  line-height: 1.2;
}

.unit {
  margin-left: 4px;
  font-size: var(--fs-sm);
  font-weight: 500;
  color: var(--slate-500);
}

.hint {
  margin-top: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}
</style>
