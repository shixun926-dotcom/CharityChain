<template>
  <div class="wrap">
    <PageHeader title="捐赠明细" subtitle="全量检索每一笔捐赠的单据、捐赠人与链上状态">
      <el-button :loading="loading" @click="load">刷新</el-button>
    </PageHeader>

    <div class="toolbar">
      <div class="chips" role="tablist">
        <button
          v-for="c in statusFilters"
          :key="c.value"
          type="button"
          class="chip"
          :class="{ 'is-active': status === c.value }"
          @click="onStatus(c.value)"
        >
          {{ c.label }}
        </button>
      </div>
      <div class="filters">
        <el-input
          v-model="keyword"
          class="kw"
          placeholder="单号 / 哈希 / 捐赠人 / 项目"
          clearable
          @keyup.enter="reload"
          @clear="reload"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-select v-model="projectNo" class="proj-select" placeholder="全部项目" clearable @change="reload">
          <el-option
            v-for="p in projects"
            :key="p.projectNo"
            :label="p.title"
            :value="p.projectNo"
          />
        </el-select>
        <el-date-picker
          v-model="range"
          class="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="true"
          @change="reload"
        />
      </div>
    </div>

    <p class="summary">
      共 <b class="num">{{ total }}</b> 笔
      <span class="sep">·</span>
      当前页金额合计 <b class="num"><MoneyText :value="pageAmount" size="sm" /></b>
      <span class="sep">·</span>
      <span class="muted">金额单位：元；时间按浏览器本地时区展示</span>
    </p>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="donationNo" class="table">
        <el-table-column label="捐赠" min-width="220">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title mono">{{ row.donationNo }}</p>
              <p class="meta">{{ formatDateTime(row.donatedAt) }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="项目" min-width="180">
          <template #default="{ row }">
            <p class="proj" :title="row.projectTitle">{{ row.projectTitle || '—' }}</p>
            <p class="meta mono">{{ row.projectNo }}</p>
          </template>
        </el-table-column>

        <el-table-column label="捐赠人" width="130">
          <template #default="{ row }">
            <div class="donor">
              <span>{{ row.donorName || '—' }}</span>
              <span v-if="row.isAnonymous" class="anon">匿名</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="金额" width="110" align="right">
          <template #default="{ row }">
            <MoneyText :value="row.amount" size="sm" strong />
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <StatusTag :code="row.status" size="small" />
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" align="right">
          <template #default="{ row }">
            <div class="ops">
              <el-button link type="primary" @click="goVerify(row)">核验</el-button>
              <el-button v-if="row.txHash" link type="primary" @click="goChain(row)">链上</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        title="没有符合条件的捐赠"
        desc="换个关键词或清空时间范围再试。"
      />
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
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchAdminDonations, fetchAdminProjects } from '@/api/admin'
import { DONATION_STATUS } from '@/utils/constants'
import { dayjs, formatDateTime } from '@/utils/datetime'

const router = useRouter()

const statusFilters = [
  { value: '', label: '全部' },
  ...Object.entries(DONATION_STATUS).map(([value, meta]) => ({ value, label: meta.label }))
]

const list = ref([])
const projects = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const loading = ref(false)

const status = ref('')
const keyword = ref('')
const projectNo = ref('')
const range = ref(null)

/** 本页金额合计：运营最常问「这一天大概收了多少」，不必自己加 */
const pageAmount = computed(() => list.value.reduce((sum, d) => sum + (Number(d.amount) || 0), 0))

/**
 * 日期范围 → 带偏移的 ISO-8601。
 * 后端按 UTC 比较，直接传 '2026-12-01' 会被当成 UTC 零点，
 * 早 8 小时的单据就漏掉了，必须把本地时区显式带上。
 */
function rangeParams() {
  if (!range.value || range.value.length !== 2) return {}
  const [start, end] = range.value
  return {
    from: dayjs(start).startOf('day').format('YYYY-MM-DDTHH:mm:ssZ'),
    to: dayjs(end).endOf('day').format('YYYY-MM-DDTHH:mm:ssZ')
  }
}

async function load() {
  loading.value = true
  try {
    const data = await fetchAdminDonations({
      page: page.value,
      pageSize,
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      projectNo: projectNo.value || undefined,
      ...rangeParams()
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

async function loadProjects() {
  try {
    const data = await fetchAdminProjects({ page: 1, pageSize: 100 })
    projects.value = data?.list || []
  } catch {
    projects.value = []
  }
}

function reload() {
  page.value = 1
  load()
}

function onStatus(value) {
  status.value = value
  reload()
}

function onPage(p) {
  page.value = p
  load()
}

function goVerify(row) {
  router.push({ name: 'verify', query: { bizNo: row.donationNo, recordType: 'DONATION' } })
}

function goChain(row) {
  router.push({ name: 'chain-tx', params: { txHash: row.txHash } })
}

onMounted(() => {
  load()
  loadProjects()
})
</script>

<style scoped>
.wrap {
  width: 100%;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
  margin-bottom: var(--sp-3);
  flex-wrap: wrap;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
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

.filters {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  flex-wrap: wrap;
}

.kw {
  width: 240px;
}

.proj-select {
  width: 168px;
}

.range {
  width: 250px;
}

.summary {
  margin-bottom: var(--sp-3);
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.summary b {
  font-weight: 600;
  color: var(--ink);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

.muted {
  color: var(--slate-400);
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  line-height: 1.5;
  white-space: nowrap;
}

.proj {
  font-size: var(--fs-sm);
  color: var(--ink-2);
  line-height: 1.5;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  margin-top: 2px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.donor {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: var(--fs-sm);
  color: var(--ink-2);
}

.anon {
  padding: 1px 6px;
  border-radius: var(--r-sm);
  background: var(--slate-100);
  font-size: 11px;
  color: var(--slate-500);
}

.ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-4);
}

@media (max-width: 1180px) {
  .filters {
    width: 100%;
  }

  .kw {
    flex: 1;
    min-width: 200px;
  }
}
</style>
