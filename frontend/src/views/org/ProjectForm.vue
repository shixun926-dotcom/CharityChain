<template>
  <div class="wrap">
    <PageHeader :title="isEdit ? '编辑项目' : '新建项目'" :subtitle="subtitle">
      <el-button @click="goList">返回列表</el-button>
    </PageHeader>

    <el-alert
      v-if="!editable"
      class="notice"
      type="warning"
      :closable="false"
      show-icon
      :title="`当前状态「${statusLabel}」不可编辑`"
      description="仅草稿与被驳回的项目可以修改。审核中与已发布项目已锁定，避免与链上存证不一致。"
    />

    <el-alert
      v-else-if="project?.status === 'REJECTED' && project.reviewRemark"
      class="notice"
      type="error"
      :closable="false"
      show-icon
      title="项目被驳回，请按意见修改后重新提交"
      :description="project.reviewRemark"
    />

    <section v-loading="loading" class="card card-pad">
      <el-steps :active="step" align-center finish-status="finish" class="steps">
        <el-step title="基本信息" description="名称、分类、简介" />
        <el-step title="项目详情" description="介绍与封面" />
        <el-step title="时间与金额" description="目标与周期" />
      </el-steps>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="form"
        :disabled="!editable"
      >
        <!-- 第一步 -->
        <div v-show="step === 0">
          <el-form-item label="项目名称" prop="title">
            <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="例如：山区儿童助学计划" />
          </el-form-item>

          <el-form-item label="项目分类" prop="categoryCode">
            <el-select v-model="form.categoryCode" placeholder="请选择分类" style="width: 100%">
              <el-option v-for="(label, value) in PROJECT_CATEGORY" :key="value" :label="label" :value="value" />
            </el-select>
          </el-form-item>

          <el-form-item label="一句话简介" prop="summary">
            <el-input
              v-model="form.summary"
              type="textarea"
              :rows="2"
              maxlength="300"
              show-word-limit
              placeholder="说清「帮助谁、做什么、目标多少」，会展示在项目卡片上"
            />
          </el-form-item>
        </div>

        <!-- 第二步 -->
        <div v-show="step === 1">
          <el-form-item label="项目详情" prop="content">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="10"
              maxlength="60000"
              show-word-limit
              placeholder="背景、执行方案、受益对象、预算构成、监督方式。支持换行，前台按段落渲染。"
            />
          </el-form-item>

          <el-form-item label="封面图片链接（可选）">
            <el-input v-model="form.coverUrl" maxlength="500" placeholder="https://… 图片直链，留空则使用默认封面" />
            <p class="field-tip">图片上传接口（API-74）已具备，前端接入后可直接上传到平台存储。</p>
          </el-form-item>
        </div>

        <!-- 第三步 -->
        <div v-show="step === 2">
          <el-form-item label="目标金额（元）" prop="amountYuan">
            <el-input-number
              v-model="form.amountYuan"
              :min="1"
              :max="1000000"
              :precision="2"
              :step="1000"
              controls-position="right"
              style="width: 100%"
            />
            <p class="field-tip">范围 1 元 ~ 100 万元。提交后目标金额会写入链上摘要，发布后不可修改。</p>
          </el-form-item>

          <div class="two-col">
            <el-form-item label="开始时间" prop="startAt">
              <el-date-picker
                v-model="form.startAt"
                type="datetime"
                placeholder="选择开始时间"
                format="YYYY-MM-DD HH:mm"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="结束时间" prop="endAt">
              <el-date-picker
                v-model="form.endAt"
                type="datetime"
                placeholder="选择结束时间"
                format="YYYY-MM-DD HH:mm"
                style="width: 100%"
              />
            </el-form-item>
          </div>

          <div class="preview">
            <p class="preview-title">提交前确认</p>
            <div class="preview-row">
              <span>项目</span>
              <span class="preview-strong">{{ form.title || '—' }}</span>
            </div>
            <div class="preview-row">
              <span>分类</span>
              <span>{{ PROJECT_CATEGORY[form.categoryCode] || '—' }}</span>
            </div>
            <div class="preview-row">
              <span>目标金额</span>
              <MoneyText :value="yuanToFen(form.amountYuan || 0)" size="sm" />
            </div>
            <div class="preview-row">
              <span>周期</span>
              <span>{{ form.startAt ? formatDateTime(form.startAt) : '—' }} 至 {{ form.endAt ? formatDateTime(form.endAt) : '—' }}</span>
            </div>
            <p class="preview-note">
              保存后进入「草稿」。提交审核通过后，平台会先把项目写入区块链，链上确认成功才对外募捐。
            </p>
          </div>
        </div>
      </el-form>

      <div class="actions">
        <el-button v-if="step > 0" @click="prev">上一步</el-button>
        <el-button v-if="step < 2" type="primary" @click="next">下一步</el-button>

        <template v-if="step === 2">
          <el-button v-if="editable" :loading="saving" @click="save(false)">保存草稿</el-button>
          <el-button v-if="editable" type="primary" :loading="saving" @click="save(true)">
            保存并提交审核
          </el-button>
        </template>

        <span class="actions-tip">
          {{ editable ? '草稿也需填写完整字段（接口校验），提交审核只是状态变更。' : '当前状态已锁定，如需修改请联系平台管理员。' }}
        </span>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import MoneyText from '@/components/MoneyText.vue'
import { createProject, submitProject, updateProject } from '@/api/org'
import { fetchProject } from '@/api/project'
import { fenToYuan, yuanToFen } from '@/utils/money'
import { PROJECT_CATEGORY, PROJECT_STATUS, statusMeta } from '@/utils/constants'
import { formatDateTime } from '@/utils/datetime'

const route = useRoute()
const router = useRouter()

const isEdit = computed(() => Boolean(route.params.projectNo))
const project = ref(null)
const loading = ref(false)
const saving = ref(false)
const step = ref(0)
const formRef = ref(null)

const form = reactive({
  title: '',
  categoryCode: 'EDU',
  summary: '',
  content: '',
  coverUrl: '',
  amountYuan: 10000,
  startAt: null,
  endAt: null
})

const statusLabel = computed(() => statusMeta(PROJECT_STATUS, project.value?.status).label)
/** 只有草稿与被驳回可编辑（文档 3.2 状态表） */
const editable = computed(() => !isEdit.value || ['DRAFT', 'REJECTED'].includes(project.value?.status))

const subtitle = computed(() =>
  isEdit.value ? '仅草稿与被驳回的项目可修改，审核通过与发布后字段会锁定' : '先存为草稿，材料齐全后再提交平台审核'
)

const rules = {
  title: [{ required: true, message: '请填写项目名称', trigger: 'blur' }],
  categoryCode: [{ required: true, message: '请选择项目分类', trigger: 'change' }],
  summary: [{ required: true, message: '请填写一句话简介', trigger: 'blur' }],
  content: [{ required: true, message: '请填写项目详情', trigger: 'blur' }],
  amountYuan: [
    { required: true, message: '请填写目标金额', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (!(Number(value) >= 1)) callback(new Error('目标金额最低 1 元'))
        else if (Number(value) > 1000000) callback(new Error('目标金额最高 100 万元'))
        else callback()
      },
      trigger: 'blur'
    }
  ],
  startAt: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endAt: [
    { required: true, message: '请选择结束时间', trigger: 'change' },
    {
      validator: (_rule, value, callback) => {
        if (!value) return callback(new Error('请选择结束时间'))
        if (form.startAt && dayjs(value).valueOf() <= dayjs(form.startAt).valueOf()) {
          return callback(new Error('结束时间必须晚于开始时间'))
        }
        if (dayjs(value).valueOf() <= Date.now()) {
          return callback(new Error('结束时间必须晚于当前时间'))
        }
        return callback()
      },
      trigger: 'change'
    }
  ]
}

const STEP_FIELDS = [['title', 'categoryCode', 'summary'], ['content'], ['amountYuan', 'startAt', 'endAt']]

async function validateStep(index) {
  if (!formRef.value) return false
  try {
    await formRef.value.validateField(STEP_FIELDS[index])
    return true
  } catch {
    return false
  }
}

async function next() {
  if (!(await validateStep(step.value))) return
  step.value += 1
}

function prev() {
  if (step.value > 0) step.value -= 1
}

/** 转 ISO-8601 带偏移（后端 OffsetDateTime 要求），统一按本地时区偏移 */
const toIso = (d) => (d ? dayjs(d).format('YYYY-MM-DDTHH:mm:ssZ') : null)

function payload() {
  return {
    title: form.title.trim(),
    summary: form.summary.trim(),
    content: form.content,
    categoryCode: form.categoryCode,
    targetAmount: yuanToFen(form.amountYuan),
    startAt: toIso(form.startAt),
    endAt: toIso(form.endAt),
    coverUrl: form.coverUrl.trim() || undefined
  }
}

async function save(thenSubmit) {
  if (saving.value) return
  // 保存同样要求字段完整（后端 ProjectUpsertReq 全字段必填）
  try {
    await formRef.value.validate()
  } catch {
    ElMessage.warning('还有必填项没填完，请按提示补齐后再保存')
    return
  }

  saving.value = true
  try {
    let saved
    if (isEdit.value) {
      saved = await updateProject(route.params.projectNo, payload())
    } else {
      saved = await createProject(payload())
    }

    if (thenSubmit) {
      try {
        await submitProject(saved.projectNo)
        ElMessage.success('已提交审核，平台核验通过后将自动上链并发布')
      } catch {
        // 保存成功但提交失败：项目已是草稿，回列表让用户重试，避免误以为没保存
        ElMessage.warning('项目已保存为草稿，但提交审核未成功，可在列表中重试')
      }
    } else {
      ElMessage.success(isEdit.value ? '已保存' : '已保存为草稿')
    }

    router.push({ name: 'org-projects' })
  } catch {
    /* 字段级错误由请求层提示 */
  } finally {
    saving.value = false
  }
}

async function loadProject() {
  if (!isEdit.value) return
  loading.value = true
  try {
    const p = await fetchProject(route.params.projectNo)
    project.value = p
    form.title = p.title || ''
    form.categoryCode = p.categoryCode || 'OTHER'
    form.summary = p.summary || ''
    form.content = p.content || ''
    form.coverUrl = p.coverUrl || ''
    form.amountYuan = fenToYuan(p.targetAmount)
    form.startAt = p.startAt ? dayjs(p.startAt).toDate() : null
    form.endAt = p.endAt ? dayjs(p.endAt).toDate() : null
  } catch {
    ElMessage.error('项目加载失败，请返回列表重试')
  } finally {
    loading.value = false
  }
}

function goList() {
  router.push({ name: 'org-projects' })
}

onMounted(async () => {
  await loadProject()
  // 编辑被驳回项目时，直接停在最后一步，方便改完就提交
  if (isEdit.value && project.value?.status === 'REJECTED') step.value = 2
})
</script>

<style scoped>
.wrap {
  width: 100%;
  max-width: 920px;
}

.notice {
  margin-bottom: var(--sp-4);
}

.steps {
  margin-bottom: var(--sp-6);
}

.form {
  padding-top: var(--sp-2);
}

.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--sp-4);
}

.field-tip {
  margin-top: 6px;
  font-size: var(--fs-xs);
  line-height: 1.6;
  color: var(--slate-500);
}

.preview {
  margin-top: var(--sp-4);
  padding: var(--sp-4);
  border-radius: var(--r-md);
  background: var(--slate-50);
}

.preview-title {
  font-size: var(--fs-xs);
  font-weight: 600;
  color: var(--slate-600);
  margin-bottom: var(--sp-3);
}

.preview-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
  padding: 7px 0;
  font-size: var(--fs-sm);
  color: var(--slate-500);
  border-bottom: 1px solid var(--line-2);
}

.preview-row:last-of-type {
  border-bottom: none;
}

.preview-strong {
  color: var(--ink);
  font-weight: 600;
}

.preview-note {
  margin-top: var(--sp-3);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--slate-500);
}

.actions {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  margin-top: var(--sp-6);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--line-2);
  flex-wrap: wrap;
}

.actions-tip {
  margin-left: auto;
  font-size: var(--fs-xs);
  color: var(--slate-400);
}

@media (max-width: 720px) {
  .two-col {
    grid-template-columns: 1fr;
  }

  .actions-tip {
    margin-left: 0;
    width: 100%;
  }
}
</style>
