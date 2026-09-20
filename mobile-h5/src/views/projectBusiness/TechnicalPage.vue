<template>
  <main class="project-business">
    <template v-if="!visible">
      <van-nav-bar title="技术准备" left-arrow @click-left="goBack(router)" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">技术工作台</span>
            <h1>技术准备</h1>
          </div>
          <span class="project-status">业务管理</span>
        </div>
        <p>图纸与技术要求集中管理，上传并保存后立即生效，可随时编辑。</p>
      </header>
      <section class="business-card project-search-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">筛选条件</span>
            <h2>准备单查询</h2>
          </div>
        </div>
        <van-search v-model="prepareNo" placeholder="技术准备单号" @search="search" />
        <ProjectSelectField v-model="projectId" @change="search" />
        <van-button
          v-if="can('project:technical-prepare:create')"
          block
          type="primary"
          @click="edit()"
        >
          新增技术准备
        </van-button>
      </section>
      <div class="business-list-heading">
        <h2>技术准备记录</h2>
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
            <h2>{{ row.projectName || '项目名称暂缺' }}</h2>
          </div>
          <p class="project-code">{{ row.prepareNo }}</p>
          <dl class="business-record-facts">
            <div>
              <dt>技术负责人</dt>
              <dd>{{ row.technicalOwnerUserName || '未分配' }}</dd>
            </div>
          </dl>
          <div class="business-actions project-card-actions">
            <van-button size="small" @click="view(row.id)">详情</van-button>
            <van-button v-if="can('project:technical-prepare:update')" size="small" @click="edit(row.id)">编辑</van-button>
          </div>
        </article>
        <van-empty v-if="!rows.length && !error" description="暂无技术准备" />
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
        :title="readonly ? '技术准备详情' : form.id ? '编辑技术准备' : '新增技术准备'"
        left-arrow
        left-text="返回列表"
        @click-left="visible = false"
      />
      <van-form class="business-form" @submit="save">
        <section class="business-form-card">
          <h2>准备单信息</h2>
          <van-field
            v-model="form.prepareNo"
            label="准备单号"
            :readonly="readonly"
            maxlength="64"
            required
            :rules="required"
          />
          <ProjectSelectField v-model="form.projectId" :disabled="readonly || !!form.id" :load-disabled-project-ids="!form.id && !readonly ? api.getUploadedProjectIds : undefined" disabled-option-text="已上传" required />
          <OwnerSelectField
            v-model="form.technicalOwnerUserId"
            kind="user"
            label="技术负责人"
            :disabled="readonly"
          />
        </section>
        <TechnicalFiles
          v-model="form.drawingFiles"
          :readonly="readonly"
          @uploading="uploading = $event"
        />
        <section class="business-form-card">
          <h2>技术与安全要求</h2>
          <van-field
            v-model="form.drawingDescription"
            label="图纸说明"
            type="textarea"
            autosize
            maxlength="500"
            :readonly="readonly"
          />
          <van-field
            v-model="form.processRequirement"
            label="工艺要求"
            type="textarea"
            autosize
            maxlength="2000"
            :readonly="readonly"
          />
          <van-field
            v-model="form.technicalRequirement"
            label="技术要求"
            type="textarea"
            autosize
            maxlength="2000"
            :readonly="readonly"
          />
          <van-field
            v-model="form.safetyRequirement"
            label="安全要求"
            type="textarea"
            autosize
            maxlength="2000"
            :readonly="readonly"
          />
        </section>
        <section v-if="!readonly" class="business-form-card">
          <CustomFieldsEditor v-model="form.customData" />
        </section>
        <section v-else class="business-detail">
          <dl>
            <template v-for="(value, key) in form.customData" :key="key">
              <dt>{{ key }}</dt>
              <dd>{{ value }}</dd>
            </template>
          </dl>
        </section>
        <section class="business-form-card">
          <h2>补充说明</h2>
          <van-field
            v-model="form.remark"
            label="备注"
            type="textarea"
            autosize
            maxlength="500"
            :readonly="readonly"
          />
        </section>
        <TechnicalFiles
          v-if="form.id"
          :biz-id="form.id"
          attachments
          :readonly="readonly"
          @uploading="uploading = $event"
        />
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button
          v-if="!readonly"
          block
          type="primary"
          native-type="submit"
          :disabled="uploading"
          :loading="saving"
        >
          保存技术准备
        </van-button>
      </van-form>
    </section>
  </main>
</template>
<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { onMounted, ref, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import {
  ProjectTechnicalPrepareApi as api,
  getTechnicalDrawings,
  type ProjectTechnicalPrepareVO,
  type ProjectTechnicalPrepareSaveReqVO
} from '@/api/mobileProjectBusiness'
import { hasStoredPermission as can } from '@/utils/permissions'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import OwnerSelectField from './components/OwnerSelectField.vue'
import CustomFieldsEditor from './components/CustomFieldsEditor.vue'
import TechnicalFiles from './components/TechnicalFiles.vue'
import './business.css'
const appliedQuery = ref<{ prepareNo?: string; projectId?: string }>({})
const router = useRouter(),
  rows = ref<ProjectTechnicalPrepareVO[]>([]),
  prepareNo = ref(''),
  projectId = ref(''),
  pageNo = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref(''),
  visible = ref(false),
  readonly = ref(false),
  saving = ref(false),
  uploading = ref(false),
  formError = ref('')
const required = [{ required: true, message: '请填写此项' }]
type TechnicalPrepareForm = Omit<ProjectTechnicalPrepareSaveReqVO, 'technicalOwnerUserId'> & { technicalOwnerUserId?: string }
const blank = (): TechnicalPrepareForm => ({
    prepareNo: '',
    projectId: '',
    drawingFiles: [],
    customData: {}
  }),
  form = ref(blank())
async function load() {
  await queryList(appliedQuery.value)
}
async function queryList(filters: typeof appliedQuery.value) {
  const query = { ...filters }
  loading.value = true
  error.value = ''
  try {
    const data = await api.getTechnicalPreparePage({ ...query, pageNo: pageNo.value, pageSize: 10 })
    rows.value = data.list
    total.value = data.total
    appliedQuery.value = query
  } catch (e) {
    error.value = e instanceof Error ? e.message : '列表加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  pageNo.value = 1
  void queryList({
    prepareNo: prepareNo.value || undefined,
    projectId: projectId.value || undefined
  })
}
async function open(id?: string) {
  formError.value = ''
  try {
    if (id) {
      const d = await api.getTechnicalPrepare(id)
      form.value = {
        ...d,
        projectId: String(d.projectId),
        technicalOwnerUserId: d.technicalOwnerUserId ? String(d.technicalOwnerUserId) : undefined,
        drawingFiles: getTechnicalDrawings(d),
        customData: d.customData || {}
      }
    } else {
      form.value = blank()
    }
    visible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '读取失败'
  }
}
function edit(id?: string) {
  if (!can(id ? 'project:technical-prepare:update' : 'project:technical-prepare:create')) return
  readonly.value = false
  void open(id)
}
function view(id: string) {
  readonly.value = true
  void open(id)
}
async function save() {
  if (
    saving.value ||
    uploading.value ||
    readonly.value ||
    !can(form.value.id ? 'project:technical-prepare:update' : 'project:technical-prepare:create')
  )
    return
  if (!form.value.projectId) {
    formError.value = '请选择项目'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const data = {
      ...form.value,
      technicalOwnerUserId: form.value.technicalOwnerUserId || null,
      drawingDescription: form.value.drawingDescription?.trim() || '',
      processRequirement: form.value.processRequirement?.trim() || '',
      technicalRequirement: form.value.technicalRequirement?.trim() || '',
      safetyRequirement: form.value.safetyRequirement?.trim() || '',
      remark: form.value.remark?.trim() || '',
      customData: form.value.customData || {},
      drawingUrl: undefined
    }
    if (data.id) await api.updateTechnicalPrepare(data)
    else await api.createTechnicalPrepare(data)
    showSuccessToast('技术准备已保存')
    visible.value = false
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}
let listScrollTop = 0
watch(
  () => visible.value,
  async (showForm) => {
    if (showForm) listScrollTop = window.scrollY
    await nextTick()
    window.scrollTo({ top: showForm ? 0 : listScrollTop, behavior: 'instant' })
  }
)
onMounted(load)
</script>
