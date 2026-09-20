<template>
  <main
    class="warehouse-page"
    :class="{
      'warehouse-page-with-actions': formVisible || !!deleteTarget,
      'mobile-business-form-page': formVisible || !!deleteTarget || detailVisible
    }"
    :data-business-form-active="formVisible || !!deleteTarget || undefined"
  >
    <van-nav-bar
      :title="
        detailVisible ? '物料详情' : deleteTarget ? '删除物料' : formVisible ? (form.id ? '编辑物料' : '新增物料') : '项目物料'
      "
      left-arrow
      @click-left="detailVisible ? closeDetail() : deleteTarget ? closeDelete() : formVisible ? closeForm() : goBack(router)"
    />
    <div v-show="!formVisible && !deleteTarget && !detailVisible" class="warehouse-content">
      <section class="warehouse-overview">
        <p class="warehouse-eyebrow">物料管理</p>
        <h1>项目物料</h1>
        <p class="warehouse-supporting">管理物料档案，核对库存边界与计价信息。</p>
        <StatusCountCards
          :states="statusStates"
          :request="statusRequest"
          :refresh-key="statusRefreshKey"
        />
      </section>
      <section class="warehouse-card warehouse-filter">
        <div class="warehouse-section-heading">
          <span class="warehouse-eyebrow">业务筛选</span>
          <h2>筛选条件</h2>
        </div>
        <van-field v-model="query.materialName" label="物料名称" clearable />
        <van-field v-model="query.materialCode" label="物料编码" clearable />
        <van-field v-model="query.specModel" label="规格型号" clearable />
        <label>
          状态
          <select v-model="query.status">
            <option value="">全部</option>
            <option value="0">启用</option>
            <option value="1">停用</option>
          </select>
        </label>
        <label>
          预警等级
          <select v-model="query.warningLevel">
            <option value="">全部</option>
            <option value="high">高</option>
            <option value="medium">中</option>
            <option value="low">低</option>
          </select>
        </label>
        <div class="warehouse-actions">
          <van-button type="primary" :loading="loading" @click="load(1)">查询</van-button>
          <van-button @click="reset">重置</van-button>
          <van-button v-if="can('create')" plain type="primary" @click="openForm()">
            新增物料
          </van-button>
        </div>
      </section>
      <p v-if="error" class="warehouse-error" role="alert">{{ error }}</p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <van-empty v-else-if="!rows.length && !error" description="暂无物料" />
      <article v-for="row in rows" :key="row.id" class="warehouse-card">
        <div class="warehouse-record-heading">
          <div>
            <span class="warehouse-eyebrow">物料档案</span>
            <h3>{{ row.materialName }}</h3>
          </div>
          <span class="warehouse-status">{{ row.status === 0 ? '启用' : '停用' }}</span>
        </div>
        <p class="warehouse-meta">
          物料编码：{{ row.materialCode }}
          <br />
          规格型号：{{ row.specModel || '未填写规格' }}
        </p>
        <div class="warehouse-grid">
          <div>
            <span>当前库存</span>
            <strong>{{ formatDisplayNumber(row.currentStock ?? '—') }} {{ row.unit }}</strong>
          </div>
          <div>
            <span>可用库存</span>
            <strong>{{ formatDisplayNumber(row.availableStock ?? '—') }} {{ row.unit }}</strong>
          </div>
        </div>
        <div class="warehouse-actions">
          <van-button size="small" @click="openDetail(row)">详情</van-button>
          <van-button v-if="can('update')" size="small" @click="openForm(row)">编辑</van-button>
          <van-button
            v-if="can('delete')"
            size="small"
            type="danger"
            plain
            @click="openDelete(row)"
          >
            删除
          </van-button>
        </div>
      </article>
      <van-pagination
        v-if="total"
        v-model="page"
        :total-items="total"
        :items-per-page="10"
        mode="simple"
        @change="load"
      />
    </div>
    <section v-if="detailVisible" class="warehouse-content warehouse-detail">
      <p v-if="detailError" class="warehouse-error" role="alert">{{ detailError }}</p>
      <van-loading v-if="detailLoading" vertical>加载物料详情</van-loading>
      <template v-if="detail">
        <header class="warehouse-overview">
          <div class="warehouse-record-heading">
            <div><p class="warehouse-eyebrow">物料档案</p><h1>{{ detail.materialName }}</h1></div>
            <span class="warehouse-status">{{ detail.status === 0 ? '启用' : '停用' }}</span>
          </div>
          <p class="warehouse-supporting">{{ detail.materialCode }}</p>
        </header>
        <section class="warehouse-card">
          <h2>基础信息</h2>
          <van-cell v-for="field in displayFields.slice(0, 4)" :key="field.key" :title="field.label" :value="String(detail[field.key] ?? '—')" />
          <van-cell title="状态" :value="detail.status === 0 ? '启用' : '停用'" />
        </section>
        <section class="warehouse-card">
          <h2>库存与计价</h2>
          <div class="warehouse-grid">
            <div v-for="field in decimalFields" :key="field.key"><span>{{ field.label }}</span><strong>{{ formatDisplayNumber(detail[field.key]) }}</strong></div>
          </div>
        </section>
        <section class="warehouse-card"><CustomFieldsEditor :model-value="detail.customData" readonly /></section>
      </template>
    </section>
    <section v-if="formVisible" class="warehouse-content warehouse-material-editor">
      <header class="warehouse-overview">
        <p class="warehouse-eyebrow">物料档案</p>
        <h1>{{ form.id ? '编辑物料' : '新增物料' }}</h1>
        <p class="warehouse-supporting">按顺序填写基础信息、库存与计价，保存前核对必填项。</p>
      </header>
      <van-form ref="materialForm" class="warehouse-material-form" @submit="save">
        <p v-if="formError" class="warehouse-error">{{ formError }}</p>
        <van-loading v-if="detailLoading" />
        <template v-if="!detailLoading && formReady">
          <section class="warehouse-form-section">
            <h3>基础信息</h3>
            <van-field
              v-model="form.materialCode"
              label="物料编码"
              required
              maxlength="64"
              :rules="[{ required: true, message: '请填写编码' }]"
            />
            <van-field
              v-model="form.materialName"
              label="物料名称"
              required
              maxlength="200"
              :rules="[{ required: true, message: '请填写名称' }]"
            />
            <van-field v-model="form.specModel" label="规格型号" maxlength="200" />
            <van-field
              v-model="form.unit"
              label="计量单位"
              required
              maxlength="32"
              :rules="[{ required: true, message: '请填写单位' }]"
            />
          </section>
          <section class="warehouse-form-section">
            <h3>库存与计价</h3>
            <van-field
              v-for="field in decimalFields"
              :key="field.key"
              v-model="form[field.key]"
              :label="field.label"
              type="number"
            />
            <van-field label="预警等级">
              <template #input>
                <select v-model="form.warningLevel">
                  <option value="">未设置</option>
                  <option value="high">高</option>
                  <option value="medium">中</option>
                  <option value="low">低</option>
                </select>
              </template>
            </van-field>
            <van-field label="档案状态">
              <template #input>
                <van-switch v-model="form.status" :active-value="0" :inactive-value="1" size="22" />
                <span>{{ form.status === 0 ? '启用' : '停用' }}</span>
              </template>
            </van-field>
          </section>
          <section class="warehouse-card">
            <h3>补充字段</h3>
            <CustomFieldsEditor v-model="form.customData" v-model:valid="customValid" />
          </section>
        </template>
      </van-form>
      <footer v-if="formReady && !detailLoading" class="warehouse-fixed-actions">
        <van-button :disabled="saving" @click="closeForm">取消</van-button>
        <van-button type="primary" :loading="saving" @click="materialForm?.submit()">
          保存物料
        </van-button>
      </footer>
    </section>
    <section v-if="deleteTarget" class="warehouse-content">
      <header class="warehouse-overview">
        <p class="warehouse-eyebrow">档案维护</p>
        <h1>删除物料</h1>
        <p class="warehouse-supporting">核对物料并填写原因，提交后再次确认。</p>
      </header>
      <section class="warehouse-card">
        <h3>{{ deleteTarget.materialName }}</h3>
        <p class="warehouse-meta">{{ deleteTarget.materialCode }}</p>
      </section>
      <section class="warehouse-form-section">
        <h3>删除原因</h3>
        <van-field
          v-model="deleteReason"
          label="删除原因"
          type="textarea"
          required
          placeholder="请说明删除原因"
          :disabled="deleting"
        />
      </section>
      <footer class="warehouse-fixed-actions">
        <van-button :disabled="deleting" @click="closeDelete">取消</van-button>
        <van-button type="danger" :loading="deleting" @click="requestDelete">删除物料</van-button>
      </footer>
    </section>
    <van-dialog
      v-model:show="deleteConfirmVisible"
      title="确认删除物料"
      show-cancel-button
      :before-close="beforeDeleteClose"
      :message="`确认删除物料 ${deleteTarget?.materialName || ''}？`"
    />
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showFailToast, type FormInstance } from 'vant'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import {
  materialPage,
  materialGet,
  materialCreate,
  materialUpdate,
  materialDelete,
  type Material
} from '@/api/mobileWarehouse'
import { normalizeLongId } from '@/api/mobileReport'
import { hasStoredPermission } from '@/utils/permissions'
import StatusCountCards from '@/components/StatusCountCards.vue'
import './warehouse.css'
const materialForm = ref<FormInstance>()
const router = useRouter()
const can = (action: string) => hasStoredPermission(`project:material:${action}`)
const query = reactive({
  materialName: '',
  materialCode: '',
  specModel: '',
  status: '',
  warningLevel: ''
})
const rows = ref<Material[]>([]),
  page = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref('')
let listSequence = 0
const statusStates = [
  { value: '0', label: '启用' },
  { value: '1', label: '停用' }
]
const statusParams = ref<Record<string, unknown>>({})
const statusRefreshKey = ref(0)
const statusRequest = computed(() => ({
  url: '/project/material/page',
  params: statusParams.value
}))
const load = async (target = page.value) => {
  const { status: _status, ...nonStatusFilters } = query
  const sequence = ++listSequence
  loading.value = true
  error.value = ''
  try {
    const result = await materialPage({
      ...query,
      status: query.status === '' ? undefined : Number(query.status),
      pageNo: target,
      pageSize: 10
    })
    if (sequence !== listSequence) return
    rows.value = result.list || []
    total.value = result.total
    page.value = target
    statusParams.value = { ...nonStatusFilters }
  } catch (e) {
    if (sequence === listSequence)
      error.value = e instanceof Error ? e.message : '物料加载失败，请重试'
  } finally {
    if (sequence === listSequence) loading.value = false
  }
}
const reset = () => {
  Object.assign(query, {
    materialName: '',
    materialCode: '',
    specModel: '',
    status: '',
    warningLevel: ''
  })
  void load(1)
}
const decimalFields = [
  { key: 'safeStock', label: '安全库存' },
  { key: 'maxStock', label: '最大库存' },
  { key: 'currentStock', label: '当前库存' },
  { key: 'availableStock', label: '可用库存' },
  { key: 'referencePrice', label: '参考单价' }
] as const
const displayFields = [
  { key: 'materialCode', label: '物料编码' },
  { key: 'materialName', label: '物料名称' },
  { key: 'specModel', label: '规格型号' },
  { key: 'unit', label: '单位' },
  ...decimalFields
] as const
const detail = ref<Material>(),
  detailVisible = ref(false),
  detailLoading = ref(false),
  detailError = ref('')
let detailListScroll = 0
let detailSequence = 0
const closeDetail = async () => {
  detailSequence += 1
  detailLoading.value = false
  detailVisible.value = false
  await nextTick()
  window.scrollTo({ top: detailListScroll })
}
const openDetail = async (row: Material) => {
  const currentDetail = ++detailSequence
  detailListScroll = window.scrollY
  detailVisible.value = true
  detail.value = undefined
  detailError.value = ''
  detailLoading.value = true
  await nextTick()
  window.scrollTo({ top: 0 })
  try {
    const result = await materialGet(String(row.id))
    if (currentDetail === detailSequence) detail.value = result
  } catch (e) {
    if (currentDetail === detailSequence) detailError.value = e instanceof Error ? e.message : '详情加载失败，请关闭后重试'
  } finally {
    if (currentDetail === detailSequence) detailLoading.value = false
  }
}
const emptyForm = (): Material => ({
  materialCode: '',
  materialName: '',
  specModel: '',
  unit: '',
  status: 0,
  safeStock: '0',
  maxStock: '0',
  currentStock: '0',
  availableStock: '0',
  referencePrice: '0',
  warningLevel: '',
  customData: {}
})
const form = ref<Material>(emptyForm()),
  formVisible = ref(false),
  formReady = ref(true),
  formError = ref(''),
  saving = ref(false),
  customValid = ref(true)
let materialListScroll = 0
const closeForm = async () => {
  if (saving.value) return
  formVisible.value = false
  await nextTick()
  window.scrollTo({ top: materialListScroll })
}
const openForm = async (row?: Material) => {
  if (saving.value) return
  materialListScroll = window.scrollY
  form.value = emptyForm()
  formError.value = ''
  formReady.value = !row
  formVisible.value = true
  await nextTick()
  window.scrollTo({ top: 0 })
  if (!row) return
  detailLoading.value = true
  try {
    const data = await materialGet(String(row.id))
    if (!normalizeLongId(data.id)) throw new Error('物料详情编号无效，请重新加载')
    form.value = {
      ...data,
      id: normalizeLongId(data.id) || undefined,
      customData: data.customData || {}
    }
    for (const field of decimalFields) form.value[field.key] = String(data[field.key] ?? '')
    formReady.value = true
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '详情加载失败，请关闭后重试'
  } finally {
    detailLoading.value = false
  }
}
const save = async () => {
  if (saving.value || !formReady.value) return
  formError.value = ''
  try {
    if (!can(form.value.id ? 'update' : 'create')) throw new Error('没有保存权限')
    if (!customValid.value) throw new Error('请修正补充字段')
    for (const field of decimalFields) {
      const value = String(form.value[field.key] ?? '').trim()
      const scale = field.key === 'referencePrice' ? 2 : 4
      if (value && !new RegExp(`^-?\\d{1,${18 - scale}}(\\.\\d{1,${scale}})?$`).test(value))
        throw new Error(`${field.label}格式不正确，最多${18 - scale}位整数和${scale}位小数`)
      form.value[field.key] = value || undefined
    }
    saving.value = true
    if (form.value.id) {
      if ((await materialUpdate(form.value)) !== true) throw new Error('更新未成功')
    } else {
      if (!normalizeLongId(await materialCreate(form.value))) throw new Error('新增未返回有效编号')
    }
    formVisible.value = false
    showSuccessToast('物料已保存')
    statusRefreshKey.value += 1
    await load()
    await nextTick()
    window.scrollTo({ top: materialListScroll })
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '保存失败，请重试'
  } finally {
    saving.value = false
  }
}
const deleteTarget = ref<Material>(),
  deleteReason = ref(''),
  deleteConfirmVisible = ref(false),
  deleting = ref(false)
const openDelete = async (row: Material) => {
  materialListScroll = window.scrollY
  deleteTarget.value = row
  deleteReason.value = ''
  await nextTick()
  window.scrollTo({ top: 0 })
}
const closeDelete = async () => {
  if (deleting.value) return
  deleteTarget.value = undefined
  await nextTick()
  window.scrollTo({ top: materialListScroll })
}
const requestDelete = () => {
  if (!deleteReason.value.trim()) {
    showFailToast('请填写删除原因')
    return
  }
  deleteConfirmVisible.value = true
}
const beforeDeleteClose = async (action: string) => {
  if (deleting.value) return false
  if (action !== 'confirm') return true
  if (!deleteReason.value.trim()) {
    showFailToast('请填写删除原因')
    return false
  }
  if (!deleteTarget.value || !can('delete')) return false
  deleting.value = true
  try {
    if ((await materialDelete(String(deleteTarget.value.id), deleteReason.value.trim())) !== true)
      throw new Error('删除未成功')
    deleteTarget.value = undefined
    showSuccessToast('物料已删除')
    statusRefreshKey.value += 1
    await load()
    return true
  } catch (e) {
    showFailToast(e instanceof Error ? e.message : '删除失败')
    return false
  } finally {
    deleting.value = false
  }
}
onMounted(() => void load())
</script>
