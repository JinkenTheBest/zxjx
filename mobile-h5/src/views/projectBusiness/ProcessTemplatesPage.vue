<template>
  <main class="project-business">
    <template v-if="!visible && !removeVisible">
      <van-nav-bar title="工序模板" left-arrow @click-left="goBack(router)" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">工序工作台</span>
            <h1>工序模板</h1>
          </div>
          <span class="project-status">业务管理</span>
        </div>
        <p>维护标准工序与责任分配，统一生产执行流程。</p>
      </header>
      <section class="business-card project-search-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">筛选条件</span>
            <h2>模板查询</h2>
          </div>
        </div>
        <van-search v-model="keyword" placeholder="模板名称" @search="search" />
        <van-button
          v-if="can('project:process-template:create')"
          block
          type="primary"
          @click="edit()"
        >
          新增模板
        </van-button>
      </section>
      <div class="business-list-heading">
        <h2>工序模板列表</h2>
        <span>共 {{ total }} 条</span>
      </div>
      <p v-if="error" class="business-error">
        {{ error }}
        <button @click="load">重试</button>
      </p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <template v-else>
        <article v-for="row in rows" :key="row.id" class="business-card">
          <div class="project-card-heading">
            <h2>{{ row.templateName }}</h2>
            <span class="project-status">{{ row.enabled ? '启用' : '停用' }}</span>
          </div>
          <p class="project-code">{{ row.templateCode }}</p>
          <dl class="business-record-facts">
            <div>
              <dt>工序数量</dt>
              <dd>{{ row.itemCount ?? '—' }} 道</dd>
            </div>
            <div>
              <dt>备注</dt>
              <dd>{{ row.remark || '—' }}</dd>
            </div>
          </dl>
          <div class="business-actions project-card-actions">
            <van-button size="small" @click="view(row.id)">详情</van-button>
            <van-button
              v-if="can('project:process-template:update')"
              size="small"
              @click="edit(row.id)"
            >
              编辑
            </van-button>
            <van-button
              v-if="can('project:process-template:delete')"
              size="small"
              type="danger"
              plain
              @click="openRemove(row.id)"
            >
              删除
            </van-button>
          </div>
        </article>
        <van-empty v-if="!rows.length && !error" description="暂无模板" />
        <van-pagination
          v-model="pageNo"
          class="business-pagination"
          :total-items="total"
          :items-per-page="10"
          @change="load"
        />
      </template>
    </template>
    <section v-if="visible" class="business-form-page mobile-business-form-page">
      <van-nav-bar
        :title="readonly ? '模板详情' : form.id ? '编辑模板' : '新增模板'"
        left-arrow
        left-text="返回列表"
        @click-left="visible = false"
      />
      <van-form class="business-form" @submit="save">
        <section class="business-form-card">
          <h2>模板信息</h2>
          <van-field
            v-model="form.templateCode"
            label="模板编码"
            :readonly="readonly"
            required
            :rules="required"
          />
          <van-field
            v-model="form.templateName"
            label="模板名称"
            :readonly="readonly"
            required
            :rules="required"
          />
          <van-field label="启用">
            <template #input><van-switch v-model="form.enabled" :disabled="readonly" /></template>
          </van-field>
          <van-field v-model="form.remark" label="备注" type="textarea" :readonly="readonly" />
        </section>
        <article v-for="(item, index) in form.items" :key="index" class="business-card">
          <h2>工序 {{ index + 1 }}</h2>
          <van-field
            v-model="item.processCode"
            label="工序编码"
            :readonly="readonly"
            required
            :rules="required"
          />
          <van-field
            v-model="item.processName"
            label="工序名称"
            :readonly="readonly"
            required
            :rules="required"
          />
          <van-field v-model="item.sortNo" label="排序" type="digit" :readonly="readonly" />
          <van-field
            v-model="item.weightPercent"
            label="权重(%)"
            type="number"
            :readonly="readonly"
            required
            :rules="[
              {
                validator: (v: string) => v !== '' && Number(v) >= 0 && Number(v) <= 100,
                message: '权重须在0至100之间'
              }
            ]"
          />
          <template v-if="!readonly">
            <OwnerSelectField v-model="item.defaultOwnerDeptId" kind="dept" label="默认部门" />
            <OwnerSelectField v-model="item.defaultOwnerUserId" kind="user" label="默认负责人" />
          </template>
          <template v-else>
            <OwnerSelectField
              v-if="item.defaultOwnerDeptId"
              :model-value="item.defaultOwnerDeptId"
              kind="dept"
              label="默认部门"
              disabled
            />
            <OwnerSelectField
              v-if="item.defaultOwnerUserId"
              :model-value="item.defaultOwnerUserId"
              kind="user"
              label="默认负责人"
              disabled
            />
          </template>
          <van-field v-model="item.remark" label="备注" :readonly="readonly" />
          <van-button
            v-if="!readonly"
            size="small"
            native-type="button"
            type="danger"
            plain
            @click="form.items.splice(index, 1)"
          >
            移除工序
          </van-button>
        </article>
        <van-button v-if="!readonly" block native-type="button" @click="addItem">
          添加工序
        </van-button>
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button v-if="!readonly" block type="primary" native-type="submit" :loading="saving">
          保存模板
        </van-button>
      </van-form>
    </section>
    <section v-if="removeVisible" class="business-form-page mobile-business-form-page">
      <van-nav-bar
        title="删除模板"
        left-arrow
        left-text="返回列表"
        @click-left="removeVisible = false"
      />
      <van-form class="business-form" @submit="submitRemove">
        <section class="business-form-card">
          <h2>删除说明</h2>
          <van-field
            v-model="reason"
            label="删除原因"
            type="textarea"
            required
            placeholder="请填写删除原因"
          />
        </section>
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button block type="primary" native-type="submit" :loading="saving">
          确认删除
        </van-button>
      </van-form>
    </section>
  </main>
</template>
<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { onMounted, ref, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import {
  ProjectProcessTemplateApi as api,
  type ProjectProcessTemplateVO,
  type ProjectProcessTemplateSaveReqVO
} from '@/api/mobileProjectBusiness'
import { hasStoredPermission as can } from '@/utils/permissions'
import OwnerSelectField from './components/OwnerSelectField.vue'
import './business.css'
const router = useRouter(),
  rows = ref<ProjectProcessTemplateVO[]>([]),
  total = ref(0),
  pageNo = ref(1),
  keyword = ref(''),
  loading = ref(false),
  error = ref(''),
  visible = ref(false),
  readonly = ref(false),
  saving = ref(false),
  formError = ref(''),
  removeVisible = ref(false),
  removeId = ref(''),
  reason = ref('')
const blank = (): ProjectProcessTemplateSaveReqVO => ({
    templateCode: '',
    templateName: '',
    enabled: true,
    items: []
  }),
  form = ref(blank()),
  required = [{ required: true, message: '请填写此项' }]
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.getProcessTemplatePage({
      pageNo: pageNo.value,
      pageSize: 10,
      templateName: keyword.value || undefined
    })
    rows.value = data.list
    total.value = data.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  pageNo.value = 1
  void load()
}
async function open(id?: string) {
  formError.value = ''
  try {
    form.value = blank()
    if (id) {
      const d = await api.getProcessTemplate(id)
      form.value = {
        ...d,
        items: (d.items || []).map((i) => ({
          ...i,
          weightPercent: String(i.weightPercent),
          defaultOwnerDeptId: i.defaultOwnerDeptId ? String(i.defaultOwnerDeptId) : undefined,
          defaultOwnerUserId: i.defaultOwnerUserId ? String(i.defaultOwnerUserId) : undefined
        }))
      }
    }
    visible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '读取失败'
  }
}
function edit(id?: string) {
  if (!can(id ? 'project:process-template:update' : 'project:process-template:create')) return
  readonly.value = false
  void open(id)
}
function view(id: string) {
  readonly.value = true
  void open(id)
}
function addItem() {
  form.value.items.push({
    processCode: '',
    processName: '',
    sortNo: form.value.items.length + 1,
    weightPercent: '0'
  })
}
async function save() {
  if (
    saving.value ||
    readonly.value ||
    !can(form.value.id ? 'project:process-template:update' : 'project:process-template:create')
  )
    return
  if (!form.value.items.length) {
    formError.value = '请至少添加一道工序'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const data = {
      ...form.value,
      items: form.value.items.map((i, n) => ({
        ...i,
        sortNo: Number(i.sortNo) || n + 1,
        defaultOwnerDeptId: i.defaultOwnerDeptId || undefined,
        defaultOwnerUserId: i.defaultOwnerUserId || undefined
      }))
    }
    if (data.id) await api.updateProcessTemplate(data)
    else await api.createProcessTemplate(data)
    showSuccessToast('模板已保存')
    visible.value = false
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}
async function submitRemove() {
  if (saving.value || !reason.value.trim()) {
    if (!reason.value.trim()) formError.value = '请填写删除原因'
    return
  }
  try {
    await showConfirmDialog({ title: '删除模板', message: '确认删除当前模板？' })
  } catch {
    return
  }
  if (await beforeRemove('confirm')) removeVisible.value = false
}
async function beforeRemove(action: string) {
  if (action !== 'confirm') return true
  if (saving.value || !can('project:process-template:delete')) return false
  if (!reason.value.trim()) {
    formError.value = '请填写删除原因'
    return false
  }
  saving.value = true
  try {
    await api.deleteProcessTemplate(removeId.value, reason.value.trim())
    showSuccessToast('模板已删除')
    await load()
    return true
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '删除失败'
    return false
  } finally {
    saving.value = false
  }
}
function openRemove(id: string) {
  removeId.value = id
  reason.value = ''
  formError.value = ''
  removeVisible.value = true
}
let listScrollTop = 0
watch(
  () => visible.value || removeVisible.value,
  async (showForm) => {
    if (showForm) listScrollTop = window.scrollY
    await nextTick()
    window.scrollTo({ top: showForm ? 0 : listScrollTop, behavior: 'instant' })
  }
)
onMounted(load)
</script>
