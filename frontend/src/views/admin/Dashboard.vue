<template>
  <div class="wrap">
    <PageHeader title="平台概览" subtitle="待审核、上链异常与平台累计数据">
      <el-button @click="$router.push({ name: 'verify' })">链上核验</el-button>
    </PageHeader>

    <div class="stats">
      <StatCard label="累计募集" :value="raised" hint="全平台已上链捐赠" icon="Wallet" emphasis />
      <StatCard label="累计支出" :value="spent" hint="含在途与已确认" icon="Tickets" />
      <StatCard label="在募项目" :value="overview.publishedCount || 0" unit="个" hint="已发布且未结束" icon="Folder" />
      <StatCard label="链上记录" :value="overview.chainRecordCount || 0" unit="条" hint="合约已确认" icon="Connection" />
    </div>

    <div class="cols">
      <section class="card card-pad">
        <div class="head">
          <h2>待办队列</h2>
          <StatusTag label="上线后由后端推送" tone="gray" size="small" />
        </div>
        <div class="todo-list">
          <router-link v-for="t in todos" :key="t.title" :to="t.to" class="todo">
            <div class="todo-ic">
              <el-icon :size="16"><component :is="t.icon" /></el-icon>
            </div>
            <div class="todo-text">
              <p class="t-title">{{ t.title }}</p>
              <p class="t-desc">{{ t.desc }}</p>
            </div>
            <el-icon :size="14" class="arrow"><ArrowRight /></el-icon>
          </router-link>
        </div>
      </section>

      <section class="card card-pad">
        <div class="head">
          <h2>链路状态</h2>
        </div>
        <div class="kv">
          <span>业务库</span>
          <StatusTag label="连接正常" tone="ok" size="small" />
        </div>
        <div class="kv">
          <span>上链调度器</span>
          <StatusTag label="运行中" tone="ok" size="small" />
        </div>
        <div class="kv">
          <span>合约地址</span>
          <span class="mono">0x5FbD…0aa3</span>
        </div>
        <div class="kv">
          <span>网络</span>
          <span class="mono">Hardhat · chainId 31337</span>
        </div>
        <p class="note">
          以上为设计文档 12.4 的检查项。接入后端后改由 <code>/api/sys/chain/health</code> 实时返回。
        </p>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fetchOverview } from '@/api/stats'
import { formatMoneyCompact } from '@/utils/money'

const overview = ref({})

const raised = computed(() => (overview.value.totalRaised ? formatMoneyCompact(overview.value.totalRaised) : '¥0'))
const spent = computed(() => (overview.value.totalSpent ? formatMoneyCompact(overview.value.totalSpent) : '¥0'))

const todos = [
  { title: '项目审核', desc: '审核通过后才会上链并对外募捐', to: '/admin/review', icon: 'DocumentChecked' },
  { title: '支出审核', desc: '核对凭证后放行，合约侧还会校验余额', to: '/admin/expenses', icon: 'Tickets' },
  { title: '上链任务', desc: '查看 RETRY_WAIT 与 DEAD 任务', to: '/admin/chain-tasks', icon: 'Connection' }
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

.cols {
  margin-top: var(--sp-4);
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: var(--sp-4);
  align-items: start;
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

.todo-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.todo {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
  padding: 12px 10px;
  border-radius: var(--r-md);
  transition: background 0.16s ease;
}

.todo:hover {
  background: var(--slate-50);
}

.todo-ic {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: var(--slate-100);
  color: var(--slate-600);
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.todo-text {
  flex: 1;
  min-width: 0;
}

.t-title {
  font-size: var(--fs-sm);
  font-weight: 500;
  color: var(--ink);
}

.t-desc {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  margin-top: 1px;
}

.arrow {
  color: var(--slate-300);
}

.kv {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 0;
  font-size: var(--fs-sm);
  color: var(--slate-500);
  border-bottom: 1px solid var(--line-2);
}

.kv:last-of-type {
  border-bottom: none;
}

.note {
  margin-top: var(--sp-4);
  font-size: 11px;
  line-height: 1.7;
  color: var(--slate-400);
}

.note code {
  font-family: var(--font-mono);
  background: var(--slate-100);
  padding: 1px 4px;
  border-radius: 3px;
}

@media (max-width: 1080px) {
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }

  .cols {
    grid-template-columns: 1fr;
  }
}
</style>
