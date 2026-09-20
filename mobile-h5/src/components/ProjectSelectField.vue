<template>
  <section class="project-select-field" :class="attrs.class" :style="attrs.style">
    <van-field
      v-bind="fieldAttrs"
      :label="label"
      :model-value="selectedLabel"
      :placeholder="placeholder"
      :required="required"
      :disabled="disabled"
      readonly
      is-link
      @click="openPicker"
    >
      <template v-if="clearable && normalizedValue" #button>
        <van-button plain size="small" @click.stop="clearSelection">清除</van-button>
      </template>
    </van-field>

    <van-popup v-model:show="pickerVisible" class="project-select-popup" position="bottom" teleport="body" round>
      <header class="project-select-popup__header">
        <strong>选择项目</strong>
        <button type="button" @click="pickerVisible = false">关闭</button>
      </header>
      <van-search
        v-model="keyword"
        autofocus
        placeholder="输入项目编号或名称检索"
        @update:model-value="scheduleSearch"
      />
      <div class="project-select-popup__body">
        <van-loading v-if="loading" vertical>正在加载项目</van-loading>
        <div v-else-if="loadError" class="project-select-popup__state" role="alert">
          <p>项目加载失败</p>
          <van-button plain size="small" type="primary" @click="searchProjects(keyword)">重新加载</van-button>
        </div>
        <van-empty v-else-if="!options.length" description="没有找到匹配项目" />
        <van-cell-group v-else inset>
          <van-cell
            v-for="project in options"
            :key="project.id"
            :clickable="!isOptionDisabled(project)"
            :class="{ 'project-select-popup__disabled': isOptionDisabled(project) }"
            :aria-disabled="isOptionDisabled(project)"
            :label="disabledIds.has(String(project.id)) ? disabledOptionText : undefined"
            :title="project.projectName"
            @click="selectProject(project)"
          />
        </van-cell-group>
      </div>
    </van-popup>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useAttrs, watch } from 'vue'

import {
  getProjectOption,
  getProjectOptions,
  type ProjectOption,
  type ProjectOptionQuery
} from '@/api/mobileProject'

defineOptions({ name: 'ProjectSelectField', inheritAttrs: false })

const props = withDefaults(defineProps<{
  modelValue?: string | null
  label?: string
  placeholder?: string
  required?: boolean
  disabled?: boolean
  clearable?: boolean
  loadDisabledProjectIds?: (ids: string[]) => Promise<(string | number)[]>
  disabledOptionText?: string
}>(), {
  modelValue: undefined,
  label: '项目',
  placeholder: '请选择或检索项目',
  required: false,
  disabled: false,
  clearable: true,
  disabledOptionText: '不可选'
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [value: string]
}>()

const attrs = useAttrs()
const fieldAttrs = computed(() => {
  const { class: _className, style: _style, ...rest } = attrs
  return rest
})

const pickerVisible = ref(false)
const keyword = ref('')
const options = ref<ProjectOption[]>([])
const selectedProject = ref<ProjectOption>()
const loading = ref(false)
const loadError = ref(false)
const disabledIds = ref(new Set<string>())
const isOptionDisabled = (project: ProjectOption) => !!props.loadDisabledProjectIds &&
  (loading.value || loadError.value || disabledIds.value.has(String(project.id)))
let searchTimer: ReturnType<typeof setTimeout> | undefined
let requestSequence = 0

const normalizedValue = computed(() => String(props.modelValue ?? '').trim())
const selectedLabel = computed(() => selectedProject.value
  ? selectedProject.value.projectName
  : normalizedValue.value ? '正在读取项目名称' : '')

const mergeProjects = (groups: ProjectOption[][]) => {
  const merged = new Map<string, ProjectOption>()
  groups.flat().forEach((project) => merged.set(String(project.id), project))
  return [...merged.values()]
}

const isLongIdCandidate = (value: string) =>
  /^\d{1,19}$/.test(value) &&
  (value.length < 19 || value <= '9223372036854775807')

const getPage = async (params: Partial<ProjectOptionQuery>) => {
  const page = await getProjectOptions({ pageNo: 1, pageSize: 20, ...params })
  return page.list ?? []
}

const searchProjects = async (searchValue = '') => {
  const sequence = ++requestSequence
  const normalizedKeyword = searchValue.trim()
  loading.value = true
  loadError.value = false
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
      selectedProject.value ? [selectedProject.value] : []
    ])
    const ids = props.loadDisabledProjectIds && nextOptions.length
      ? await props.loadDisabledProjectIds(nextOptions.map((project) => String(project.id)))
      : []
    if (sequence !== requestSequence) return
    disabledIds.value = new Set(ids.map(String))
    options.value = nextOptions
  } catch {
    if (sequence === requestSequence) loadError.value = true
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

const scheduleSearch = () => {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => void searchProjects(keyword.value), 250)
}

const hydrateSelectedProject = async (id: string) => {
  if (!id) {
    selectedProject.value = undefined
    return
  }
  if (selectedProject.value?.id === id) return
  try {
    const project = await getProjectOption(id)
    if (normalizedValue.value === id) selectedProject.value = project
  } catch {
    if (normalizedValue.value === id) selectedProject.value = undefined
  }
}

const openPicker = () => {
  if (props.disabled) return
  pickerVisible.value = true
  keyword.value = ''
  void searchProjects()
}

const selectProject = (project: ProjectOption) => {
  if (isOptionDisabled(project)) return
  selectedProject.value = project
  const id = String(project.id)
  emit('update:modelValue', id)
  emit('change', id)
  pickerVisible.value = false
}

const clearSelection = () => {
  selectedProject.value = undefined
  emit('update:modelValue', '')
  emit('change', '')
}

watch(normalizedValue, (id) => void hydrateSelectedProject(id), { immediate: true })
onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})
</script>

<style scoped>
.project-select-popup__disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.project-select-popup {
  height: min(72vh, 620px);
  overflow: hidden;
}

.project-select-popup__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 16px 8px;
  color: var(--ui-text, #102a4c);
}

.project-select-popup__header button {
  border: 0;
  color: var(--ui-blue-600, #2878e8);
  background: transparent;
  font: inherit;
}

.project-select-popup__body {
  height: calc(100% - 112px);
  overflow-y: auto;
  padding: 8px 0 24px;
}

.project-select-popup__state {
  display: grid;
  place-items: center;
  gap: 10px;
  padding: 40px 16px;
  color: var(--ui-text-secondary, #60738d);
}

@media (prefers-reduced-motion: reduce) {
  .project-select-popup :deep(*) {
    animation-duration: 0.01ms !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
