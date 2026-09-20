# PC Project Table Display Audit Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 统一修复 PC 项目业务表格的业务标识换行、少数据固定空白和产能项重复显示问题。

**Architecture:** 保持 Element Plus 现有表格结构，在业务标识列上使用原生 `show-overflow-tooltip`；移除只作用于非空表格的固定最小高度，同时保留独立空状态高度；产能报表仅在显示格式化层折叠形如 `3 3` 的完全相同双值，不改接口或数据。

**Tech Stack:** Vue 3、TypeScript、Element Plus、Vite、PowerShell 静态扫描。

---

### Task 1: 扩展手动验收范围

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Modify: `docs/superpowers/specs/2026-09-07-acceptance-number-nowrap-design.md`
- Modify: `docs/superpowers/specs/2026-09-07-material-table-blank-gap-design.md`
- Create: `docs/superpowers/specs/2026-09-07-capacity-label-dedup-design.md`

- [x] **Step 1: 将 MAT-018 扩展为项目域编号列统一单行省略**

把验收单号的单页规则扩展到 `src/views/project` 中全部编号、单号、编码和 ID 类表格列，明确排除未启用上游模块。

- [x] **Step 2: 将 MAT-019 扩展为项目域列表固定高度清理**

把物料页的根因规则扩展到同模板的 13 个项目业务列表，保留每页独立空状态高度。

- [x] **Step 3: 登记 MAT-020 产能项重复显示**

记录后端返回 `processCode + " " + processName` 且两者相同时，PC 表格显示层只展示一个值；不改报表查询、导出或数据库。

### Task 2: 统一业务标识列的单行省略和完整提示

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/vendor/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue`

- [x] **Step 1: 为扫描确认的 45 个业务标识列增加原生属性**

对每个目标 `el-table-column` 的开始标签增加：

```vue
show-overflow-tooltip
```

已有的宽度、`prop`、插槽、固定列、对齐和操作保持不变。已具备该属性的领料申请主列表列不重复修改。

- [x] **Step 2: 运行同口径静态复扫**

扫描 `src/views/project/**/*.vue` 的标签为编号、单号、编码、合同号、批次号、流水号、任务号或 ID 的 `el-table-column`。

Expected: `PROJECT_IDENTIFIER_COLUMNS=46`，`MISSING_TOOLTIP=0`。

### Task 3: 清理项目列表的非空表格固定高度

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/vendor/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue`

- [x] **Step 1: 删除 13 个非空表格类的 min-height 声明**

例如：

```scss
.material-table { min-height: 180px; }
```

删除该声明；同行其他样式保留。`*-empty`、独立等待态、目录和弹窗内 `max-height` 不修改。

- [x] **Step 2: 运行高度规则复扫**

Run: 在 `src/views/project` 搜索 `table* { ... min-height:`。

Expected: 非空列表表格类无 `min-height`；只剩 `*-empty`、等待态或单元格最小高度。

### Task 4: 折叠产能报表重复项目值

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/businessDisplay.ts`

- [x] **Step 1: 增加严格的相邻重复值折叠函数**

```ts
const collapseExactDuplicatePair = (value: unknown): unknown => {
  if (typeof value !== 'string') return value
  const parts = value.trim().split(/\s+/)
  return parts.length === 2 && parts[0] === parts[1] ? parts[0] : value
}
```

- [x] **Step 2: 仅对 capacity_stats 的 item_name 使用该函数**

在 `formatReportItem` 中，成本结构和费用类型规则之后、默认返回之前增加：

```ts
if (reportCode === 'capacity_stats') return collapseExactDuplicatePair(value)
```

`3 3` 显示为 `3`；`P03 焊接`、普通项目名和其他报表保持原样。

### Task 5: 验证与任务回报

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Modify: `.planning/pc-table-display-audit/task_plan.md`
- Modify: `.planning/pc-table-display-audit/findings.md`
- Modify: `.planning/pc-table-display-audit/progress.md`

- [x] **Step 1: 差异和语法检查**

Run: `git diff --check -- <全部目标文件>`

Expected: 无空白错误；只允许工作区既有 LF/CRLF 警告。

- [x] **Step 2: Vite 模块检查**

请求所有修改过的 Vue/TS 模块，至少确认用户截图对应的验收申请、项目物料、项目报表模块返回 HTTP 200 JavaScript。

- [ ] **Step 3: 页面手验**

在当前登录态检查：长编号单行省略且悬停显示完整值；单条物料数据后分页紧跟；产能统计项目值不重复。

- [x] **Step 4: 更新任务状态**

把 MAT-018、MAT-019、MAT-020 更新为“已修复，待手验”，逐项记录静态扫描、Vite 与可完成的页面证据。按任务表规则不新增或运行自动测试。
