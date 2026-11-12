<template>
  <el-select
    :model-value="displayValue"
    :multiple="multiple"
    :clearable="clearable"
    :disabled="disabled"
    :loading="loading"
    :no-data-text="emptyText"
    :placeholder="placeholder"
    filterable
    remote
    reserve-keyword
    remote-show-suffix
    :remote-method="searchProjects"
    @change="handleChange"
    @visible-change="handleVisibleChange"
  >
    <el-option
      v-for="project in options"
      :key="project.id"
      :label="projectLabel(project)"
      :value="String(project.id)"
      :disabled="isOptionDisabled(project)"
    >
      <div class="project-select__option">
        <span>{{ project.projectName }}</span>
        <span v-if="disabledIds.has(String(project.id))"> · {{ disabledOptionText }}</span>
      </div>
    </el-option>
  </el-select>
</template>

<script lang="ts" setup generic="T extends string | string[] = string">
import {
  ProjectBaseApi,
  type ProjectBasePageReqVO,
  type ProjectOptionVO
} from '@/api/project/base'

defineOptions({ name: 'ProjectSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: T | null
    multiple?: boolean
    clearable?: boolean
    disabled?: boolean
    placeholder?: string
    scope?: 'data' | 'tenant'
    projectType?: 'REPAIR' | 'PROCESS'
    loadDisabledProjectIds?: (ids: string[]) => Promise<(string | number)[]>
    disabledOptionText?: string
  }>(),
  {
    modelValue: undefined,
    multiple: false,
    clearable: true,
    disabled: false,
    placeholder: '请选择或检索项目',
    scope: 'data',
    disabledOptionText: '不可选'
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: T | undefined]
  change: [value: T | undefined]
}>()

const options = ref<ProjectOptionVO[]>([])
const loading = ref(false)
const loadError = ref('')
const disabledIds = ref(new Set<string>())
const isOptionDisabled = (project: ProjectOptionVO) =>
  (!!props.projectType && project.projectType !== props.projectType) ||
  (!!(props.projectType || props.loadDisabledProjectIds) &&
    (loading.value || !!loadError.value || disabledIds.value.has(String(project.id))))
let requestSequence = 0

const normalizedValue = computed(() => {
  if (props.multiple) return Array.isArray(props.modelValue) ? props.modelValue.map(String) : []
  const value = String(props.modelValue ?? '').trim()
  return value || undefined
})
const selectedIds = computed(() => Array.isArray(normalizedValue.value)
  ? normalizedValue.value : normalizedValue.value ? [normalizedValue.value] : [])
const displayValue = computed(() =>
  props.multiple ? selectedIds.value : options.value.some((project) => String(project.id) === normalizedValue.value)
    ? normalizedValue.value
    : undefined
)

const emptyText = computed(() =>
  loadError.value ? '项目加载失败，请重新打开下拉框' : '没有找到匹配项目'
)

const projectLabel = (project: ProjectOptionVO) => project.projectName

const isLongIdCandidate = (value: string) =>
  /^\d{1,19}$/.test(value) &&
  (value.length < 19 || value <= '9223372036854775807')

const mergeProjects = (groups: ProjectOptionVO[][]) => {
  const merged = new Map<string, ProjectOptionVO>()
  groups.flat().forEach((project) => {
    if (!props.projectType || project.projectType === props.projectType) merged.set(String(project.id), project)
  })
  return [...merged.values()]
}

const getPage = async (params: ProjectBasePageReqVO) => {
  const page = props.scope === 'tenant'
    ? await ProjectBaseApi.getTenantProjectOptionPage({ pageNo: 1, pageSize: 20, ...params, projectType: props.projectType })
    : await ProjectBaseApi.getProjectPage({ pageNo: 1, pageSize: 20, ...params, projectType: props.projectType })
  return page.list ?? []
}

const loadProjectById = async (id: string) => {
  try {
    if (props.scope === 'tenant') {
      const page = await ProjectBaseApi.getTenantProjectOptionPage({ pageNo: 1, pageSize: 1, id, projectType: props.projectType })
      return page.list?.[0]
    }
    return await ProjectBaseApi.getProject(id)
  } catch {
    loadError.value = '项目加载失败'
    return undefined
  }
}

const searchProjects = async (keyword = '') => {
  const sequence = ++requestSequence
  const normalizedKeyword = keyword.trim()
  loading.value = true
  loadError.value = ''
  try {
    const projectGroups = normalizedKeyword
      ? await Promise.all([
          getPage({ keyword: normalizedKeyword }),
          ...(isLongIdCandidate(normalizedKeyword)
            ? [getPage({ id: normalizedKeyword })]
            : [])
        ])
      : [await getPage({})]
    if (sequence !== requestSequence) return
    const nextOptions = mergeProjects([
      ...projectGroups,
      options.value.filter((project) => selectedIds.value.includes(String(project.id)))
    ])
    const ids = props.loadDisabledProjectIds && nextOptions.length
      ? await props.loadDisabledProjectIds(nextOptions.map((project) => String(project.id)))
      : []
    if (sequence !== requestSequence) return
    disabledIds.value = new Set(ids.map(String))
    options.value = nextOptions
  } catch {
    if (sequence === requestSequence) {
      loadError.value = '项目加载失败'
      if (props.projectType || props.loadDisabledProjectIds) options.value = []
    }
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

const ensureSelectedProject = async (id?: string) => {
  if (!id || options.value.some((project) => String(project.id) === id)) return
  const project = await loadProjectById(id)
  if (project && selectedIds.value.includes(id)) options.value = mergeProjects([[project], options.value])
}

const handleChange = (value: string | string[] | undefined) => {
  const normalized = props.multiple ? (Array.isArray(value) ? value.map(String) : []) : value ? String(value) : undefined
  if (normalized && (props.projectType || props.loadDisabledProjectIds)) {
    const ids = Array.isArray(normalized) ? normalized : [normalized]
    if (ids.some((id) => {
      const project = options.value.find((option) => String(option.id) === id)
      return !project || isOptionDisabled(project)
    })) return
  }
  emit('update:modelValue', normalized as T | undefined)
  emit('change', normalized as T | undefined)
}

const handleVisibleChange = (visible: boolean) => {
  if (visible && (props.loadDisabledProjectIds || !options.value.length || loadError.value)) void searchProjects()
}

watch(selectedIds, (ids) => ids.forEach((id) => void ensureSelectedProject(id)), { immediate: true })
watch(() => props.projectType, () => {
  options.value = mergeProjects([options.value])
  void searchProjects()
  selectedIds.value.forEach((id) => void ensureSelectedProject(id))
})
</script>

<style scoped>
.project-select__option {
  display: block;
}

.project-select__option span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
