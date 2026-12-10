<template>
  <div class="wrap">
    <PageHeader title="组织概览" subtitle="你发起的项目、筹款与支出情况">
      <el-button type="primary" @click="$router.push({ name: 'org-project-new' })">发起新项目</el-button>
    </PageHeader>

    <div class="stats">
      <StatCard label="在募项目" :value="overview.publishedCount || 0" unit="个" hint="已上链并对外募捐" icon="Folder" emphasis />
      <StatCard label="累计筹得" :value="raised" hint="捐赠人实时到账" icon="Wallet" />
      <StatCard label="累计支出" :value="spent" hint="凭证已上链" icon="Tickets" />
      <StatCard label="待办事项" :value="2" unit="项" hint="1 个项目待提交审核" icon="Bell" />
    </div>

    <section class="card card-pad flow-card">
      <div class="head">
        <h2>发布一个项目的完整流程</h2>
        <StatusTag label="审核通过后才会上链" tone="gray" size="small" />
      </div>
      <div class="flow">
        <div v-for="(s, i) in steps" :key="s.title" class="step">
          <span class="idx num">{{ String(i + 1).padStart(2, '0') }}</span>
          <p class="s-title">{{ s.title }}</p>
          <p class="s-desc">{{ s.desc }}</p>
        </div>
      </div>
      <p class="note">
        注意：项目审核通过后会进入 <strong>上链中（PUBLISHING）</strong> 状态，只有链上存证成功才转为「募捐中」。
        这一步失败时会重试，不会出现"前台可见但链上查不到"的情况。
      </p>
    </section>

    <section class="card">
      <EmptyState title="查看我发起的项目" desc="草稿、审核中、已驳回与已发布项目都在这里统一管理，可提交审核或发布执行进度。">
        <el-button type="primary" @click="$router.push({ name: 'org-projects' })">打开项目管理</el-button>
      </EmptyState>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchOverview } from '@/api/stats'
import { formatMoneyCompact } from '@/utils/money'

const overview = ref({})

const raised = computed(() => (overview.value.totalRaised ? formatMoneyCompact(overview.value.totalRaised) : '¥0'))
const spent = computed(() => (overview.value.totalSpent ? formatMoneyCompact(overview.value.totalSpent) : '¥0'))

const steps = [
  { title: '填写并保存草稿', desc: '项目信息、目标金额、起止时间' },
  { title: '提交平台审核', desc: '材料齐全后由管理员核验' },
  { title: '等待链上存证', desc: '审核通过即写入合约，完成后自动发布' },
  { title: '支出需再次审核', desc: '每笔支出上传凭证，通过后上链' }
]

onMounted(async () => {
  overview.value = (await fetchOverview()) || {}
})
</script>

<style scoped>
.wrap {
  width: 100%;
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--sp-4);
}

.flow-card {
  margin-top: var(--sp-4);
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--sp-4);
}

.head h2 {
  font-size: var(--fs-h2);
  font-weight: 600;
  color: var(--ink);
}

.flow {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--sp-4);
}

.step {
  padding: var(--sp-4);
  background: var(--slate-50);
  border-radius: var(--r-md);
}

.idx {
  font-size: 11px;
  color: var(--slate-400);
  letter-spacing: 0.5px;
}

.s-title {
  margin-top: 6px;
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
}

.s-desc {
  margin-top: 4px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
  line-height: 1.6;
}

.note {
  margin-top: var(--sp-4);
  padding-top: var(--sp-4);
  border-top: 1px dashed var(--line);
  font-size: var(--fs-xs);
  line-height: 1.75;
  color: var(--slate-500);
}

.note strong {
  color: var(--ink-2);
  font-weight: 600;
}

@media (max-width: 1080px) {
  .stats,
  .flow {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
