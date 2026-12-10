<template>
  <div class="wrap">
    <PageHeader title="申请支出" subtitle="提交后进入平台审核，通过并完成链上存证后才计入项目已支出">
      <el-button @click="goBack">返回列表</el-button>
    </PageHeader>

    <section class="card card-pad">
      <el-form
        ref="formRef"
        v-loading="pageLoading"
        :model="form"
        :rules="rules"
        label-position="top"
        class="form"
        @submit.prevent
      >
        <el-form-item label="支出所属项目" prop="projectNo">
          <el-select
            v-model="form.projectNo"
            placeholder="选择项目"
            filterable
            style="width: 100%"
            @change="onProjectChange"
          >
            <el-option v-for="p in projects" :key="p.projectNo" :label="p.title" :value="p.projectNo">
              <div class="opt">
                <span class="opt-title">{{ p.title }}</span>
                <span class="opt-no mono">{{ p.projectNo }}</span>
              </div>
            </el-option>
          </el-select>
          <p v-if="!pageLoading && !projects.length" class="field-tip warn">
            当前没有可申请支出的项目：项目需通过审核并完成链上存证（状态为「募捐中」或「已结束」）。
          </p>
        </el-form-item>

        <!-- 资金概况：让组织在填金额前就知道上限，而不是提交后被拒 -->
        <div v-if="selectedProject" class="fund">
          <div class="fund-item">
            <span class="fund-label">已到账</span>
            <MoneyText :value="selectedProject.raisedAmount" size="sm" />
          </div>
          <div class="fund-item">
            <span class="fund-label">已支出</span>
            <MoneyText :value="selectedProject.spentAmount" size="sm" />
          </div>
          <div class="fund-item">
            <span class="fund-label">在途（待审/待上链）</span>
            <MoneyText :value="inFlight" size="sm" muted />
          </div>
          <div class="fund-item">
            <span class="fund-label">本次最多可申请</span>
            <MoneyText :value="applicable" size="sm" strong />
          </div>
        </div>

        <div class="two-col">
          <el-form-item label="支出金额（元）" prop="amountYuan">
            <el-input-number
              v-model="form.amountYuan"
              :min="0.01"
              :precision="2"
              :step="100"
              controls-position="right"
              style="width: 100%"
            />
            <p class="field-tip">
              上限为「已到账 − 已支出 − 在途」。审核时平台会再校验一次，期间余额被占用会被拒。
            </p>
          </el-form-item>

          <el-form-item label="支出分类" prop="categoryCode">
            <el-select v-model="form.categoryCode" placeholder="选择分类" style="width: 100%">
              <el-option
                v-for="(label, code) in EXPENSE_CATEGORY"
                :key="code"
                :label="label"
                :value="code"
              />
            </el-select>
          </el-form-item>
        </div>

        <el-form-item label="用途说明" prop="purpose">
          <el-input
            v-model="form.purpose"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：采购过冬棉衣 320 套，含运费，供应商为怒江州福贡县百货公司"
          />
          <p class="field-tip">写清「买了什么、多少、向谁买」，这是捐赠人核对支出的主要依据。</p>
        </el-form-item>

        <div class="two-col">
          <el-form-item label="发生时间" prop="occurredAt">
            <el-date-picker
              v-model="form.occurredAt"
              type="datetime"
              placeholder="选择支出发生时间"
              format="YYYY-MM-DD HH:mm"
              :disabled-date="disableFuture"
              style="width: 100%"
            />
            <p class="field-tip">不能晚于当前时间——凭证对应的是一笔已发生的支出。</p>
          </el-form-item>

          <el-form-item label="凭证文件">
            <div class="upload">
              <input
                ref="fileInput"
                type="file"
                accept=".jpg,.jpeg,.png,.webp,.pdf"
                hidden
                @change="onFileChange"
              />
              <div v-if="!proofFile" class="upload-empty" @click="pickFile">
                <el-icon :size="16"><UploadFilled /></el-icon>
                <span>上传发票 / 收据 / 签收单</span>
                <span class="upload-hint">jpg、png、webp、pdf，≤ 5MB</span>
              </div>
              <div v-else class="upload-file">
                <div class="upload-info">
                  <span class="upload-name">{{ proofFile.originalName }}</span>
                  <span class="upload-meta mono">{{ shortSha(proofFile.sha256) }}</span>
                </div>
                <el-button link type="danger" :disabled="uploading" @click="clearFile">移除</el-button>
              </div>
              <p class="field-tip">
                文件上传后由服务端计算 SHA-256，参与链上摘要——凭证被改动，核验即不一致。
                <span v-if="uploading" class="uploading">正在上传…</span>
              </p>
            </div>
          </el-form-item>
        </div>

        <div v-if="selectedProject" class="preview">
          <p class="preview-title">提交前确认</p>
          <div class="preview-row">
            <span>项目</span>
            <span class="preview-strong">{{ selectedProject.title }}</span>
          </div>
          <div class="preview-row">
            <span>金额</span>
            <span class="preview-strong"><MoneyText :value="amountFen" size="sm" /></span>
          </div>
          <div class="preview-row">
            <span>提交后剩余额度</span>
            <span>
              <MoneyText :value="applicableAfter" size="sm" muted />（本次申请计入在途）
            </span>
          </div>
          <div class="preview-row">
            <span>凭证</span>
            <span>{{ proofFile ? proofFile.originalName : '未上传' }}</span>
          </div>
        </div>

        <div class="actions">
          <el-button @click="goBack">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submit">提交审核</el-button>
        </div>
      </el-form>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import MoneyText from '@/components/MoneyText.vue'
import { createExpense, uploadFile } from '@/api/expense'
import { fetchOrgProjects } from '@/api/org'
import { fetchTrace } from '@/api/project'
import { EXPENSE_CATEGORY } from '@/utils/constants'
import { yuanToFen, fenToYuan } from '@/utils/money'
import { dayjs } from '@/utils/datetime'

const router = useRouter()
const route = useRoute()

const formRef = ref(null)
const fileInput = ref(null)
const projects = ref([])
const pageLoading = ref(true)
const submitting = ref(false)
const uploading = ref(false)
const inFlight = ref(0)
const proofFile = ref(null)

const form = reactive({
  projectNo: '',
  amountYuan: 0,
  categoryCode: 'SUPPLIES',
  purpose: '',
  occurredAt: null
})

const selectedProject = computed(() =>
  projects.value.find((p) => p.projectNo === form.projectNo) || null
)
const amountFen = computed(() => yuanToFen(form.amountYuan))
/** 可申请额度 = 可用余额 − 在途；与后端 API-50 的校验口径一致 */
const applicable = computed(() =>
  selectedProject.value ? Math.max(selectedProject.value.availableAmount - inFlight.value, 0) : 0
)
const applicableAfter = computed(() => Math.max(applicable.value - amountFen.value, 0))

const rules = {
  projectNo: [{ required: true, message: '请选择支出所属项目', trigger: 'change' }],
  amountYuan: [
    {
      validator: (_, value, cb) => {
        const fen = yuanToFen(value)
        if (!fen || fen <= 0) return cb(new Error('请填写支出金额'))
        if (selectedProject.value && fen > applicable.value) {
          return cb(new Error('超出可申请额度，请调整金额或等审核完成'))
        }
        return cb()
      },
      trigger: 'blur'
    }
  ],
  categoryCode: [{ required: true, message: '请选择支出分类', trigger: 'change' }],
  purpose: [{ required: true, message: '请填写用途说明', trigger: 'blur' }],
  occurredAt: [{ required: true, message: '请选择发生时间', trigger: 'change' }]
}

const disableFuture = (date) => date.getTime() > Date.now()
const shortSha = (sha) => (sha ? `${sha.slice(0, 8)}…${sha.slice(-6)}` : '')

async function loadProjects() {
  pageLoading.value = true
  try {
    const data = await fetchOrgProjects({ page: 1, pageSize: 100 })
    projects.value = (data?.list || []).filter((p) => ['PUBLISHED', 'CLOSED'].includes(p.status))
    // 从项目页跳过来时带上 projectNo，省一次选择
    const preset = route.query.projectNo
    if (preset && projects.value.some((p) => p.projectNo === preset)) {
      form.projectNo = preset
      await onProjectChange(preset)
    }
  } catch {
    projects.value = []
  } finally {
    pageLoading.value = false
  }
}

/** 拉在途支出：可申请额度必须以服务端口径为准，不能前端自己猜 */
async function onProjectChange(projectNo) {
  inFlight.value = 0
  if (!projectNo) return
  try {
    const trace = await fetchTrace(projectNo)
    inFlight.value = trace?.inFlightAmount || 0
  } catch {
    inFlight.value = 0
  }
}

function pickFile() {
  fileInput.value?.click()
}

async function onFileChange(event) {
  const file = event.target.files?.[0]
  // 允许重复选择同一文件
  event.target.value = ''
  if (!file) return
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('文件超过 5MB，请压缩后再上传')
    return
  }
  uploading.value = true
  try {
    const vo = await uploadFile(file, 'EXPENSE_PROOF')
    proofFile.value = vo
    ElMessage.success('凭证已上传')
  } catch {
    /* 已由请求层提示 */
  } finally {
    uploading.value = false
  }
}

function clearFile() {
  proofFile.value = null
}

/** 后端 OffsetDateTime：本地时间带偏移，避免 UTC 差 8 小时 */
const toIso = (d) => (d ? dayjs(d).format('YYYY-MM-DDTHH:mm:ssZ') : null)

async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    ElMessage.warning('请补齐必填项')
    return
  }

  if (!proofFile.value) {
    try {
      await ElMessageBox.confirm(
        '未上传凭证时，链上摘要不包含凭证信息，审计时无法核对这笔钱花在了什么上。仍要提交？',
        '没有凭证文件',
        { confirmButtonText: '仍要提交', cancelButtonText: '去上传', type: 'warning' }
      )
    } catch {
      return
    }
  }

  submitting.value = true
  try {
    await createExpense({
      projectNo: form.projectNo,
      amount: amountFen.value,
      categoryCode: form.categoryCode,
      purpose: form.purpose.trim(),
      occurredAt: toIso(form.occurredAt),
      proofFileId: proofFile.value?.id
    })
    ElMessage.success('已提交，等待平台审核')
    router.push({ name: 'org-expenses' })
  } catch {
    /* 余额不足等错误已由请求层提示 */
  } finally {
    submitting.value = false
  }
}

function goBack() {
  router.push({ name: 'org-expenses' })
}

onMounted(loadProjects)
</script>

<style scoped>
.wrap {
  width: 100%;
  max-width: 880px;
}

.form {
  padding-top: var(--sp-2);
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-4);
}

.field-tip {
  margin-top: 4px;
  font-size: var(--fs-xs);
  line-height: 1.6;
  color: var(--slate-400);
}

.field-tip.warn {
  color: var(--warn-text);
}

.opt {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
}

.opt-title {
  color: var(--ink);
}

.opt-no {
  font-size: 11px;
  color: var(--slate-400);
}

.fund {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--sp-3);
  padding: var(--sp-3) var(--sp-4);
  margin-bottom: var(--sp-5);
  background: var(--slate-50);
  border-radius: var(--r-md);
}

.fund-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.fund-label {
  font-size: 11px;
  color: var(--slate-500);
}

.upload {
  width: 100%;
}

.upload-empty {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px dashed var(--line);
  border-radius: var(--r-md);
  color: var(--slate-500);
  font-size: var(--fs-xs);
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease;
}

.upload-empty:hover {
  border-color: var(--slate-400);
  color: var(--ink);
}

.upload-hint {
  margin-left: auto;
  color: var(--slate-400);
}

.upload-file {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 8px 12px;
  border: 1px solid var(--line);
  border-radius: var(--r-md);
}

.upload-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.upload-name {
  font-size: var(--fs-xs);
  color: var(--ink-2);
  word-break: break-all;
}

.upload-meta {
  font-size: 11px;
  color: var(--slate-400);
}

.uploading {
  color: var(--info-text);
}

.preview {
  margin-top: var(--sp-2);
  margin-bottom: var(--sp-5);
  padding: var(--sp-3) var(--sp-4);
  background: var(--slate-50);
  border-radius: var(--r-md);
}

.preview-title {
  font-size: var(--fs-xs);
  font-weight: 600;
  color: var(--slate-600);
  margin-bottom: 8px;
}

.preview-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 5px 0;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.preview-strong {
  color: var(--ink);
  font-weight: 500;
  text-align: right;
}

.actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--sp-3);
  padding-top: var(--sp-2);
  border-top: 1px solid var(--line);
}

@media (max-width: 720px) {
  .two-col,
  .fund {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
