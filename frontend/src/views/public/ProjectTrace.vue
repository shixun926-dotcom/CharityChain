<template>
  <div class="page">
    <button class="back" type="button" @click="goBack">
      <el-icon :size="14"><ArrowLeft /></el-icon>
      返回项目详情
    </button>

    <!-- 加载态：骨架屏，禁止白屏（文档 9.3） -->
    <div v-if="loading" class="skeleton-wrap">
      <div class="card card-pad">
        <div class="skeleton" style="height: 26px; width: 46%" />
        <div class="skeleton" style="height: 14px; width: 30%; margin-top: 14px" />
        <div class="skeleton" style="height: 8px; margin-top: 24px" />
      </div>
      <div class="stats">
        <div v-for="i in 4" :key="i" class="card card-pad">
          <div class="skeleton" style="height: 12px; width: 40%" />
          <div class="skeleton" style="height: 26px; width: 62%; margin-top: 18px" />
        </div>
      </div>
      <div class="charts">
        <div class="card card-pad"><div class="skeleton" style="height: 220px" /></div>
        <div class="card card-pad"><div class="skeleton" style="height: 220px" /></div>
      </div>
    </div>

    <template v-else-if="project">
      <!-- 头部：项目身份 + 筹款进度 -->
      <section class="card card-pad hero">
        <div class="hero-top">
          <div class="hero-l">
            <div class="badges">
              <StatusTag :code="project.status" />
              <span class="tag-quiet">{{ categoryLabel }}</span>
              <span v-if="leftDays !== null && project.status === 'PUBLISHED'" class="tag-quiet">
                {{ leftDays > 0 ? `还剩 ${leftDays} 天` : '已到期' }}
              </span>
            </div>
            <h1 class="title">{{ project.title }}</h1>
            <p class="meta">
              {{ project.orgName }}
              <span class="sep">·</span>
              {{ formatDate(project.startAt) }} 至 {{ formatDate(project.endAt) }}
            </p>
          </div>
          <div class="hero-r">
            <el-button @click="goDetail">查看项目详情</el-button>
          </div>
        </div>

        <div class="goal">
          <div class="goal-head">
            <span class="goal-label">
              筹款进度 · 目标 <MoneyText :value="targetAmount" size="sm" muted />
            </span>
            <span class="goal-pct num">{{ progressPercent }}%</span>
          </div>
          <el-progress
            :percentage="progressPercent"
            :stroke-width="8"
            :show-text="false"
            color="var(--slate-500)"
          />
        </div>
      </section>

      <!-- 四张指标卡：同一 slate 色相，靠文案区分（规范 §5.8） -->
      <div class="stats">
        <StatCard label="累计捐赠" icon="Wallet" emphasis :hint="`${donationCount} 笔已确认捐赠`">
          <MoneyText :value="raisedAmount" size="lg" />
        </StatCard>
        <StatCard label="累计支出" icon="ShoppingCart" :hint="`${expenseCount} 笔已确认支出`">
          <MoneyText :value="spentAmount" size="lg" />
        </StatCard>
        <StatCard label="可用余额" icon="Coin" :hint="'已筹 − 已支出'">
          <MoneyText :value="availableAmount" size="lg" />
        </StatCard>
        <StatCard label="捐赠人次" icon="User" :hint="'按已确认捐赠计'">
          <span class="num big">{{ donationCount }}</span>
        </StatCard>
      </div>

      <!-- 资金流向 + 支出分类 -->
      <div class="charts">
        <section class="card card-pad">
          <div class="sec-head">
            <h2 class="sec-title">资金流向</h2>
            <span class="hint-text">口径：仅统计已上链确认的记录</span>
          </div>

          <div class="flow-total">
            <span class="flow-label">累计捐赠</span>
            <MoneyText :value="raisedAmount" size="xl" />
          </div>

          <div class="flow-bar" role="img" :aria-label="`累计捐赠 ${raisedAmount} 分，已支出 ${spentAmount} 分，可用余额 ${availableAmount} 分`">
            <div v-if="spentRatio > 0" class="seg seg-spent" :style="{ width: `${spentRatio}%` }" />
            <div v-if="restRatio > 0" class="seg seg-rest" :style="{ width: `${restRatio}%` }" />
          </div>

          <div class="flow-legend">
            <div class="lg-row">
              <span class="dot dot-spent" />
              <span class="lg-name">已支出</span>
              <MoneyText :value="spentAmount" size="sm" />
              <span class="lg-pct num">{{ spentRatio }}%</span>
            </div>
            <div class="lg-row">
              <span class="dot dot-rest" />
              <span class="lg-name">可用余额</span>
              <MoneyText :value="availableAmount" size="sm" />
              <span class="lg-pct num">{{ restRatio }}%</span>
            </div>
          </div>

          <p class="flow-note">
            <template v-if="inFlightAmount > 0">
              另有在途支出 <MoneyText :value="inFlightAmount" size="sm" muted />
              （待审核 / 待上链），确认后才计入「已支出」，因此暂未出现在上面的条形图中。
            </template>
            <template v-else>
              当前没有在途支出：已提交但未上链的支出会单独列出，确认后才计入「已支出」。
            </template>
          </p>
        </section>

        <section class="card card-pad">
          <div class="sec-head">
            <h2 class="sec-title">支出分类占比</h2>
            <span v-if="categoryItems.length" class="hint-text">共 {{ expenseCount }} 笔</span>
          </div>

          <template v-if="categoryItems.length">
            <DonutChart
              :data="chartData"
              :center-text="spentCompact"
              center-sub="累计支出"
              :height="250"
            />
            <ul class="cat-legend">
              <li v-for="c in categoryItems" :key="c.code" class="cat-row">
                <span class="dot" :style="{ background: c.color }" />
                <span class="cat-name">{{ c.name }}</span>
                <MoneyText :value="c.amount" size="sm" />
                <span class="lg-pct num">{{ c.percent }}%</span>
              </li>
            </ul>
          </template>
          <EmptyState v-else title="还没有支出记录" desc="组织提交支出并通过审核上链后，会在这里按分类汇总。" />
        </section>
      </div>

      <!-- 资金流水 -->
      <section class="card card-pad">
        <div class="sec-head">
          <h2 class="sec-title">资金流水</h2>
          <div class="segmented" role="tablist">
            <button
              v-for="t in filters"
              :key="t.value"
              type="button"
              class="seg-btn"
              :class="{ 'is-active': direction === t.value }"
              @click="setDirection(t.value)"
            >
              {{ t.label }}
            </button>
          </div>
        </div>

        <div v-if="recordsLoading" class="tl-loading">
          <div v-for="i in 3" :key="i" class="skeleton" style="height: 44px; margin-bottom: 12px" />
        </div>

        <template v-else-if="records.length">
          <el-timeline class="tl">
            <el-timeline-item
              v-for="r in records"
              :key="r.bizNo"
              :timestamp="formatDateTime(r.happenedAt)"
              placement="top"
              :color="r.recordType === 'EXPENSE' ? 'var(--slate-300)' : 'var(--slate-600)'"
            >
              <div class="rec">
                <div class="rec-l">
                  <span class="rec-type">{{ typeLabel(r.recordType) }}</span>
                  <span class="rec-party">{{ r.party || '—' }}</span>
                  <span class="mono rec-no">{{ r.bizNo }}</span>
                  <StatusTag v-if="r.status === 'REVERSED'" label="已冲销" tone="gray" size="small" />
                  <StatusTag v-else label="已上链" tone="ok" size="small" />
                </div>
                <div class="rec-r">
                  <span class="rec-amount num" :class="r.recordType === 'EXPENSE' ? 'is-out' : 'is-in'">
                    {{ r.recordType === 'EXPENSE' ? '−' : '+' }}<MoneyText :value="r.amount" size="sm" />
                  </span>
                  <el-button
                    v-if="r.recordType !== 'REVERSAL'"
                    link
                    type="primary"
                    class="rec-link"
                    @click="goVerify(r)"
                  >
                    验证
                  </el-button>
                </div>
              </div>
            </el-timeline-item>
          </el-timeline>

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

        <EmptyState v-else title="没有符合条件的流水" desc="换一个筛选条件试试，或稍后再来。" />
      </section>

      <!-- 免责声明：文档 9.2 要求固定在页面底部 -->
      <p class="disclaimer">本平台数据为课程项目模拟数据，捐赠为模拟行为，不涉及真实资金。</p>
    </template>

    <div v-else class="card">
      <EmptyState title="项目不存在或已下线" desc="请检查链接是否正确，或返回项目列表重新选择。">
        <el-button @click="$router.push({ name: 'projects' })">返回项目列表</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchProject, fetchRecords, fetchTrace } from '@/api/project'
import { calcProgress, fenToYuan, formatMoneyCompact } from '@/utils/money'
import { EXPENSE_CATEGORY, PROJECT_CATEGORY } from '@/utils/constants'
import { daysLeft, formatDate, formatDateTime } from '@/utils/datetime'
import StatusTag from '@/components/StatusTag.vue'
import StatCard from '@/components/StatCard.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import DonutChart from '@/components/charts/DonutChart.vue'

const route = useRoute()
const router = useRouter()

const project = ref(null)
const trace = ref(null)
const loading = ref(true)

const records = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const direction = ref('')
const recordsLoading = ref(false)

const filters = [
  { value: '', label: '全部' },
  { value: 'IN', label: '收入' },
  { value: 'OUT', label: '支出' }
]

/** 环形图配色：同色相明度分层，与 DonutChart 内的 RAMP 顺序保持一致 */
const CATEGORY_COLORS = ['#334155', '#64748b', '#94a3b8', '#cbd5e1', '#e2e8f0']

const categoryLabel = computed(() => PROJECT_CATEGORY[project.value?.categoryCode] || '公益项目')
const leftDays = computed(() => daysLeft(project.value?.endAt))

/* trace 优先，缺失时回落到项目详情字段，保证页面不会整块空白 */
const raisedAmount = computed(() => trace.value?.raisedAmount ?? project.value?.raisedAmount ?? 0)
const spentAmount = computed(() => trace.value?.spentAmount ?? project.value?.spentAmount ?? 0)
const availableAmount = computed(
  () => trace.value?.availableAmount ?? Math.max(raisedAmount.value - spentAmount.value, 0)
)
const targetAmount = computed(() => trace.value?.targetAmount ?? project.value?.targetAmount ?? 0)
const donationCount = computed(() => trace.value?.donationCount ?? project.value?.donorCount ?? 0)
const expenseCount = computed(() => trace.value?.expenseCount ?? 0)
const inFlightAmount = computed(() => trace.value?.inFlightAmount ?? 0)

const progressPercent = computed(() =>
  Math.round(calcProgress(raisedAmount.value, targetAmount.value) * 100)
)

/** 条形图比例：分母是「累计捐赠」，已支出 + 余额 = 100% */
const spentRatio = computed(() => {
  const base = raisedAmount.value
  if (!base) return 0
  const ratio = (spentAmount.value / base) * 100
  return Math.min(Math.round(ratio * 10) / 10, 100)
})
const restRatio = computed(() => Math.max(Math.round((100 - spentRatio.value) * 10) / 10, 0))

const spentCompact = computed(() => formatMoneyCompact(spentAmount.value))

const categoryItems = computed(() => {
  const list = trace.value?.expenseByCategory || []
  const sum = list.reduce((s, c) => s + Number(c.amount || 0), 0)
  return list.map((c, i) => ({
    code: c.categoryCode,
    name: EXPENSE_CATEGORY[c.categoryCode] || c.categoryCode || '其他',
    amount: Number(c.amount || 0),
    count: Number(c.count || 0),
    color: CATEGORY_COLORS[i % CATEGORY_COLORS.length],
    percent: sum > 0 ? Math.round((Number(c.amount || 0) / sum) * 1000) / 10 : 0
  }))
})

/** ECharts 只吃「元」，接口一律「分」，转换只在这一处做 */
const chartData = computed(() =>
  categoryItems.value.map((c) => ({ name: c.name, value: fenToYuan(c.amount) }))
)

function typeLabel(type) {
  if (type === 'EXPENSE') return '资金支出'
  if (type === 'REVERSAL') return '支出冲销'
  return '捐赠收入'
}

async function load() {
  loading.value = true
  try {
    const [p, t] = await Promise.allSettled([
      fetchProject(route.params.projectNo),
      fetchTrace(route.params.projectNo)
    ])
    if (p.status === 'rejected') {
      project.value = null
      return
    }
    project.value = p.value
    trace.value = t.status === 'fulfilled' ? t.value : null
    await loadRecords()
  } catch {
    project.value = null
  } finally {
    loading.value = false
  }
}

async function loadRecords() {
  recordsLoading.value = true
  try {
    const data = await fetchRecords(route.params.projectNo, {
      page: page.value,
      pageSize,
      direction: direction.value || undefined
    })
    records.value = data?.list || []
    total.value = data?.total || 0
  } catch {
    records.value = []
    total.value = 0
  } finally {
    recordsLoading.value = false
  }
}

function setDirection(value) {
  if (direction.value === value) return
  direction.value = value
  page.value = 1
  loadRecords()
}

function onPage(p) {
  page.value = p
  loadRecords()
}

function goDetail() {
  router.push({ name: 'project-detail', params: { projectNo: route.params.projectNo } })
}

function goVerify(record) {
  router.push({
    name: 'verify',
    query: { bizNo: record.bizNo, recordType: record.recordType }
  })
}

function goBack() {
  if (window.history.length > 1) router.back()
  else goDetail()
}

onMounted(load)
</script>

<style scoped>
.back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: none;
  background: transparent;
  color: var(--slate-500);
  font-size: var(--fs-sm);
  cursor: pointer;
  padding: 4px 0;
  margin-bottom: var(--sp-4);
}

.back:hover {
  color: var(--ink);
}

.skeleton-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
}

/* ---------------- 头部 ---------------- */
.hero {
  margin-bottom: var(--sp-4);
}

.hero-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-4);
}

.hero-l {
  min-width: 0;
}

.badges {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tag-quiet {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  padding: 3px 10px;
  border-radius: var(--r-pill);
  background: var(--slate-100);
}

.title {
  margin-top: var(--sp-3);
  font-size: 24px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.4px;
  line-height: 1.4;
}

.meta {
  margin-top: 8px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

.goal {
  margin-top: var(--sp-5);
}

.goal-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
}

.goal-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.goal-pct {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
}

/* ---------------- 指标卡 ---------------- */
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
}

.big {
  font-size: 26px;
  font-weight: 700;
  color: var(--ink);
}

/* ---------------- 图表区 ---------------- */
.charts {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
  align-items: stretch;
}

/* 两张卡片等高：说明文字贴底，空白落在中间，不显得"半张空卡" */
.charts > section {
  display: flex;
  flex-direction: column;
}

.sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
  margin-bottom: var(--sp-4);
}

.sec-title {
  font-size: var(--fs-h2);
  font-weight: 600;
  color: var(--ink);
}

.hint-text {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.flow-total {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.flow-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.flow-bar {
  display: flex;
  height: 14px;
  margin-top: var(--sp-4);
  border-radius: var(--r-pill);
  background: var(--slate-100);
  overflow: hidden;
}

.seg {
  height: 100%;
  transition: width 0.4s ease;
}

.seg-spent {
  background: var(--slate-500);
}

.seg-rest {
  background: var(--slate-200);
}

.flow-legend {
  margin-top: var(--sp-4);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.lg-row {
  display: grid;
  grid-template-columns: 10px minmax(0, 1fr) auto 56px;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-sm);
}

.lg-name {
  color: var(--slate-600);
}

.lg-pct {
  text-align: right;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}

.dot-spent {
  background: var(--slate-500);
}

.dot-rest {
  background: var(--slate-200);
}

.flow-note {
  margin-top: auto;
  padding: 10px 12px;
  border-radius: var(--r-md);
  background: var(--slate-50);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--slate-500);
}

.cat-legend {
  margin-top: var(--sp-2);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.cat-row {
  display: grid;
  grid-template-columns: 10px minmax(0, 1fr) auto 48px;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-sm);
}

.cat-name {
  color: var(--slate-600);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 分段筛选 ---------------- */
.segmented {
  display: inline-flex;
  padding: 2px;
  background: var(--slate-100);
  border-radius: var(--r-md);
}

.seg-btn {
  border: none;
  background: transparent;
  padding: 5px 14px;
  border-radius: var(--r-sm);
  font-size: var(--fs-xs);
  color: var(--slate-500);
  cursor: pointer;
  transition: all 0.16s ease;
}

.seg-btn:hover {
  color: var(--ink);
}

.seg-btn.is-active {
  background: var(--card);
  color: var(--ink);
  font-weight: 600;
  box-shadow: var(--sh-1);
}

/* ---------------- 流水 ---------------- */
.tl {
  padding-left: 2px;
}

.tl-loading {
  padding: var(--sp-2) 0;
}

.rec {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-4);
}

.rec-l {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  min-width: 0;
}

.rec-type {
  font-size: var(--fs-xs);
  color: var(--slate-600);
  background: var(--slate-100);
  border-radius: var(--r-pill);
  padding: 3px 10px;
}

.rec-party {
  font-size: var(--fs-sm);
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 320px;
}

.rec-no {
  color: var(--slate-400);
}

.rec-r {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
  flex-shrink: 0;
}

.rec-amount {
  display: inline-flex;
  align-items: center;
  gap: 1px;
  font-size: var(--fs-sm);
}

.rec-amount.is-out {
  color: var(--slate-600);
}

.rec-amount.is-in {
  color: var(--ink);
}

.rec-link {
  font-size: var(--fs-xs);
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-4);
}

.disclaimer {
  margin-top: var(--sp-5);
  text-align: center;
  font-size: var(--fs-xs);
  color: var(--slate-400);
  line-height: 1.7;
}

@media (max-width: 1080px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .charts {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .stats {
    grid-template-columns: 1fr;
  }

  .hero-top {
    flex-direction: column;
  }

  .rec {
    flex-direction: column;
    gap: 6px;
  }
}
</style>
