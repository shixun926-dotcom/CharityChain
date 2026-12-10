<template>
  <div class="page">
    <div class="container">
      <header class="head">
        <h1 class="title">区块链浏览</h1>
        <p class="sub">
          平台把项目、捐赠、支出与冲销的摘要写入合约。这里的每一条都能点进去看原始交易，
          也可以用单号自行重算摘要比对。
        </p>
      </header>

      <div class="stats">
        <div class="stat">
          <span class="stat-label">链上交易总数</span>
          <span class="stat-value num">{{ overview.total }}<em>笔</em></span>
        </div>
        <div class="stat">
          <span class="stat-label">成功写入</span>
          <span class="stat-value num">{{ overview.success }}<em>笔</em></span>
        </div>
        <div class="stat">
          <span class="stat-label">失败</span>
          <span class="stat-value num">{{ overview.failed }}<em>笔</em></span>
        </div>
      </div>

      <div class="toolbar">
        <div class="chips" role="tablist">
          <button
            v-for="c in typeFilters"
            :key="c.value"
            type="button"
            class="chip"
            :class="{ 'is-active': bizType === c.value }"
            @click="onType(c.value)"
          >
            {{ c.label }}
          </button>
        </div>
        <el-select v-model="status" placeholder="全部状态" clearable class="picker" @change="reload">
          <el-option label="已确认" value="SUCCESS" />
          <el-option label="失败" value="FAILED" />
        </el-select>
      </div>

      <section v-loading="loading" class="card table-card">
        <el-table v-if="list.length" :data="list" row-key="txHash" class="table">
          <el-table-column label="交易哈希" min-width="240">
            <template #default="{ row }">
              <router-link :to="`/chain/tx/${row.txHash}`" class="hash mono">
                {{ shortHash(row.txHash) }}
              </router-link>
            </template>
          </el-table-column>

          <el-table-column label="业务" min-width="220">
            <template #default="{ row }">
              <div class="biz">
                <span class="biz-type">{{ typeLabel(row.bizType) }}</span>
                <span class="biz-no mono">{{ row.bizNo }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="合约方法" width="150">
            <template #default="{ row }">
              <span class="mono method">{{ row.method }}</span>
            </template>
          </el-table-column>

          <el-table-column label="区块" width="100" align="right">
            <template #default="{ row }">
              <span class="num">{{ row.blockNumber ?? '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="上链时间" width="160">
            <template #default="{ row }">
              <span class="muted small">{{ row.recordedAt ? formatDateTime(row.recordedAt) : '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <StatusTag
                :label="row.status === 'SUCCESS' ? '已确认' : '失败'"
                :tone="row.status === 'SUCCESS' ? 'ok' : 'crit'"
                size="small"
              />
            </template>
          </el-table-column>
        </el-table>

        <EmptyState
          v-else-if="!loading"
          title="没有符合条件的链上记录"
          desc="换一个业务类型或状态试试。"
        >
          <el-button v-if="bizType || status" @click="reset">清除筛选</el-button>
        </EmptyState>
      </section>

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :current-page="page"
          :page-size="pageSize"
          :total="total"
          @current-change="onPage"
        />
      </div>

      <p class="foot-note">
        想核验某条记录有没有被改过？拿着单号去
        <router-link :to="{ name: 'verify' }" class="link">链上核验</router-link>
        重算一次摘要即可。
      </p>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchTransactions } from '@/api/chain'
import { formatDateTime } from '@/utils/datetime'

const typeFilters = [
  { value: '', label: '全部' },
  { value: 'PROJECT', label: '项目' },
  { value: 'DONATION', label: '捐赠' },
  { value: 'EXPENSE', label: '支出' },
  { value: 'REVERSAL', label: '冲销' }
]

const TYPE_LABEL = {
  PROJECT: '项目存证',
  DONATION: '捐赠存证',
  EXPENSE: '支出存证',
  REVERSAL: '冲销存证'
}

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const bizType = ref('')
const status = ref('')
const loading = ref(true)

// 概览用全站口径：拿 size=1 的 total，避免只统计当前页造成误导
const overview = reactive({ total: 0, success: 0, failed: 0 })

const typeLabel = (code) => TYPE_LABEL[code] || code
const shortHash = (hash) => (hash ? `${hash.slice(0, 12)}…${hash.slice(-10)}` : '—')

async function load() {
  loading.value = true
  try {
    const data = await fetchTransactions({
      page: page.value,
      pageSize,
      bizType: bizType.value || undefined,
      status: status.value || undefined
    })
    list.value = data?.list || []
    total.value = data?.total || 0
  } catch {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function onType(value) {
  bizType.value = value
  reload()
}

function onPage(p) {
  page.value = p
  load()
}

function reset() {
  bizType.value = ''
  status.value = ''
  reload()
}

async function loadOverview() {
  try {
    const [all, ok] = await Promise.all([
      fetchTransactions({ page: 1, size: 1 }),
      fetchTransactions({ page: 1, size: 1, status: 'SUCCESS' })
    ])
    overview.total = all?.total || 0
    overview.success = ok?.total || 0
    overview.failed = Math.max(overview.total - overview.success, 0)
  } catch {
    overview.total = 0
    overview.success = 0
    overview.failed = 0
  }
}

onMounted(() => {
  load()
  loadOverview()
})
</script>

<style scoped>
.page {
  padding: var(--sp-6) 0 var(--sp-7);
}

.container {
  max-width: var(--container);
  margin: 0 auto;
  padding: 0 var(--sp-5);
}

.head {
  margin-bottom: var(--sp-5);
}

.title {
  font-size: var(--fs-2xl);
  font-weight: 700;
  color: var(--ink);
}

.sub {
  margin-top: var(--sp-2);
  max-width: 720px;
  font-size: var(--fs-sm);
  line-height: 1.85;
  color: var(--slate-500);
}

.stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--sp-3);
  margin-bottom: var(--sp-5);
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: var(--sp-4);
  background: var(--slate-50);
  border-radius: var(--r-md);
}

.stat-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.stat-value {
  font-size: var(--fs-xl);
  font-weight: 600;
  color: var(--ink);
}

.stat-value em {
  margin-left: 3px;
  font-size: var(--fs-xs);
  font-style: normal;
  font-weight: 400;
  color: var(--slate-400);
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
  flex-wrap: wrap;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  border: 1px solid var(--line);
  background: var(--card);
  color: var(--slate-600);
  font-size: var(--fs-xs);
  padding: 6px 14px;
  border-radius: var(--r-pill);
  cursor: pointer;
  transition: all 0.16s ease;
}

.chip:hover {
  border-color: #cfd4df;
  color: var(--ink);
}

.chip.is-active {
  background: var(--slate-900);
  border-color: var(--slate-900);
  color: #fff;
}

.picker {
  width: 160px;
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.hash {
  color: var(--ink);
  text-decoration: underline;
  text-underline-offset: 3px;
  text-decoration-color: var(--slate-300);
  font-size: var(--fs-xs);
}

.hash:hover {
  text-decoration-color: var(--slate-500);
}

.biz {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.biz-type {
  font-size: var(--fs-xs);
  color: var(--ink-2);
}

.biz-no {
  font-size: 11px;
  color: var(--slate-400);
}

.method {
  font-size: 11px;
  color: var(--slate-500);
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-4);
}

.foot-note {
  margin-top: var(--sp-5);
  font-size: var(--fs-xs);
  color: var(--slate-400);
  line-height: 1.8;
}

.link {
  color: var(--ink);
  text-decoration: underline;
  text-underline-offset: 3px;
}

@media (max-width: 720px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .picker {
    width: 100%;
  }
}
</style>
