<template>
  <Dialog v-model="dialogVisible" title="菜单权限">
    <el-form ref="formRef" v-loading="formLoading" :model="formData" label-width="80px">
      <el-form-item label="角色名称">
        <el-tag>{{ formData.name }}</el-tag>
      </el-form-item>
      <el-form-item label="角色标识">
        <el-tag>{{ formData.code }}</el-tag>
      </el-form-item>
      <el-form-item label="菜单权限">
        <el-card class="w-full h-400px !overflow-y-scroll" shadow="never">
          <template #header>
            全选/全不选:
            <el-switch
              v-model="treeNodeAll"
              active-text="是"
              inactive-text="否"
              inline-prompt
              @change="handleCheckedTreeNodeAll"
            />
            全部展开/折叠:
            <el-switch
              v-model="menuExpand"
              active-text="展开"
              inactive-text="折叠"
              inline-prompt
              @change="handleCheckedTreeExpand"
            />
          </template>
          <el-tree
            ref="treeRef"
            :data="menuOptions"
            :props="defaultProps"
            empty-text="加载中，请稍候"
            node-key="id"
            show-checkbox
          />
        </el-card>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="formLoading" type="primary" @click="submitForm">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script lang="ts" setup>
import { defaultProps, handleTree } from '@/utils/tree'
import * as RoleApi from '@/api/system/role'
import * as MenuApi from '@/api/system/menu'
import * as PermissionApi from '@/api/system/permission'
import { useUserStore } from '@/store/modules/user'
import {
  filterBusinessMenuRecords,
  groupBusinessPermissionMenuRecords,
  mergeManagedMenuIds
} from '@/store/modules/businessMenu.mjs'

defineOptions({ name: 'SystemRoleAssignMenuForm' })

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formData = ref({
  id: undefined as number | undefined,
  name: '',
  code: '',
  menuIds: [] as number[]
})
const formRef = ref() // 表单 Ref
const menuOptions = ref<any[]>([]) // 菜单树形结构
const menuExpand = ref(false) // 展开/折叠
const treeRef = ref() // 菜单树组件 Ref
const treeNodeAll = ref(false) // 全选/全不选
const manageableMenuIds = ref<number[]>([])
const originalMenuIds = ref<number[]>([])

/** 打开弹窗 */
const open = async (row: RoleApi.RoleVO) => {
  dialogVisible.value = true
  resetForm()
  // 加载 Menu 列表。注意，必须放在前面，不然下面 setChecked 没数据节点
  const manageableMenus = filterBusinessMenuRecords(await MenuApi.getMenuList({}), { roleAssignment: true })
  manageableMenuIds.value = manageableMenus.map((menu) => menu.id)
  menuOptions.value = handleTree(groupBusinessPermissionMenuRecords(manageableMenus))
  // 设置数据
  formData.value.id = row.id
  formData.value.name = row.name
  formData.value.code = row.code
  formLoading.value = true
  try {
    formData.value.menuIds = await PermissionApi.getRoleMenuList(row.id)
    originalMenuIds.value = [...formData.value.menuIds]
    // 设置选中
    formData.value.menuIds
      .filter((menuId) => manageableMenuIds.value.includes(menuId))
      .forEach((menuId: number) => {
        treeRef.value.setChecked(menuId, true, false)
      })
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

/** 提交表单 */
const emit = defineEmits(['success']) // 定义 success 事件，用于操作成功后的回调
const submitForm = async () => {
  // 校验表单
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return
  const roleId = formData.value.id
  if (roleId === undefined) {
    message.error('角色信息尚未加载完成')
    return
  }
  // 提交请求
  formLoading.value = true
  try {
    const data = {
      roleId,
      menuIds: mergeManagedMenuIds(originalMenuIds.value, manageableMenuIds.value, [
        ...(treeRef.value.getCheckedKeys(false) as unknown as Array<number>),
        ...(treeRef.value.getHalfCheckedKeys() as unknown as Array<number>)
      ])
    }
    await PermissionApi.assignRoleMenu(data)
    try {
      await useUserStore().setUserInfoAction()
    } catch {
      message.warning('权限已保存，但当前登录权限刷新失败，请重新登录')
      dialogVisible.value = false
      emit('success')
      return
    }
    message.success(t('common.updateSuccess'))
    dialogVisible.value = false
    // 发送操作成功的事件
    emit('success')
  } finally {
    formLoading.value = false
  }
}

/** 重置表单 */
const resetForm = () => {
  // 重置选项
  treeNodeAll.value = false
  menuExpand.value = false
  manageableMenuIds.value = []
  originalMenuIds.value = []
  // 重置表单
  formData.value = {
    id: undefined,
    name: '',
    code: '',
    menuIds: []
  }
  treeRef.value?.setCheckedNodes([])
  formRef.value?.resetFields()
}

/** 全选/全不选 */
const handleCheckedTreeNodeAll = () => {
  treeRef.value.setCheckedNodes(treeNodeAll.value ? menuOptions.value : [])
}

/** 展开/折叠全部 */
const handleCheckedTreeExpand = () => {
  const nodes = treeRef.value?.store.nodesMap
  for (let node in nodes) {
    if (nodes[node].expanded === menuExpand.value) {
      continue
    }
    nodes[node].expanded = menuExpand.value
  }
}
</script>
