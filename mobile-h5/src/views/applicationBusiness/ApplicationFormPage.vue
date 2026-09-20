<template>
  <main class="application-business application-business-form">
    <van-nav-bar
      fixed
      left-arrow
      :title="`${mode === 'create' ? '新建' : mode === 'change' ? '变更' : '编辑'}${definition.title}`"
      @click-left="goBack(router)"
    />
    <header class="business-heading"><div><span class="business-eyebrow">申请办理</span><h1>{{ definition.title }}</h1><p>按卡片填写申请信息，核对后在底部保存。</p></div></header>
    <p v-if="error" class="business-error" role="alert">{{ error }}</p>
    <van-loading v-if="loading" vertical>读取表单</van-loading>
    <van-form v-else-if="ready && permitted" @submit="save">
      <section class="business-card">
        <h2>申请归属</h2>
        <ProjectSelectField
          v-if="kind !== 'plan' || !isPurchasePlan(form.planType)"
          v-model="form.projectId"
          required
          label="项目"
          :disabled="mode === 'change'"
        />
        <van-field
          v-if="kind !== 'plan'"
          v-model="documentNo"
          label="单据号"
          required
          :rules="[{ required: true, message: '请填写单据号' }]"
        />
        <van-field v-if="kind === 'plan'" v-model.trim="form.planNo" label="计划名称" required maxlength="64" placeholder="请输入计划名称" :rules="[{ required: true, message: '请输入计划名称' }]" />
        <template v-if="kind !== 'plan'">
          <van-field :model-value="applicantName" label="申请人" readonly />
          <van-field :model-value="departmentName" label="申请部门" readonly />
          <label class="business-select"
            >计划来源<select v-model="form.planApprovalId">
              <option value="">不关联计划</option>
              <option
                v-for="plan in plans"
                :key="plan.id"
                :value="String(plan.id)"
              >
                {{ plan.planNo }}
              </option>
            </select></label
          >
          <van-button
            v-if="planTotal > plans.length"
            size="small"
            :loading="plansLoading"
            @click="loadPlans(planPage + 1)"
            >更多计划</van-button
          >
          <p v-if="planError" class="business-error">
            {{ planError }}
            <van-button size="mini" @click="loadPlans(1)">重试</van-button>
          </p>
        </template>
      </section>
      <section class="business-card">
        <h2>{{ kind === 'cost' ? '费用信息' : kind === 'plan' ? '计划信息' : '申请说明' }}</h2>
        <template v-if="kind === 'cost'">
          <van-field
            v-model="form.costType"
            label="费用类型"
            required
            :rules="[{ required: true }]"
          />
          <van-field
            v-model="form.amount"
            label="金额"
            inputmode="decimal"
            required
            @blur="normalizeCostAmount"
          />
          <van-field
            v-model="form.occurDate"
            label="发生日期"
            type="date"
            required
          />
          <van-field
            v-model="form.description"
            label="费用说明"
            type="textarea"
            autosize
          />
        </template>
        <template v-if="kind === 'plan'">
          <PlanTypeSelectField v-model="form.planType" />
          <PlanPurchaseItems v-if="isPurchasePlan(form.planType)" v-model="form.purchaseItems" />
          <PlanSupplierSelectField v-model="form.supplier" />
          <van-field
            v-model="form.amount"
            label="申请金额"
            :readonly="isPurchasePlan(form.planType)"
            inputmode="decimal"
          />
          <van-field
            v-model="form.budget"
            label="预算金额"
            inputmode="decimal"
          />
          <van-field
            v-model="form.content"
            label="计划内容"
            type="textarea"
            autosize
          />
          <FileUploadField
            ref="attachments"
            v-model="form.attachmentUrls"
            label="附件"
            :upload="uploadPlanApprovalAttachment"
          />
        </template>
        <van-field
          v-if="kind !== 'cost'"
          v-model="form.reason"
          label="申请原因"
          type="textarea"
          autosize
        />
        <van-field
          v-if="kind === 'material'"
          :model-value="riskText"
          label="AI 风险等级"
          readonly
        />
        <van-field
          v-if="kind === 'plan'"
          v-model="form.remark"
          label="备注"
          type="textarea"
          autosize
        />
      </section>
      <section v-if="kind === 'material'" class="business-card">
        <h2>领料明细</h2>
        <article
          v-for="(item, index) in form.items"
          :key="index"
          class="business-card"
        >
          <MaterialSelectField v-model="item.materialId" required />
          <van-field
            v-model="item.qty"
            label="数量"
            inputmode="decimal"
            required
          />
          <van-field
            v-model="item.unitPrice"
            label="单价"
            inputmode="decimal"
          />
          <van-field v-model="item.remark" label="备注" />
          <van-button
            size="small"
            type="danger"
            plain
            :disabled="form.items.length === 1"
            @click="form.items.splice(index, 1)"
            >移除此项</van-button
          >
        </article>
        <van-button
          size="small"
          @click="
            form.items.push({
              materialId: '',
              qty: '',
              unitPrice: '',
              remark: '',
            })
          "
          >添加物料</van-button
        >
      </section>
      <section class="business-card">
        <h2>扩展信息</h2>
        <CustomFieldsEditor ref="customFields" v-model="form.customData" />
      </section>
      <p v-if="mode === 'change'" class="business-muted">
        保存变更将生成新版本并重新发起审批。
      </p>
      <footer class="business-fixed-actions">
        <van-button
          native-type="button"
          :disabled="saving"
          @click="goBack(router)"
          >取消</van-button
        ><van-button
          block
          native-type="submit"
          type="primary"
          :loading="saving"
          :disabled="saving"
          >{{ mode === 'change' ? '确认变更并提交' : '保存草稿' }}</van-button
        >
      </footer>
    </van-form>
    <van-button v-else-if="!loading" block @click="load">重新读取</van-button>
  </main>
</template>
<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import MaterialSelectField from '@/components/MaterialSelectField.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import PlanSupplierSelectField from './PlanSupplierSelectField.vue'
import { getUserProfile } from '@/api/auth'
import PlanTypeSelectField from '@/components/PlanTypeSelectField.vue'
import PlanPurchaseItems from '@/components/PlanPurchaseItems.vue'
import { isPurchasePlan, purchaseItemsError, purchaseAmount, type PlanPurchaseItem } from '@/api/mobilePlanApproval'
import { uploadPlanApprovalAttachment } from '@/api/mobilePlanApproval'
import { normalizeLongId } from '@/api/mobileReport'
import { hasStoredPermission } from '@/utils/permissions'
import { formatDisplayDate } from '@/utils/dateDisplay'
import {
  applicationDefinitions,
  getBusinessApplication,
  getBusinessApplications,
  saveBusinessApplication,
  type ApplicationKind,
  type BusinessApplication,
} from '@/api/mobileApplicationBusiness'
import './applicationBusiness.css'
const props = defineProps<{ kind: ApplicationKind }>()
const route = useRoute(),
  router = useRouter()
const definition = computed(() => applicationDefinitions[props.kind])
const mode = computed(() =>
  route.query.id
    ? route.query.mode === 'change'
      ? 'change'
      : 'update'
    : 'create',
)
const permitted = computed(() =>
  hasStoredPermission(
    `project:${definition.value.endpoint}:${mode.value === 'create' ? 'create' : 'update'}`,
  ),
)
const loading = ref(false),
  saving = ref(false),
  ready = ref(false),
  error = ref('')
const applicantName = ref(''),
  departmentName = ref(''),
  plans = ref<BusinessApplication[]>([]),
  planTotal = ref(0),
  plansLoading = ref(false),
  planError = ref('')
let planPage = 0,
  planGeneration = 0
const form = reactive({
  projectId: '',
  applyNo: '',
  requisitionNo: '',
  applicantUserId: '',
  applicantDeptId: '',
  planApprovalId: '',
  sourceId: '',
  costType: '',
  amount: '',
  occurDate: '',
  description: '',
  reason: '',
  planNo: '',
  planType: '',
  purchaseItems: [] as PlanPurchaseItem[],
  supplier: '',
  budget: '',
  content: '',
  remark: '',
  aiRiskLevel: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>,
  items: [{ materialId: '', qty: '', unitPrice: '', remark: '' }],
})
const documentNo = computed({
  get: () => (props.kind === 'cost' ? form.applyNo : form.requisitionNo),
  set: (value: string) => {
    if (props.kind === 'cost') form.applyNo = value
    else form.requisitionNo = value
  },
})
const riskText = computed(() => {
  const risk = form.aiRiskLevel
  const labels: Record<string, string> = { high: '高风险', medium: '中风险', low: '低风险', normal: '正常' }
  return risk ? labels[risk] || '风险等级未知' : '未评估'
})
const customFields = ref<InstanceType<typeof CustomFieldsEditor>>(),
  attachments = ref<InstanceType<typeof FileUploadField>>()
function normalizeCostAmount() {
  if (props.kind !== 'cost' || !/^\d+(?:\.\d+)?$/.test(form.amount)) return
  const [whole, fraction = ''] = form.amount.split('.')
  const cents = BigInt(whole) * 100n + BigInt(fraction.slice(0, 2).padEnd(2, '0'))
  form.amount = `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
}
async function loadPlans(page = 1) {
  if (props.kind === 'plan') return
  if (!form.projectId) {
    plans.value = []
    planTotal.value = 0
    return
  }
  const current = ++planGeneration
  plansLoading.value = true
  planError.value = ''
  try {
    const result = await getBusinessApplications('plan', {
      pageNo: page,
      pageSize: 30,
      projectId: form.projectId,
      status: 'approved',
    })
    if (current !== planGeneration) return
    plans.value =
      page === 1 ? result.list || [] : [...plans.value, ...(result.list || [])]
    planTotal.value = result.total
    planPage = page
  } catch (cause) {
    if (current === planGeneration)
      planError.value =
        cause instanceof Error ? cause.message : '计划选项加载失败'
  } finally {
    if (current === planGeneration) plansLoading.value = false
  }
}
async function load() {
  loading.value = true
  ready.value = false
  error.value = ''
  try {
    if (!permitted.value) throw new Error('当前账号没有此操作权限')
    if (props.kind === 'plan' && mode.value === 'change')
      throw new Error('计划申请不支持版本变更')
    if (mode.value !== 'create') {
      const id = normalizeLongId(route.query.id)
      if (!id) throw new Error('申请编号无效，请从列表重新进入')
      const detail = await getBusinessApplication(props.kind, id)
      applicantName.value = detail.applicantUserName || '—'
      departmentName.value = detail.applicantDeptName || '—'
      if (
        !detail.availableActions?.includes(
          mode.value === 'change' ? 'CHANGE' : 'EDIT',
        )
      )
        throw new Error('当前申请不允许此操作，请返回列表刷新')
      for (const key of Object.keys(form) as (keyof typeof form)[]) {
        const value = detail[key as keyof BusinessApplication]
        if (
          value !== undefined &&
          value !== null &&
          typeof form[key] === 'string'
        )
          Object.assign(form, {
            [key]: key === 'occurDate' ? formatDisplayDate(value, '') : String(value)
          })
      }
      form.purchaseItems = (detail.purchaseItems || []).map(item => ({ ...item, projectId: String(item.projectId || detail.projectId || ''), projectName: item.projectName || detail.projectName, materialId: String(item.materialId) }))
      normalizeCostAmount()
      form.customData = { ...detail.customData }
      form.attachmentUrls = [...(detail.attachmentUrls || [])]
      if (detail.items?.length)
        form.items = detail.items.map((item) => ({
          materialId: String(item.materialId),
          qty: String(item.qty),
          unitPrice: item.unitPrice == null ? '' : String(item.unitPrice),
          remark: item.remark || '',
        }))
    } else if (props.kind !== 'plan') {
      const profile = await getUserProfile()
      form.applicantUserId = String(profile.id)
      form.applicantDeptId =
        profile.dept?.id == null ? '' : String(profile.dept.id)
      applicantName.value = profile.nickname
      departmentName.value = profile.dept?.name || '未配置部门'
    }
    ready.value = true
    if (props.kind !== 'plan') void loadPlans()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '表单读取失败'
  } finally {
    loading.value = false
  }
}
const decimal = (value: string, places: number, positive = false) =>
  new RegExp(`^\\d+(?:\\.\\d{1,${places}})?$`).test(value) &&
  (!positive || /[1-9]/.test(value))
async function save() {
  if (saving.value || !ready.value || !permitted.value) return
  error.value = ''
  normalizeCostAmount()
  if (props.kind === 'plan' && (!form.planNo.trim() || form.planNo.trim().length > 64)) {
    error.value = '请输入不超过 64 个字符的计划名称'
    return
  }
  if (!(props.kind === 'plan' && isPurchasePlan(form.planType)) && !normalizeLongId(form.projectId)) {
    error.value = '请选择项目'
    return
  }
  if (
    props.kind !== 'plan' &&
    (!normalizeLongId(form.applicantUserId) ||
      !normalizeLongId(form.applicantDeptId))
  ) {
    error.value = '请选择申请人和部门'
    return
  }
  if (
    props.kind === 'cost' &&
    (!decimal(form.amount, 2, true) ||
      !/^\d{4}-\d{2}-\d{2}$/.test(form.occurDate))
  ) {
    error.value = '填写正确的金额（最多两位小数）和发生日期'
    return
  }
  if (
    props.kind === 'plan' &&
    ((form.amount && !decimal(form.amount, 2)) ||
      (form.budget && !decimal(form.budget, 2)))
  ) {
    error.value = '金额和预算最多两位小数'
    return
  }
  if (
    props.kind === 'material' &&
    form.items.some(
      (item) =>
        !normalizeLongId(item.materialId) ||
        !decimal(item.qty, 4, true) ||
        (item.unitPrice && !decimal(item.unitPrice, 2)),
    )
  ) {
    error.value = '请选择物料，数量须大于零且最多四位小数，单价最多两位小数'
    return
  }
  if (props.kind === 'plan') {
    error.value = !form.planType ? '请选择计划类型' : isPurchasePlan(form.planType) ? purchaseItemsError(form.purchaseItems) : ''
    if (error.value) return
  }
  if (!customFields.value?.validate()) return
  if (props.kind === 'plan' && attachments.value?.valid === false) {
    error.value = '请等待附件上传完成并处理上传错误'
    return
  }
  if (mode.value === 'change') {
    try {
      await showConfirmDialog({
        title: '确认变更',
        message: '将保存为新版本并重新发起审批，是否继续？',
      })
    } catch {
      return
    }
  }
  saving.value = true
  try {
    const common = {
      projectId: props.kind === 'plan' && isPurchasePlan(form.planType) ? undefined : form.projectId,
      customData: form.customData,
      ...(mode.value !== 'create'
        ? { id: normalizeLongId(route.query.id) }
        : {}),
    }
    let payload: object
    if (props.kind === 'plan')
      payload = {
        ...common,
        planNo: form.planNo.trim(),
        sourceId: form.sourceId || undefined,
        planType: form.planType,
        purchaseItems: isPurchasePlan(form.planType) ? form.purchaseItems : [],
        supplier: form.supplier,
        amount: isPurchasePlan(form.planType) ? purchaseAmount(form.purchaseItems) : form.amount || undefined,
        budget: form.budget || undefined,
        content: form.content,
        reason: form.reason,
        remark: form.remark,
        attachmentUrls: form.attachmentUrls,
      }
    else {
      const identity = {
        applicantUserId: form.applicantUserId,
        applicantDeptId: form.applicantDeptId,
        planApprovalId: form.planApprovalId || undefined,
      }
      payload =
        props.kind === 'cost'
          ? {
              ...common,
              ...identity,
              aiRiskLevel: form.aiRiskLevel || undefined,
              applyNo: form.applyNo,
              costType: form.costType,
              amount: form.amount,
              occurDate: form.occurDate,
              description: form.description,
            }
          : {
              ...common,
              ...identity,
              requisitionNo: form.requisitionNo,
              reason: form.reason,
              items: form.items.map((item) => ({
                ...item,
                unitPrice: item.unitPrice || undefined,
              })),
            }
    }
    const result = await saveBusinessApplication(
      props.kind,
      mode.value,
      payload,
    )
    if (mode.value === 'update' ? result !== true : !normalizeLongId(result))
      throw new Error('保存未返回成功结果')
    showSuccessToast('已保存')
    await router.replace(definition.value.path)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败'
  } finally {
    saving.value = false
  }
}
watch(
  () => form.projectId,
  () => {
    if (ready.value) {
      form.planApprovalId = ''
      void loadPlans()
    }
  },
  // Run while load() is still hydrating (ready=false), not after it marks the form ready.
  { flush: 'sync' },
)
onMounted(load)
watch(() => [props.kind === 'plan' && isPurchasePlan(form.planType), purchaseAmount(form.purchaseItems)], () => {
  if (props.kind === 'plan' && isPurchasePlan(form.planType)) form.amount = purchaseAmount(form.purchaseItems)
}, { immediate: true })
</script>
