<template>
  <div class="page-head">
    <div class="text">
      <h1 class="title">{{ title }}</h1>
      <p v-if="subtitle" class="sub">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.default" class="actions">
      <slot />
    </div>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--sp-5);
  margin-bottom: var(--sp-5);
  flex-wrap: wrap;
}

.title {
  font-size: var(--fs-h1);
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.3px;
}

.sub {
  margin-top: 6px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
}

.actions {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
}
</style>
