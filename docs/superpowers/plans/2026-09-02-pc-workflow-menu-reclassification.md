# MAT-063 PC 业务菜单与权限树按流程分类 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 PC 项目业务左侧菜单改为最多两级的流程分类，并让角色与租户套餐权限树使用同一分类，同时保持真实路由、菜单 ID、权限和授权不变。

**Architecture:** 继续使用现有 `businessMenu.mjs` 作为业务菜单展示边界，在其中建立唯一的流程分类表。左侧菜单把分类提升为顶层动态路由；两个授权表单使用独立的平面记录转换函数插入展示分类，并在保存前只接收真实正整数菜单 ID。系统菜单管理、后端和数据库不参与改造。

**Tech Stack:** Vue 3、TypeScript、JavaScript ES modules、Pinia 动态路由、Element Plus Tree、Vite。

---

## 执行约束

- 规格来源：`docs/superpowers/specs/2026-09-02-pc-workflow-menu-reclassification-design.md`，提交 `7df2ed4d`。
- 权威任务：`MAT-063`。
- 当前任务表明确“禁止自动测试”，所以本计划不新增、修改或运行测试；验证使用差异检查、Vite 模块加载和真实页面手验。
- 不修改 H5、后端、数据库、系统菜单管理页面、业务页面和现有测试文件。
- `businessMenu.mjs` 已有用户未提交的 `project/approval/index` 接纳项，必须保留。
- 工作区存在大量无关改动。每次修改前后都只核对本计划列出的文件；不得格式化整目录或提交无关文件。
- 最多执行 3 轮修正。超过后停止并报告当前现象、已排除原因和下一步建议。
- 本计划涉及 4 个生产文件，完成共享模块后设置一次检查点，完成两个表单接线后设置第二次检查点。
- 因 `businessMenu.mjs` 已包含他人未提交改动，实施阶段不自动提交生产代码，避免把无关行带入提交；最终由协调会话逐文件审核差异。

## 文件职责

- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs`
  - 业务页面接纳、共享流程分类、两级左侧菜单、权限树展示分组及真实菜单 ID 合并安全。
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts`
  - 为新增的权限树转换函数提供 TypeScript 声明。
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue`
  - 角色菜单权限树使用展示分组；真实可管理 ID 集合保持原来源。
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue`
  - 租户套餐权限树使用同一展示分组；真实可管理 ID 集合保持原来源。
- Modify after verification: `docs/MANUAL_ACCEPTANCE_TASKS.md`
  - 记录实施状态、静态/Vite 证据和待用户手验项。

### Task 1: 建立执行检查点并锁定现有改动

**Files:**
- Read: `AGENTS.md`
- Read: `docs/08_Development_Rules.md`
- Read: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Read: `docs/superpowers/specs/2026-09-02-pc-workflow-menu-reclassification-design.md`
- Inspect: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs`
- Inspect: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts`
- Inspect: `yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue`
- Inspect: `yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue`

- [ ] **Step 1: 重新读取本轮强制规则与 MAT-063 规格**

Run:

```powershell
Get-Content -Raw AGENTS.md
Get-Content -Raw docs/08_Development_Rules.md
Get-Content -Raw docs/MANUAL_ACCEPTANCE_TASKS.md
Get-Content -Raw docs/superpowers/specs/2026-09-02-pc-workflow-menu-reclassification-design.md
```

Expected: `MAT-063` 状态仍允许实施；分类表、禁止范围和验证限制与本计划一致。若任务表发生冲突，立即停止并报告，不修改源码。

- [ ] **Step 2: 保存四个目标文件的差异基线**

Run:

```powershell
git diff -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue
```

Expected: 明确看到 `businessMenu.mjs` 中现有 `project/approval/index` 等用户改动；其余差异逐项记录。禁止把基线差异当成本项删除或回退。

- [ ] **Step 3: 把任务状态改为实施中**

在 `docs/MANUAL_ACCEPTANCE_TASKS.md` 中只替换 `MAT-063` 的状态：

```text
`规格已确认，待实施` -> `实施中`
```

并把当前执行顺序中的说明改为：

```text
`MAT-063` 正在实施 PC 菜单与权限树流程分类，生产改动限定为四个 PC 前端文件。
```

### Task 2: 用共享流程定义生成两级 PC 左侧菜单

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs:56-106`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs:209-279`

- [ ] **Step 1: 用已确认流程表替换部门分组定义**

保留 `projectPageComponents` 的所有现有接纳项。将 `projectGroupDefinitions` 替换为以下唯一分类定义，并增加计划页面展示名覆盖：

```js
const projectPageDisplayNames = new Map([['plan-approval', '计划申请']])

const projectWorkflowGroupDefinitions = [
  {
    id: -9101,
    path: 'project-business',
    componentName: 'ProjectBusinessGroup',
    name: '项目',
    icon: 'ep:folder-opened',
    pages: new Set(['base', 'contract'])
  },
  {
    id: -9102,
    path: 'application',
    componentName: 'ProjectApplicationGroup',
    name: '申请',
    icon: 'ep:tickets',
    pages: new Set([
      'cost-apply',
      'material-requisition',
      'acceptance-application',
      'plan-approval'
    ])
  },
  {
    id: -9103,
    path: 'approval-workbench',
    componentName: 'ProjectApprovalGroup',
    name: '审批',
    icon: 'ep:finished',
    pages: new Set(['approval'])
  },
  {
    id: -9104,
    path: 'process',
    componentName: 'ProjectProcessGroup',
    name: '工序',
    icon: 'ep:set-up',
    pages: new Set([
      'technical-prepare',
      'process-template',
      'process-task',
      'dispatch-history',
      'process-handover',
      'work-report'
    ])
  },
  {
    id: -9105,
    path: 'warehouse',
    componentName: 'ProjectWarehouseGroup',
    name: '仓库',
    icon: 'ep:box',
    pages: new Set(['material', 'product-inbound', 'product-outbound', 'stock-ledger'])
  },
  {
    id: -9106,
    path: 'quality',
    componentName: 'ProjectQualityGroup',
    name: '质量',
    icon: 'ep:checked',
    pages: new Set(['acceptance-record', 'rework-record'])
  },
  {
    id: -9107,
    path: 'delivery',
    componentName: 'ProjectDeliveryGroup',
    name: '交付',
    icon: 'ep:finished',
    pages: new Set(['delivery-signoff'])
  },
  {
    id: -9108,
    path: 'finance-report',
    componentName: 'ProjectFinanceReportGroup',
    name: '财务报表',
    icon: 'ep:data-analysis',
    pages: new Set(['cost-ledger', 'report'])
  },
  {
    id: -9109,
    path: 'outsourcing',
    componentName: 'ProjectOutsourcingGroup',
    name: '外协',
    icon: 'ep:connection',
    existingDirectoryPath: 'outsourcing',
    pages: new Set([
      'outsourcing/vendor',
      'outsourcing/order',
      'outsourcing/issue',
      'outsourcing/receipt',
      'outsourcing/reconciliation'
    ])
  },
  {
    id: -9110,
    path: 'ai-management',
    componentName: 'ProjectAiManagementGroup',
    name: 'AI',
    icon: 'ep:setting',
    pages: new Set(['ai', 'ai/rule', 'ai/dashboard'])
  }
]

const otherProjectWorkflowGroup = {
  id: -9199,
  path: 'other-business',
  componentName: 'ProjectOtherBusinessGroup',
  name: '其他业务',
  icon: 'ep:more-filled'
}

const projectWorkflowGroupByPagePath = new Map(
  projectWorkflowGroupDefinitions.flatMap((group) =>
    [...group.pages].map((pagePath) => [pagePath, group])
  )
)
```

- [ ] **Step 2: 将嵌套项目目录展开为带完整相对路径的页面**

在 `toProjectRoutePath` 前增加以下纯函数。它只展开展示树，不修改后台原始对象：

```js
const resolveNestedProjectPath = (parentPath, path) => {
  const rawPath = String(path || '').replaceAll('\\', '/')
  const normalizedPath = normalizeProjectPath(rawPath)
  if (rawPath.startsWith('/project/') || rawPath.startsWith('project/')) return normalizedPath
  return [parentPath, normalizedPath].filter(Boolean).join('/')
}

const flattenProjectPages = (children = [], parentPath = '') =>
  children.flatMap((child) => {
    const pagePath = resolveNestedProjectPath(parentPath, child.path)
    const nested = child.children || []
    if (nested.length) return flattenProjectPages(nested, pagePath)
    const { children: _children, ...page } = child
    return [{ ...page, path: pagePath, menuPath: pagePath }]
  })

const applyProjectPageDisplayName = (page) => {
  const displayName = projectPageDisplayNames.get(normalizeProjectPath(page.path))
  return displayName ? { ...page, name: displayName } : page
}
```

Expected: 外协叶子得到 `outsourcing/vendor` 等完整相对路径；普通页面和 `ai/rule` 保持原相对路径。

- [ ] **Step 3: 重写 `groupProjectChildren` 生成顶层流程分类**

用以下实现替换现有 `groupProjectChildren`：

```js
const groupProjectChildren = (children = [], parentId = 0) => {
  const pages = flattenProjectPages(children)
  const groups = projectWorkflowGroupDefinitions.flatMap((group) => {
    const groupedPages = pages
      .filter((page) => group.pages.has(normalizeProjectPath(page.path)))
      .map((page) => {
        const namedPage = applyProjectPageDisplayName(page)
        const path = toProjectRoutePath(namedPage.path)
        return { ...namedPage, path, menuPath: path }
      })
    if (!groupedPages.length) return []
    return [
      {
        id: group.id,
        parentId,
        path: Number(parentId) === 0 ? `/${group.path}` : group.path,
        componentName: group.componentName,
        name: group.name,
        icon: group.icon,
        visible: true,
        keepAlive: true,
        alwaysShow: true,
        children: groupedPages
      }
    ]
  })
  const remaining = pages.filter(
    (page) => !projectWorkflowGroupByPagePath.has(normalizeProjectPath(page.path))
  )
  if (!remaining.length) return groups
  return [
    ...groups,
    {
      ...otherProjectWorkflowGroup,
      parentId,
      path:
        Number(parentId) === 0
          ? `/${otherProjectWorkflowGroup.path}`
          : otherProjectWorkflowGroup.path,
      visible: true,
      keepAlive: true,
      alwaysShow: true,
      children: remaining.map((page) => {
        const namedPage = applyProjectPageDisplayName(page)
        const path = toProjectRoutePath(namedPage.path)
        return { ...namedPage, path, menuPath: path }
      })
    }
  ]
}
```

- [ ] **Step 4: 去掉项目外层可见包装**

把 `filterBusinessMenus` 的 `/project` 分支替换为：

```js
if (rootPath === '/project') {
  const children = filterProjectChildren(route.children || [], permissions)
  return groupProjectChildren(children, 0)
}
```

保持 `/bpm` 和 `/system` 分支原样。这样 `generateRoute` 会把每个流程分类作为 `parentId=0` 的顶层 Layout 路由，页面仍使用绝对 `/project/...` 地址。

- [ ] **Step 5: 完成共享模块第一检查点**

Run:

```powershell
git diff --check -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs
git diff -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs
```

Expected: 无空白错误；差异只包含共享分类和左侧菜单逻辑，并保留原有 `project/approval/index` 接纳项。不得运行自动测试。

### Task 3: 为授权树生成展示分类并阻止虚拟 ID 提交

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs:281-370`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts:16-33`

- [ ] **Step 1: 增加项目页面完整路径解析**

在 `filterBusinessMenuRecords` 后增加：

```js
const getProjectRecordPath = (record, recordsById, projectRootId) => {
  const pathSegments = []
  let current = record
  while (current && current.id !== projectRootId) {
    const pathSegment = normalizeProjectPath(current.path)
    if (pathSegment) pathSegments.unshift(pathSegment)
    current = recordsById.get(current.parentId)
  }
  return pathSegments.join('/')
}

const createPermissionGroupRecord = (projectRoot, group) => ({
  ...projectRoot,
  id: group.id,
  parentId: projectRoot.id,
  name: group.name,
  path: `business-${group.path}`,
  permission: '',
  type: 1,
  component: null,
  componentName: null
})
```

- [ ] **Step 2: 增加权限树专用平面记录转换函数**

紧接上述辅助函数增加以下导出。该函数只克隆和重排展示记录，不修改输入数组：

```js
export const groupBusinessPermissionMenuRecords = (records = []) => {
  const recordsById = new Map(records.map((record) => [record.id, record]))
  const projectRoot = records.find(
    (record) =>
      normalizeRootPath(record.path) === '/project' && !recordsById.has(record.parentId)
  )
  if (!projectRoot) return records.map((record) => ({ ...record }))

  const classifiedPages = new Map()
  const visibleGroupPaths = new Set()
  const unclassifiedPages = []
  for (const record of records) {
    if (!getProjectPageMeta(record)) continue
    const pagePath = getProjectRecordPath(record, recordsById, projectRoot.id)
    const group = projectWorkflowGroupByPagePath.get(pagePath)
    if (group) {
      classifiedPages.set(record.id, { group, pagePath })
      visibleGroupPaths.add(group.path)
    } else {
      unclassifiedPages.push(record)
    }
  }

  const existingDirectoryByPath = new Map(
    records
      .filter((record) => record.parentId === projectRoot.id && !record.component)
      .map((record) => [normalizeProjectPath(record.path), record])
  )
  const reusedDirectoryIds = new Set()
  const groupNodeIds = new Map()
  const groupRecords = projectWorkflowGroupDefinitions.flatMap((group) => {
    if (!visibleGroupPaths.has(group.path)) return []
    const existingDirectory = group.existingDirectoryPath
      ? existingDirectoryByPath.get(group.existingDirectoryPath)
      : undefined
    if (existingDirectory) {
      reusedDirectoryIds.add(existingDirectory.id)
      groupNodeIds.set(group.path, existingDirectory.id)
      return [{ ...existingDirectory, name: group.name }]
    }
    groupNodeIds.set(group.path, group.id)
    return [createPermissionGroupRecord(projectRoot, group)]
  })

  if (unclassifiedPages.length) {
    groupNodeIds.set(otherProjectWorkflowGroup.path, otherProjectWorkflowGroup.id)
    groupRecords.push(createPermissionGroupRecord(projectRoot, otherProjectWorkflowGroup))
    for (const record of unclassifiedPages) {
      classifiedPages.set(record.id, {
        group: otherProjectWorkflowGroup,
        pagePath: getProjectRecordPath(record, recordsById, projectRoot.id)
      })
    }
  }

  const getPermissionRecordDisplayName = (record) => {
    let current = record
    while (current && current.id !== projectRoot.id) {
      if (classifiedPages.get(current.id)?.pagePath === 'plan-approval') {
        return String(record.name || '').replace(/^计划审批/, '计划申请')
      }
      current = recordsById.get(current.parentId)
    }
    return record.name
  }

  return records.flatMap((record) => {
    if (record.id === projectRoot.id) return [{ ...record }, ...groupRecords]
    if (reusedDirectoryIds.has(record.id)) return []
    const classification = classifiedPages.get(record.id)
    const inheritedDisplayName = getPermissionRecordDisplayName(record)
    if (!classification) return [{ ...record, name: inheritedDisplayName }]
    const displayName =
      projectPageDisplayNames.get(classification.pagePath) || inheritedDisplayName
    return [
      {
        ...record,
        parentId: groupNodeIds.get(classification.group.path),
        name: displayName
      }
    ]
  })
}
```

Expected: 真实项目根保留；项目页面按分类重新挂接；外协目录复用真实 ID 并显示为“外协”；页面按钮继续指向原页面 ID；系统和 BPM 记录只被克隆，不被重排。

- [ ] **Step 3: 收紧授权 ID 合并函数**

用以下实现替换 `mergeManagedMenuIds`，确保展示负数 ID、字符串键和越权真实 ID 都不会提交：

```js
const isPersistedMenuId = (menuId) => Number.isInteger(menuId) && menuId > 0

export const mergeManagedMenuIds = (
  originalMenuIds = [],
  manageableMenuIds = [],
  selectedMenuIds = []
) => {
  const manageableIds = new Set(manageableMenuIds.filter(isPersistedMenuId))
  const hiddenOriginalIds = originalMenuIds.filter(
    (menuId) => isPersistedMenuId(menuId) && !manageableIds.has(menuId)
  )
  const selectedManagedIds = selectedMenuIds.filter(
    (menuId) => isPersistedMenuId(menuId) && manageableIds.has(menuId)
  )
  return [...new Set([...hiddenOriginalIds, ...selectedManagedIds])]
}
```

该修改保留现有“隐藏原授权不丢失”语义，同时只允许当前可管理的真实选中 ID 替换可见授权。

- [ ] **Step 4: 更新模块导出和类型声明**

在 `businessMenu.mjs` 末尾继续导出现有纯函数，不把分类常量作为公共 API：

```js
export { filterProjectChildren, filterSystemChildren, groupProjectChildren, normalizeRootPath }
```

在 `businessMenu.d.ts` 的 `filterBusinessMenuRecords` 声明后增加：

```ts
export declare const groupBusinessPermissionMenuRecords: <T extends {
  id: number
  parentId: number
  name: string
  path?: string
  component?: string | null
  componentName?: string | null
  permission?: string
  type?: number
}>(records?: T[]) => T[]
```

`mergeManagedMenuIds` 的三个参数继续声明为 `number[]`；运行时正整数过滤负责防御树组件的非真实键。

- [ ] **Step 5: 完成共享模块第二检查点**

Run:

```powershell
git diff --check -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts
```

Expected: 无空白错误；新增函数名和声明完全一致；未修改系统菜单管理调用路径。

### Task 4: 将角色与租户套餐权限树接到共享分类

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue:52-55,83-85`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue:71-74,112-114`

- [ ] **Step 1: 修改角色权限表单导入**

将导入改为：

```ts
import {
  filterBusinessMenuRecords,
  groupBusinessPermissionMenuRecords,
  mergeManagedMenuIds
} from '@/store/modules/businessMenu.mjs'
```

- [ ] **Step 2: 角色表单只对展示树分组**

保留 `manageableMenuIds` 来自真实记录，只修改树数据赋值：

```ts
const manageableMenus = filterBusinessMenuRecords(await MenuApi.getMenuList({}))
manageableMenuIds.value = manageableMenus.map((menu) => menu.id)
menuOptions.value = handleTree(groupBusinessPermissionMenuRecords(manageableMenus))
```

不得从分组后的数组生成 `manageableMenuIds`，否则负数展示 ID 会进入授权管理范围。

- [ ] **Step 3: 修改租户套餐表单导入和树数据赋值**

导入与角色表单一致：

```ts
import {
  filterBusinessMenuRecords,
  groupBusinessPermissionMenuRecords,
  mergeManagedMenuIds
} from '@/store/modules/businessMenu.mjs'
```

加载菜单时使用：

```ts
const manageableMenus = filterBusinessMenuRecords(await MenuApi.getMenuList({}))
manageableMenuIds.value = manageableMenus.map((menu) => menu.id)
menuOptions.value = handleTree(groupBusinessPermissionMenuRecords(manageableMenus))
```

- [ ] **Step 4: 完成四文件差异检查点**

Run:

```powershell
git diff --check -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue
git diff --stat -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue
```

Expected: 只涉及四个 PC 前端文件；无 H5、后端、数据库或测试文件变化。

### Task 5: 在本机 Vite 页面完成非自动验证

**Files:**
- Verify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs`
- Verify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue`
- Verify: `yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue`

- [ ] **Step 1: 确认 PC Vite 模块可加载**

不构建 nginx/server 镜像，不运行自动测试。若 `127.0.0.1:5173` 已运行，直接请求修改模块；若未运行，按仓库既有方式启动 PC Vite 开发服务。

Run:

```powershell
Invoke-WebRequest http://127.0.0.1:5173/src/store/modules/businessMenu.mjs -UseBasicParsing
Invoke-WebRequest http://127.0.0.1:5173/src/views/system/role/RoleAssignMenuForm.vue -UseBasicParsing
Invoke-WebRequest http://127.0.0.1:5173/src/views/system/tenantPackage/TenantPackageForm.vue -UseBasicParsing
```

Expected: 三个请求均返回 HTTP 200，响应类型为 JavaScript 或 Vite 转换后的模块内容；若开发服务端口不是 5173，按规则纠正服务而不是改用 8080。

- [ ] **Step 2: 手工检查左侧菜单**

在已登录 PC 开发页逐项确认：

```text
首页（独立）
项目：项目档案、合同管理
申请：费用申请、领料申请、验收申请、计划申请
审批：我的审批
工序：技术准备、工序模板、工序任务、调度记录、工序交接审核、工作汇报
仓库：项目物料、物料入库、成品出库、库存台账
质量：质量验收、返工记录
交付：交付签收
财务报表：成本台账、项目报表
外协：外协供应商、外协订单、外协发料、外协收货、外协对账
AI：Qwen 凭据配置、AI 规则配置、AI 辅助分析
```

Expected: 不出现“项目运营 → 分类 → 页面”的第三层；不存在空分类；所有页面只出现一次；点击、刷新和当前项高亮继续使用原 `/project/...` 地址。

- [ ] **Step 3: 手工检查权限收敛**

使用至少一个缺少部分项目菜单权限的现有账号查看左侧菜单。

Expected: 分类只展示后端已返回且当前账号允许的页面；空分类不显示；分类不会补出未授权页面。若没有可用账号，记录为待用户手验，不临时修改任何角色授权。

- [ ] **Step 4: 手工检查角色与租户套餐权限树**

打开角色菜单权限和租户套餐表单，确认项目根下按相同顺序显示流程分类，“计划申请”位于“申请”，“审批”仅含“我的审批”，外协没有额外展示层，真实按钮仍在对应页面下。

Expected: 展开、勾选、半选、全选和折叠操作正常。未经用户提供可回滚的测试角色/套餐，不点击保存，不改变真实授权。

- [ ] **Step 5: 由用户对可回滚测试对象执行保存手验**

需要用户指定可修改的测试角色和测试套餐后，才执行保存与回显验证。浏览器网络请求中的 `menuIds` 必须全部为正整数，不得包含 `-9101` 至 `-9110` 或 `-9199`；重新打开后勾选状态与保存结果一致。

Expected: 若用户未指定安全测试对象，本步明确标记“未验证”，不能假装授权保存已通过。

- [ ] **Step 6: 检查不在范围内的入口**

手工打开“审批与流程”“组织与权限”和系统菜单管理页面。

Expected: 入口、页面结构和菜单编辑树与改造前一致；H5 未修改。

### Task 6: 协调审核并更新 MAT-063

**Files:**
- Inspect: all four production files
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: 进行规格和范围审核**

逐条对照设计文档第 7 节 11 项验收标准，并运行：

```powershell
git diff --check -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue docs/MANUAL_ACCEPTANCE_TASKS.md
git status --short -- yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.mjs yudao-ui/yudao-ui-admin-vue3/src/store/modules/businessMenu.d.ts yudao-ui/yudao-ui-admin-vue3/src/views/system/role/RoleAssignMenuForm.vue yudao-ui/yudao-ui-admin-vue3/src/views/system/tenantPackage/TenantPackageForm.vue docs/MANUAL_ACCEPTANCE_TASKS.md
```

Expected: 没有越界文件；现有无关差异已显式区分；未运行自动测试或构建。

- [ ] **Step 2: 根据真实证据更新任务表**

只有四个文件审核通过、Vite 模块返回 200、可执行的页面手验通过后，才把 `MAT-063` 状态改为：

```text
`已修复，待手验`
```

“修复与验证”列写入真实结果，例如：

```text
PC 左侧项目业务菜单已按流程调整为两级，角色与租户套餐权限树同步分类；计划审批显示为计划申请并归入申请；三个 Vite 模块加载正常；按任务表要求未新增或运行自动测试；授权保存等待用户使用可回滚测试对象手验。
```

如果页面、权限收敛或 Vite 模块任一项未验证，状态保持 `实施中`，并在该列写明具体阻塞，不得报告完成。

- [ ] **Step 3: 最终回报**

按仓库格式报告：变更摘要、四个修改文件、差异与 Vite 验证、未运行测试原因、未验证的授权保存、剩余风险。不要把设计文档提交 `7df2ed4d` 误报为生产实现提交。
