<template>
  <article class="pcard" @click="$router.push({ name: 'project-detail', params: { projectNo: project.projectNo } })">
    <div class="cover">
      <el-icon :size="30" class="cover-ic"><component :is="categoryIcon" /></el-icon>
      <span class="cover-label">{{ categoryLabel }}</span>
    </div>

    <div class="body">
      <div class="row-1">
        <h3 class="title" :title="project.title">{{ project.title }}</h3>
        <StatusTag :code="project.status" size="small" />
      </div>
      <p class="org">{{ project.orgName }}</p>
      <p class="summary">{{ project.summary }}</p>

      <div class="progress">
        <div class="bar">
          <div class="bar-inner" :style="{ width: `${progressPercent}%` }" />
        </div>
        <div class="metrics">
          <span class="raised">
            <MoneyText :value="project.raisedAmount" size="sm" strong />
            <em>/ {{ compactTarget }}</em>
          </span>
          <span class="pct num">{{ progressPercent }}%</span>
        </div>
      </div>
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import StatusTag from './StatusTag.vue'
import MoneyText from './MoneyText.vue'
import { calcProgress, formatMoneyCompact } from '@/utils/money'
import { PROJECT_CATEGORY } from '@/utils/constants'

/**
 * 项目卡 —— 规范 §5.12 / §5.9
 * 封面不使用彩色大图：统一中性渐变 + 分类图标，彩色面积保持为 0。
 * 进度条用 --slate-500，不用品牌色填充（避免与"危险/成功"语义冲突）。
 */
const props = defineProps({
  project: { type: Object, required: true }
})

const ICONS = {
  EDU: 'Reading',
  MEDICAL: 'FirstAidKit',
  POVERTY: 'House',
  DISASTER: 'Umbrella',
  OTHER: 'Star'
}

const categoryIcon = computed(() => ICONS[props.project.categoryCode] || 'Files')
const categoryLabel = computed(() => PROJECT_CATEGORY[props.project.categoryCode] || '公益项目')
const progressPercent = computed(() => Math.round(calcProgress(props.project.raisedAmount, props.project.targetAmount) * 100))
const compactTarget = computed(() => formatMoneyCompact(props.project.targetAmount))
</script>

<style scoped>
.pcard {
  background: var(--card);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-1);
  overflow: hidden;
  cursor: pointer;
  transition: box-shadow 0.18s ease, transform 0.18s ease;
  display: flex;
  flex-direction: column;
}

.pcard:hover {
  box-shadow: var(--sh-2);
  transform: translateY(-2px);
}

.cover {
  height: 108px;
  background: linear-gradient(135deg, var(--slate-100) 0%, var(--slate-200) 100%);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--sp-5);
  position: relative;
}

.cover-ic {
  color: var(--slate-400);
}

.cover-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  background: rgba(255, 255, 255, 0.72);
  padding: 3px 10px;
  border-radius: var(--r-pill);
  font-weight: 500;
}

.body {
  padding: var(--sp-4) var(--sp-5) var(--sp-5);
  display: flex;
  flex-direction: column;
  flex: 1;
}

.row-1 {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-3);
}

.title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.org {
  margin-top: 4px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.summary {
  margin-top: 10px;
  font-size: var(--fs-sm);
  color: var(--ink-2);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 42px;
}

.progress {
  margin-top: auto;
  padding-top: var(--sp-4);
}

.bar {
  height: 6px;
  border-radius: var(--r-pill);
  background: var(--slate-100);
  overflow: hidden;
}

.bar-inner {
  height: 100%;
  background: var(--slate-500);
  border-radius: var(--r-pill);
  transition: width 0.4s ease;
}

.metrics {
  margin-top: 10px;
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.raised em {
  font-style: normal;
  font-size: var(--fs-xs);
  color: var(--slate-500);
  margin-left: 2px;
}

.pct {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  font-weight: 500;
}
</style>
