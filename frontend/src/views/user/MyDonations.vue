<template>
  <div class="page">
    <PageHeader title="我的捐赠" subtitle="每一笔捐赠都可凭单号在链上核验">
      <el-button @click="$router.push({ name: 'verify' })">前往核验页</el-button>
    </PageHeader>

    <div v-if="loading" class="card card-pad">
      <div v-for="i in 5" :key="i" class="skeleton" style="height: 16px; margin-bottom: 14px" />
    </div>

    <template v-else-if="list.length">
      <section class="card">
        <div class="table">
          <div class="tr th">
            <span>捐赠单号</span>
            <span>项目</span>
            <span class="ta-r">金额</span>
            <span>上链状态</span>
            <span class="ta-r">捐赠时间</span>
            <span class="ta-c">操作</span>
          </div>
          <div v-for="d in list" :key="d.donationNo" class="tr">
            <span class="mono">{{ d.donationNo }}</span>
            <span class="proj" :title="d.projectTitle">{{ d.projectTitle || '—' }}</span>
            <span class="ta-r"><MoneyText :value="d.amount" size="sm" /></span>
            <span><ChainStatus :status="d.status" :tx-hash="d.txHash" /></span>
            <span class="ta-r muted small">{{ formatDateTime(d.donatedAt) }}</span>
            <span class="ta-c ops">
              <el-button link type="primary" @click="goDetail(d)">详情</el-button>
              <el-button link type="primary" @click="goVerify(d)">核验</el-button>
            </span>
          </div>
        </div>
      </section>

      <div class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :current-page="page"
          :page-size="pageSize"
          :total="total"
          @current-change="onPage"
        />
      </div>
    </template>

    <div v-else class="card">
      <EmptyState title="还没有捐赠记录" desc="挑一个在募项目，你的善意会立刻被写入区块链。">
        <el-button type="primary" @click="$router.push({ name: 'projects' })">去看看项目</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import MoneyText from '@/components/MoneyText.vue'
import ChainStatus from '@/components/ChainStatus.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchMyDonations } from '@/api/auth'
import { formatDateTime } from '@/utils/datetime'

const router = useRouter()

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const data = await fetchMyDonations({ page: page.value, pageSize })
    list.value = data?.list || []
    total.value = data?.total || 0
  } finally {
    loading.value = false
  }
}

function onPage(p) {
  page.value = p
  load()
}

function goDetail(d) {
  router.push({ name: 'my-donation-detail', params: { donationNo: d.donationNo } })
}

function goVerify(d) {
  router.push({ name: 'verify', query: { bizNo: d.donationNo, recordType: 'DONATION' } })
}

onMounted(load)
</script>

<style scoped>
.table {
  padding: var(--sp-2) var(--sp-4) var(--sp-3);
}

.tr {
  display: grid;
  grid-template-columns: 1.4fr 1.5fr 0.8fr 1.1fr 1fr 0.9fr;
  align-items: center;
  gap: var(--sp-3);
  padding: 12px 8px;
  border-bottom: 1px solid var(--line-2);
  font-size: var(--fs-sm);
}

.tr:last-child {
  border-bottom: none;
}

.tr.th {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  background: #f8f9fc;
  border-radius: var(--r-sm);
  border-bottom: none;
  padding: 10px 8px;
}

.proj {
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.muted {
  color: var(--slate-500);
}

.small {
  font-size: var(--fs-xs);
}

.ta-r {
  text-align: right;
}

.ta-c {
  text-align: center;
}

.ops {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
}

/* 表格单元内按钮默认有左右外边距，两个并排会挤成 3 个字宽 */
.ops :deep(.el-button + .el-button) {
  margin-left: 8px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-5);
}
</style>
