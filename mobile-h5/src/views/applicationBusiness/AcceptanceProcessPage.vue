<template>
  <main class="application-business application-business-form">
    <van-nav-bar
      fixed
      title="处理验收"
      left-arrow
      @click-left="goBack(router)"
    />
    <header class="business-heading"><div><span class="business-eyebrow">质量验收</span><h1>处理验收</h1><p>记录验收数量、检验说明与附件。</p></div></header>
    <p v-if="error" class="business-error" role="alert">{{ error }}</p>
    <van-loading v-if="loading" vertical>读取验收申请</van-loading>
    <van-form v-else-if="application" @submit="save">
      <section class="business-card">
        <h2>{{ application.acceptanceNo }}</h2>
        <p>{{ application.projectName }}</p>
        <p>申请批次 {{ formatDisplayNumber(application.batchQty) }}</p>
      </section>
      <section class="business-card">
        <h2>验收数量</h2>
        <van-field
          v-model="form.batchQty"
          readonly
          required
          label="实际验收数量"
          inputmode="decimal"
        />
        <van-cell title="整单返修"
          ><template #right-icon
            ><van-switch v-model="form.fullRework" size="22" /></template
        ></van-cell>
        <van-field
          v-model="form.qualifiedQty"
          :disabled="form.fullRework"
          required
          label="合格数量"
          inputmode="decimal"
        />
        <van-field
          v-model="form.unqualifiedQty"
          :disabled="form.fullRework"
          required
          label="不合格数量"
          inputmode="decimal"
        />
      </section>
      <section class="business-card">
        <h2>检验说明</h2>
        <van-field
          v-model="form.problemDesc"
          label="问题描述"
          type="textarea"
          autosize
        />
        <van-field
          v-model="form.reworkRequirement"
          label="返修要求"
          type="textarea"
          autosize
        />
        <van-field
          v-model="form.remark"
          label="备注"
          type="textarea"
          autosize
        />
      </section>
      <section class="business-card">
        <h2>附件与扩展信息</h2>
        <FileUploadField
          ref="attachments"
          v-model="form.attachmentUrls"
          label="验收附件"
          :upload="uploadAcceptanceAttachment"
        /><CustomFieldsEditor ref="customFields" v-model="form.customData" />
      </section>
      <footer class="business-fixed-actions">
        <van-button
          native-type="button"
          :disabled="saving"
          @click="goBack(router)"
          >取消</van-button
        ><van-button
          block
          type="primary"
          native-type="submit"
          :loading="saving"
          :disabled="saving"
          >确认验收结果</van-button
        >
      </footer> </van-form
    ><van-button v-else-if="!loading" block @click="load">重新加载</van-button>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import FileUploadField from '@/components/FileUploadField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import {
  getBusinessAcceptanceApplication,
  processBusinessAcceptanceApplication,
} from '@/api/mobileApplicationBusiness'
import {
  uploadAcceptanceAttachment,
  type AcceptanceApplication,
} from '@/api/mobileAcceptance'
import { normalizeLongId } from '@/api/mobileReport'
import { hasStoredPermission } from '@/utils/permissions'
import './applicationBusiness.css'
const route = useRoute(),
  router = useRouter()
const loading = ref(false),
  saving = ref(false),
  error = ref(''),
  application = ref<AcceptanceApplication>()
const form = reactive({
  batchQty: '',
  qualifiedQty: '0',
  unqualifiedQty: '0',
  fullRework: false,
  problemDesc: '',
  reworkRequirement: '',
  remark: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>,
})
const attachments = ref<InstanceType<typeof FileUploadField>>(),
  customFields = ref<InstanceType<typeof CustomFieldsEditor>>()
async function load() {
  loading.value = true
  error.value = ''
  application.value = undefined
  try {
    if (!hasStoredPermission('project:acceptance-application:process'))
      throw new Error('没有验收处理权限')
    const id = normalizeLongId(route.query.id)
    if (!id) throw new Error('请从验收申请列表选择记录')
    const detail = await getBusinessAcceptanceApplication(id)
    if (!['submitted', 'processing'].includes(detail.status))
      throw new Error('该申请当前不允许处理，请返回列表刷新')
    application.value = detail
    form.batchQty = String(detail.batchQty)
    form.qualifiedQty = String(detail.qualifiedQty || '0')
    form.unqualifiedQty = String(detail.unqualifiedQty || '0')
    form.fullRework = Boolean(detail.fullRework)
    form.problemDesc = detail.problemDesc || ''
    form.remark = detail.remark || ''
    form.attachmentUrls = [...(detail.attachmentUrls || [])]
    form.customData = { ...detail.customData }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '读取失败'
  } finally {
    loading.value = false
  }
}
// Quantities stay exact at four decimal places, including values beyond Number's integer precision.
function scaled(value: string): bigint | undefined {
  if (!/^\d+(?:\.\d{1,4})?$/.test(value)) return undefined
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole) * 10000n + BigInt(fraction.padEnd(4, '0'))
}
watch(
  () => [form.fullRework, form.batchQty],
  () => {
    if (form.fullRework) {
      form.qualifiedQty = '0'
      form.unqualifiedQty = form.batchQty
    }
  },
)
async function save() {
  if (
    saving.value ||
    !application.value ||
    !hasStoredPermission('project:acceptance-application:process')
  )
    return
  error.value = ''
  const batch = scaled(form.batchQty),
    qualified = scaled(form.qualifiedQty),
    unqualified = scaled(form.unqualifiedQty)
  if (
    batch === undefined ||
    batch <= 0n ||
    qualified === undefined ||
    unqualified === undefined ||
    qualified + unqualified !== batch
  ) {
    error.value =
      '数量最多四位小数；批次须大于零，合格与不合格数量之和须等于批次数量'
    return
  }
  if (
    unqualified > 0n &&
    (!form.problemDesc.trim() || !form.reworkRequirement.trim())
  ) {
    error.value = '存在不合格数量时，必须填写问题描述和返修要求'
    return
  }
  if (!customFields.value?.validate()) return
  if (attachments.value?.valid === false) {
    error.value = '请等待附件上传完成并处理上传错误'
    return
  }
  try {
    await showConfirmDialog({
      title: '确认验收',
      message: '验收结果将生成验收记录，有不合格数量时进入返工流程。确认提交？',
    })
  } catch {
    return
  }
  saving.value = true
  try {
    if (
      (await processBusinessAcceptanceApplication({
        id: application.value.id,
        ...form,
      })) !== true
    )
      throw new Error('验收未成功')
    showSuccessToast('验收已处理')
    await router.replace('/business/acceptance-applications')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '验收处理失败'
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
