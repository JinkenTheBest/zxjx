# UI Runtime Fixes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 串行修复五项已确认的 UI 与运行问题，并让前端立即热更新、后端必要时仅热替换应用容器。

**Architecture:** 复用现有 Project/MES 选择器和既有后端 CRUD，缺失的关联选择抽成小型公共组件。业务 ID 始终按字符串传递；AI 修复先暴露真实异常，再针对根因最小修改。

**Tech Stack:** Vue 3、Element Plus、TypeScript、Spring Boot、MyBatis、Docker Compose

---

### Task 1: 登记任务与冻结范围

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Create: `docs/superpowers/specs/2026-08-28-ui-runtime-fixes-design.md`

- [ ] 将 MAT-008 至 MAT-012 写入唯一任务表，顺序固定为模板、调度、外协、技术准备、AI。
- [ ] 提交任务表和设计文档，代码实现不得先于该提交。

### Task 2: 补齐工序模板管理

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/processTemplate/index.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue`

- [ ] 为前端 API 增加详情、创建、更新和带删除原因的删除方法，Long ID 类型使用字符串。
- [ ] 页面提供模板筛选、列表、新增/编辑弹窗、启停字段、工序明细增删与权重输入。
- [ ] 请求 Vite 模块 URL，预期 HTTP 200 且无 Vue/ESLint overlay。

### Task 3: 修复调度记录模板

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue`

- [ ] 将空 `span` 改为显式结束标签，并修正快照区 DOM 缩进。
- [ ] 请求 Vite 模块 URL，预期 HTTP 200。

### Task 4: 外协订单布局和关联选择

**Files:**
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/components/ProjectPlanApprovalSelect.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/components/ProjectOutsourcingOrderSelect.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue`

- [ ] 计划审批选择器调用 page API，显示审批单号和类型，不显示 ID，向外发出字符串 ID。
- [ ] 外协订单选择器调用 order page API，显示外协单号，不显示 ID，向外发出字符串 ID。
- [ ] 订单表单复用供应商、物料选择器；弹窗宽度改为视口约束，窄屏堆叠侧栏和主表单，宽表自身滚动。
- [ ] 发料表单用订单选择器替代订单 ID 输入。
- [ ] 请求所有修改模块，预期 HTTP 200。

### Task 5: 技术准备创建 ID

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/technicalPrepare/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue`

- [ ] 创建接口类型改为 `string | number`。
- [ ] 将返回值先 `String(id ?? '')`，再按 Long 规则归一化；成功后写回表单 ID 并加载附件。
- [ ] 请求 Vite 模块，预期 HTTP 200。

### Task 6: AI 辅助分析

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiSnapshotAnalysisRegistry.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiSnapshotExecutorService.java`
- Modify only if root cause requires: relevant analyzer/provider file under `service/ai/dashboard`

- [ ] 无历史快照时组装明确 `empty` 响应，不返回含义不清的 null。
- [ ] provider 与 executor 捕获异常时记录区块、provider、任务 ID 和异常堆栈，用户响应仍保持安全通用错误。
- [ ] 热替换后触发一次刷新，依据新日志修复首个真实根因，不做投机改造。

### Task 5B: 计划审批创建 ID

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/planApproval/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue`

- [ ] 创建接口类型改为 `string | number`。
- [ ] 创建成功条件改为将返回值转成字符串后校验正 Long，不再用 `typeof result === 'string'`。
- [ ] 请求 Vite 模块，预期 HTTP 200。

### Task 7: 状态与部署

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] 前端仅用 Vite HMR；不构建 nginx。
- [ ] 若 Task 6 修改 Java，执行跳过测试的 server package、构建 server 镜像并只重建 server。
- [ ] 核对 48080 health 为 HTTP 200/UP，数据容器 ID 与启动时间不变。
- [ ] 更新 MAT-008 至 MAT-012 的真实终态并提交。
