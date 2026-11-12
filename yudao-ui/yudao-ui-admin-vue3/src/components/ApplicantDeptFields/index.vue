<template>
  <el-form-item :label="userLabel" :prop="userProp" :error="loadError">
    <el-select
      :model-value="selectedUserId"
      :data-field="userProp"
      :disabled="disabled || loading || !!loadError"
      :loading="loading"
      clearable
      filterable
      placeholder="请选择或检索申请人"
      @change="selectUser"
    >
      <el-option v-if="userId && !selectedUser" :label="loading ? '正在加载申请人' : '原申请人已停用或不可见'" :value="userId" disabled />
      <el-option v-for="user in users" :key="user.id" :label="user.nickname || user.username" :value="String(user.id)" />
    </el-select>
    <el-button v-if="loadError" link type="primary" @click="loadOptions">重新加载</el-button>
  </el-form-item>
  <el-form-item :label="deptLabel" :prop="deptProp">
    <el-input :model-value="deptName" :data-field="deptProp" readonly :placeholder="deptRequired ? '选择申请人后自动显示部门' : ''" />
    <span v-if="missingDept" class="applicant-dept-error" role="alert">该申请人未设置部门，请先完善人员信息</span>
  </el-form-item>
</template>

<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import * as DeptApi from '@/api/system/dept'
import * as UserApi from '@/api/system/user'

defineOptions({ name: 'ApplicantDeptFields' })

const props = withDefaults(defineProps<{
  userId?: string
  deptId?: string
  disabled?: boolean
  userLabel?: string
  deptLabel?: string
  userProp?: string
  deptProp?: string
  deptRequired?: boolean
}>(), {
  userId: '',
  deptId: '',
  disabled: false,
  userLabel: '申请人',
  deptLabel: '申请部门',
  userProp: 'applicantUserId',
  deptProp: 'applicantDeptId',
  deptRequired: true
})
const emit = defineEmits<{
  'update:userId': [value: string]
  'update:deptId': [value: string]
}>()

const users = ref<(UserApi.UserVO & { deptName?: string })[]>([])
const depts = ref<DeptApi.DeptVO[]>([])
const loading = ref(false)
const loadError = ref('')
const selectedUser = computed(() => users.value.find((user) => String(user.id) === props.userId))
const selectedUserId = computed(() => props.userId || undefined)
const deptName = computed(() => {
  if (!props.deptId) return ''
  const dept = depts.value.find((item) => String(item.id) === props.deptId)
  if (dept) return dept.name
  if (String(selectedUser.value?.deptId ?? '') === props.deptId) {
    return selectedUser.value?.deptName || '部门名称不可用'
  }
  return loading.value ? '' : '部门名称不可用'
})
const missingDept = computed(() => props.deptRequired && !!selectedUser.value && !props.deptId && !loading.value)

const loadOptions = async () => {
  if (loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const [userList, deptList] = await Promise.all([UserApi.getSimpleUserList(), DeptApi.getSimpleDeptList()])
    users.value = userList
    depts.value = deptList
  } catch {
    loadError.value = '申请人和部门加载失败，请重新加载'
  } finally {
    loading.value = false
  }
}

// 仅用户主动选择时联动；加载旧单据不能用当前部门覆盖已保存的申请归属。
const selectUser = (value?: string) => {
  const userId = value ? String(value) : ''
  const user = users.value.find((item) => String(item.id) === userId)
  emit('update:deptId', user?.deptId == null ? '' : String(user.deptId))
  emit('update:userId', userId)
}

onMounted(loadOptions)
</script>

<style scoped>
.el-select, .el-input { width: 100%; }
.applicant-dept-error { color: var(--el-color-danger); font-size: 13px; }
</style>
