<template>
  <div class="process-template-page">
    <header class="process-template-hero">
      <div>
        <p>PROCESS TEMPLATE · 生产工序模板</p>
        <h1><Icon icon="ep:guide" />工序模板</h1>
        <span>维护可复用的生产工序与计划信息，项目工序可直接从模板生成。</span>
      </div>
      <el-button v-if="canCreate" type="primary" v-hasPermi="['project:process-template:create']" @click="openForm('create')">
        <Icon class="mr-5px" icon="ep:plus" />新建模板
      </el-button>
    </header>

    <ContentWrap class="process-template-card" :body-style="{ padding: '20px 22px' }">
      <div class="process-template-card-heading">
        <span>FILTERS</span>
        <h2>筛选工序模板</h2>
      </div>
      <el-form ref="queryFormRef" :inline="true" :model="queryParams" class="-mb-15px" label-width="88px">
        <el-form-item label="模板编码" prop="templateCode">
          <el-input v-model="queryParams.templateCode" class="!w-220px" clearable placeholder="请输入模板编码" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="模板名称" prop="templateName">
          <el-input v-model="queryParams.templateName" class="!w-220px" clearable placeholder="请输入模板名称" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="启用状态" prop="enabled">
          <el-select v-model="queryParams.enabled" class="!w-160px" clearable placeholder="全部状态">
            <el-option label="已启用" :value="true" />
            <el-option label="已停用" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="process-template-card" :body-style="{ padding: '0' }">
      <div v-if="errorMessage" class="process-template-error">
        <el-alert :closable="false" :title="errorMessage" show-icon type="error" />
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </div>
      <el-table v-loading="loading" :data="list" empty-text="暂无工序模板">
        <el-table-column label="模板编码" min-width="160" prop="templateCode" show-overflow-tooltip />
        <el-table-column label="模板名称" min-width="200" prop="templateName" />
        <el-table-column align="center" label="工序数量" width="110">
          <template #default="{ row }">{{ row.itemCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column align="center" label="状态" width="110">
          <template #default="{ row }"><el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '已启用' : '已停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="备注" min-width="220" prop="remark" show-overflow-tooltip />
        <el-table-column align="right" fixed="right" label="操作" width="190">
          <template #default="{ row }">
            <el-button v-if="canUpdate" link type="primary" v-hasPermi="['project:process-template:update']" @click="openForm('update', row.id)">编辑</el-button>
            <el-button v-if="canDelete" link type="danger" v-hasPermi="['project:process-template:delete']" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="process-template-pagination">
        <Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" />
      </div>
    </ContentWrap>

    <Dialog v-model="formVisible" :title="formMode === 'create' ? '新建工序模板' : '编辑工序模板'" width="min(1100px, calc(100vw - 32px))">
      <el-form ref="formRef" v-loading="formLoading" :model="formData" :rules="formRules" label-position="top">
        <div class="process-template-form-grid">
          <el-form-item label="模板编码" prop="templateCode">
            <el-input v-model="formData.templateCode" maxlength="64" placeholder="例如：STANDARD-ASSEMBLY" />
          </el-form-item>
          <el-form-item label="模板名称" prop="templateName">
            <el-input v-model="formData.templateName" maxlength="100" placeholder="例如：标准装配流程" />
          </el-form-item>
          <el-form-item label="启用状态" prop="enabled">
            <el-switch v-model="formData.enabled" active-text="启用" inactive-text="停用" />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model="formData.remark" maxlength="500" :rows="2" show-word-limit type="textarea" />
        </el-form-item>

        <section class="process-template-items">
          <header><div><h3>工序明细</h3><p>工费是整道总额，不乘产量；日期为具体计划日期，生成后冻结。</p></div><el-button plain type="primary" @click="addItem"><Icon class="mr-5px" icon="ep:plus" />新增工序</el-button></header>
          <div class="process-template-table-shell">
            <el-table :data="formData.items" empty-text="请新增工序">
              <el-table-column label="工序编码" min-width="150" show-overflow-tooltip><template #default="{ row }"><el-input v-model="row.processCode" maxlength="64" /></template></el-table-column>
              <el-table-column label="工序名称" min-width="170"><template #default="{ row }"><el-input v-model="row.processName" maxlength="100" /></template></el-table-column>
              <el-table-column label="初始总工费（元）" min-width="175"><template #default="{ row }"><el-input v-model="row.initialLaborAmount" inputmode="decimal" placeholder="整道费用，可为0" /></template></el-table-column>
              <el-table-column label="目标产出数量" min-width="160"><template #default="{ row }"><el-input v-model="row.targetQty" inputmode="decimal" placeholder="须大于0" /></template></el-table-column>
              <el-table-column label="计划开始日期" min-width="185"><template #default="{ row }"><el-date-picker v-model="row.planStartDate" type="date" value-format="YYYY-MM-DD" class="!w-full" /></template></el-table-column>
              <el-table-column label="计划结束日期" min-width="185"><template #default="{ row }"><el-date-picker v-model="row.planFinishDate" type="date" value-format="YYYY-MM-DD" class="!w-full" /></template></el-table-column>
              <el-table-column label="默认部门" min-width="170"><template #default="{ row }"><el-select v-model="row.defaultOwnerDeptId" clearable filterable placeholder="请选择部门"><el-option v-for="dept in deptOptions" :key="dept.id" :label="dept.name" :value="String(dept.id)" /></el-select></template></el-table-column>
              <el-table-column label="默认负责人" min-width="170"><template #default="{ row }"><el-select v-model="row.defaultOwnerUserId" clearable filterable placeholder="请选择负责人"><el-option v-for="user in userOptions" :key="user.id" :label="user.nickname || user.username" :value="String(user.id)" /></el-select></template></el-table-column>
              <el-table-column label="备注" min-width="160"><template #default="{ row }"><el-input v-model="row.remark" maxlength="200" /></template></el-table-column>
              <el-table-column align="center" fixed="right" label="操作" width="80"><template #default="{ $index }"><el-button link type="danger" @click="removeItem($index)">删除</el-button></template></el-table-column>
            </el-table>
          </div>
        </section>
        <el-alert v-if="formErrorMessage" :closable="false" class="mt-16px" :title="formErrorMessage" show-icon type="error" />
      </el-form>
      <template #footer><el-button :disabled="submitLoading" @click="formVisible = false">取消</el-button><el-button :loading="submitLoading" type="primary" @click="submitForm">保存模板</el-button></template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import { validateTemplatePlan } from './templatePlan'
import {
  ProjectProcessTemplateApi,
  type ProjectProcessTemplateItemVO,
  type ProjectProcessTemplatePageReqVO,
  type ProjectProcessTemplateSaveReqVO,
  type ProjectProcessTemplateVO
} from '@/api/project/processTemplate'
import * as DeptApi from '@/api/system/dept'
import * as UserApi from '@/api/system/user'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ProjectProcessTemplate' })

const message = useMessage()
const canCreate = computed(() => checkPermi(['project:process-template:create']))
const canUpdate = computed(() => checkPermi(['project:process-template:update']))
const canDelete = computed(() => checkPermi(['project:process-template:delete']))
const queryFormRef = ref<FormInstance>()
const loading = ref(false)
const errorMessage = ref('')
const list = ref<ProjectProcessTemplateVO[]>([])
const total = ref(0)
const queryParams = reactive<ProjectProcessTemplatePageReqVO>({ pageNo: 1, pageSize: 10 })

const getList = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectProcessTemplateApi.getProcessTemplatePage(queryParams)
    list.value = data.list
    total.value = data.total
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '工序模板加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); handleQuery() }

const createItem = (sortNo: number): ProjectProcessTemplateItemVO => ({ processCode: '', processName: '', sortNo, weightPercent: '0', initialLaborAmount: '', targetQty: '', planStartDate: '', planFinishDate: '' })
const createFormData = (): ProjectProcessTemplateSaveReqVO => ({ templateCode: '', templateName: '', enabled: true, remark: '', items: [createItem(1)] })
const formVisible = ref(false)
const formLoading = ref(false)
const submitLoading = ref(false)
const formErrorMessage = ref('')
const formMode = ref<'create' | 'update'>('create')
const formRef = ref<FormInstance>()
const formData = ref<ProjectProcessTemplateSaveReqVO>(createFormData())
const formRules = reactive<FormRules>({
  templateCode: [{ required: true, message: '请输入模板编码', trigger: 'blur' }],
  templateName: [{ required: true, message: '请输入模板名称', trigger: 'blur' }]
})
const deptOptions = ref<DeptApi.DeptVO[]>([])
const userOptions = ref<UserApi.UserVO[]>([])

const loadOwners = async () => {
  if (deptOptions.value.length && userOptions.value.length) return
  const [depts, users] = await Promise.all([DeptApi.getSimpleDeptList(), UserApi.getSimpleUserList()])
  deptOptions.value = depts
  userOptions.value = users
}
const openForm = async (mode: 'create' | 'update', id?: string) => {
  formMode.value = mode
  formData.value = createFormData()
  formErrorMessage.value = ''
  formVisible.value = true
  formRef.value?.clearValidate()
  void loadOwners()
  if (mode === 'update' && id) {
    formLoading.value = true
    try {
      const detail = await ProjectProcessTemplateApi.getProcessTemplate(id)
      formData.value = {
        id: detail.id,
        templateCode: detail.templateCode,
        templateName: detail.templateName,
        enabled: detail.enabled,
        remark: detail.remark,
        items: (detail.items || []).map((item) => ({
          ...item,
          defaultOwnerDeptId: item.defaultOwnerDeptId == null ? undefined : String(item.defaultOwnerDeptId),
          defaultOwnerUserId: item.defaultOwnerUserId == null ? undefined : String(item.defaultOwnerUserId),
          weightPercent: String(item.weightPercent),
          initialLaborAmount: item.initialLaborAmount == null ? '' : String(item.initialLaborAmount),
          targetQty: item.targetQty == null ? '' : String(item.targetQty)
        }))
      }
    } catch (error) {
      formErrorMessage.value = error instanceof Error ? error.message : '模板详情加载失败，请重试'
    } finally {
      formLoading.value = false
    }
  }
}
const addItem = () => formData.value.items.push(createItem(formData.value.items.length + 1))
const removeItem = (index: number) => formData.value.items.splice(index, 1)
const validateItems = () => {
  if (!formData.value.items.length) return '请至少新增一条工序'
  const invalid = formData.value.items.some((item) => !item.processCode.trim() || !item.processName.trim())
  if (invalid) return '请填写每条工序的编码和名称'
  for (const [index, item] of formData.value.items.entries()) {
    const error = validateTemplatePlan(item)
    if (error) return `工序模板第${index + 1}行：${error}`
  }
  return ''
}
const submitForm = async () => {
  if (submitLoading.value || !(await formRef.value?.validate().catch(() => false))) return
  const itemError = validateItems()
  if (itemError) { formErrorMessage.value = itemError; return }
  submitLoading.value = true
  formErrorMessage.value = ''
  try {
    const data: ProjectProcessTemplateSaveReqVO = {
      ...formData.value,
      items: formData.value.items.map((item, index) => ({ ...item, sortNo: index + 1, weightPercent: String(item.weightPercent ?? '0'), initialLaborAmount: item.initialLaborAmount == null ? '' : String(item.initialLaborAmount), targetQty: item.targetQty == null ? '' : String(item.targetQty) }))
    }
    if (formMode.value === 'create') await ProjectProcessTemplateApi.createProcessTemplate(data)
    else await ProjectProcessTemplateApi.updateProcessTemplate(data)
    message.success('工序模板已保存')
    formVisible.value = false
    await getList()
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '工序模板保存失败，请重试'
  } finally {
    submitLoading.value = false
  }
}
const handleDelete = async (row: ProjectProcessTemplateVO) => {
  try {
    const { value } = await message.prompt(`请输入删除“${row.templateName}”的原因`, '删除工序模板')
    const reason = value.trim()
    if (!reason) { message.warning('删除原因不能为空'); return }
    await ProjectProcessTemplateApi.deleteProcessTemplate(row.id, reason)
    message.success('工序模板已删除')
    await getList()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') message.error(error instanceof Error ? error.message : '删除失败，请重试')
  }
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.process-template-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; background: var(--ui-canvas); color: var(--ui-text); }
.process-template-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-navy-900); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.process-template-hero::after { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); content: ''; }
.process-template-hero p, .process-template-card-heading span { margin: 0 0 8px; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.process-template-hero h1 { display: flex; align-items: center; gap: 10px; margin: 0; color: var(--ui-navy-950); font-size: 30px; }
.process-template-hero span { display: block; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.process-template-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); box-shadow: var(--ui-shadow-card); }
.process-template-card-heading { margin-bottom: 18px; }
.process-template-card-heading h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.process-template-card + .process-template-card { margin-top: 16px; }
.process-template-error { display: flex; align-items: center; gap: 12px; padding: 16px; }
.process-template-error :deep(.el-alert) { flex: 1; }
.process-template-pagination { display: flex; justify-content: flex-end; padding: 14px 18px; border-top: 1px solid #edf1f6; }
.process-template-form-grid { display: grid; grid-template-columns: 1fr 1fr 160px; gap: 18px; }
.process-template-items { margin-top: 8px; padding: 18px; border: 1px solid #dbe5f0; border-radius: 14px; background: #f9fbfe; }
.process-template-items header { display: flex; align-items: center; justify-content: space-between; gap: 20px; margin-bottom: 14px; }
.process-template-items h3 { margin: 0; }
.process-template-items p { margin: 4px 0 0; color: #718096; }
.process-template-table-shell { overflow-x: auto; }
.process-template-table-shell :deep(.el-table) { min-width: 850px; }
.process-template-table-shell :deep(.el-input-number) { width: 100%; }
@media (max-width: 900px) { .process-template-page { padding: 0 0 24px; } .process-template-hero { align-items: flex-start; flex-direction: column; } .process-template-form-grid { grid-template-columns: 1fr; gap: 0; } }
</style>
