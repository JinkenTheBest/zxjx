# 06 API 设计规范

## 6.1 通用规范

项目模块复用 Yudao 后台接口前缀：

```text
/admin-api
```

统一返回使用 Yudao `CommonResult`，分页返回使用 `PageResult`。认证头：

```text
Authorization: Bearer <accessToken>
```

系统登录、用户、部门、角色、菜单、文件等基础能力沿用 Yudao 现有系统模块接口；本文只列项目 ERP 模块接口。

## 6.2 项目档案

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/admin-api/project/base/create` | `project:base:create` | 新增项目档案 |
| PUT | `/admin-api/project/base/update` | `project:base:update` | 修改项目档案 |
| DELETE | `/admin-api/project/base/delete?id=` | `project:base:delete` | 删除项目档案 |
| GET | `/admin-api/project/base/get?id=` | `project:base:query` | 项目详情，包含最新项目 AI 结果 |
| GET | `/admin-api/project/base/page` | `project:base:query` | 项目分页 |

## 6.3 工序与进度

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/admin-api/project/process-template/create` | `project:process-template:create` | 新增工序模板 |
| PUT | `/admin-api/project/process-template/update` | `project:process-template:update` | 修改工序模板 |
| DELETE | `/admin-api/project/process-template/delete?id=` | `project:process-template:delete` | 删除工序模板 |
| GET | `/admin-api/project/process-template/get?id=` | `project:process-template:query` | 工序模板详情 |
| GET | `/admin-api/project/process-template/page` | `project:process-template:query` | 工序模板分页 |
| POST | `/admin-api/project/process-task/generate-from-template` | `project:process-task:create` | 按模板生成项目工序 |
| GET | `/admin-api/project/process-task/page` | `project:process-task:query` | 项目工序分页 |
| GET | `/admin-api/project/process-task/get?id=` | `project:process-task:query` | 项目工序详情 |
| POST | `/admin-api/project/process-task/assign` | `project:process-task:update` | 分配工序责任部门和责任人 |
| POST | `/admin-api/project/process-task/start` | `project:process-task:update` | 工序开工 |
| POST | `/admin-api/project/process-task/pause` | `project:process-task:update` | 工序暂停 |
| POST | `/admin-api/project/process-task/finish` | `project:process-task:update` | 工序完工 |
| POST | `/admin-api/project/progress-record/create` | `project:progress-record:create` | 新增项目进度记录 |
| GET | `/admin-api/project/progress-record/timeline` | `project:progress-record:query` | 项目进度时间线 |

## 6.4 报工

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/work-report/get?id=` | `project:work-report:query` | PC 侧后端管理 API 报工详情 |
| GET | `/admin-api/project/work-report/page` | `project:work-report:query` | PC 侧后端管理 API 报工分页 |
| GET | `/admin-api/project/mobile/process-task/page` | 登录用户 | H5 我的工序 |
| GET | `/admin-api/project/mobile/process-task/get?id=` | 登录用户 | H5 我的工序详情 |
| POST | `/admin-api/project/mobile/work-report/create` | 登录用户 | H5 新增报工，后端强制使用当前用户和部门 |
| GET | `/admin-api/project/mobile/work-report/page` | 登录用户 | H5 我的报工分页 |
| GET | `/admin-api/project/mobile/work-report/get?id=` | 登录用户 | H5 我的报工详情 |
| POST | `/admin-api/project/mobile/work-report/photo/upload` | 登录用户 | H5 报工照片上传 |

### 6.4.1 相邻工序审核、分批验收、验收入库与合同

移动端使用 `/admin-api/project/mobile/*` 薄适配接口：Controller 只取得当前登录用户、映射稳定 DTO 并调用与 PC 端相同的领域/应用服务，不复制状态机、容量、库存或合同绑定规则。

#### 工序完成与相邻工序审核

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/admin-api/project/mobile/process-task/finish` | 登录用户且为工序负责人 | 唯一的工序完成命令；非末工序完成时同时创建下一工序负责人审核的交接记录，末工序直接完工并把订单推进到最终验收 |
| GET | `/admin-api/project/mobile/process-handover/page` | 登录用户 | 当前用户待审记录及其可见历史分页 |
| GET | `/admin-api/project/mobile/process-handover/get?id=` | 登录用户 | 交接审核详情；待审记录仅快照审核人可见 |
| POST | `/admin-api/project/mobile/process-handover/approve` | 当前快照审核人 | 通过上道工序，随后允许下道工序开工 |
| POST | `/admin-api/project/mobile/process-handover/reject` | 当前快照审核人 | 驳回上道工序，`reason` 必填，上道工序恢复为进行中 |

系统不提供独立的工序交接提交接口。`process-task/finish` 请求固定为：

| 字段 | 必填 | 说明 |
|---|---|---|
| `id` | 是 | 当前工序任务 ID |
| `attachmentUrls` | 否 | 非末工序交接附件；末工序不接受交接附件 |
| `remark` | 否 | 完工或交接备注，最多 500 字符 |

审核通过请求使用 `id`、可选 `remark`；审核驳回请求使用 `id` 和必填 `reason`。不存在 `/admin-api/project/mobile/process-handover/submit`。

#### 分批验收与验收来源入库

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/mobile/acceptance-record/capacity?projectId=` | 登录用户 | 返回订单数量、已验收 initial 批次数量、剩余可验收数量和验收进度 |
| GET | `/admin-api/project/mobile/acceptance-record/inbound-capacity?projectId=` | 登录用户 | 返回有效验收批次的合格数量、已确认入库数量和剩余可入库数量 |
| GET | `/admin-api/project/mobile/acceptance-record/page` | 登录用户 | 验收批次分页 |
| GET | `/admin-api/project/mobile/acceptance-record/get?id=` | 登录用户 | 验收批次详情 |
| POST | `/admin-api/project/mobile/product-inbound/create` | 登录用户 | 创建引用验收批次的成品入库草稿 |
| GET | `/admin-api/project/mobile/product-inbound/get?id=` | 登录用户 | 入库单及其验收来源详情 |
| POST | `/admin-api/project/mobile/product-inbound/confirm?id=` | 登录用户 | 原子校验剩余合格数量并确认入库、库存和流水 |

验收容量响应字段固定为 `projectId`、`productQty`、`acceptedQty`、`remainingQty`、`acceptanceStatus`。其中：

```text
acceptedQty = sum(未作废 initial 验收批次.batchQty)
remainingQty = productQty - acceptedQty
```

验收记录不提供独立创建接口。生产完成后先创建并提交验收申请，由验收人员处理已提交申请时填写 `qualifiedQty`、`unqualifiedQty` 和问题信息；申请处理服务在同一事务内生成验收记录。initial 批次累计不得超过 `productQty`；reinspection 必须关联同订单合法链上的来源验收申请与返工记录。

可入库批次响应字段固定为 `acceptanceRecordId`、`acceptanceNo`、`acceptanceType`、`acceptanceDate`、`status`、`result`、`qualifiedQty`、`inboundQty`、`availableQty`：

```text
inboundQty = sum(引用该验收批次且状态为 confirmed 的入库明细.qty)
availableQty = qualifiedQty - inboundQty
```

入库明细必须显式传 `acceptanceRecordId`；确认时服务重新加锁计算容量，页面查询值不作为写入依据。

#### 合同与订单归集

PC 管理接口和 H5 薄适配接口分别使用 `/admin-api/project/contract/*` 与 `/admin-api/project/mobile/contract/*`，命令语义一致：

| 方法 | H5 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/mobile/contract/page` | 登录用户 | 合同分页 |
| GET | `/admin-api/project/mobile/contract/get?id=` | 登录用户 | 合同详情和当前数据范围内关联订单 ID |
| POST | `/admin-api/project/mobile/contract/create` | 登录用户 | 新建合同；`contractNo` 手动输入、必填且租户内唯一，附件可选 |
| PUT | `/admin-api/project/mobile/contract/update?id=` | 登录用户 | 修改合同元数据 |
| PUT | `/admin-api/project/mobile/contract/void?id=` | 登录用户 | 作废合同；合同编号不可复用 |
| PUT | `/admin-api/project/mobile/contract/bind` | 登录用户 | 将一个未归集订单绑定到合同 |
| PUT | `/admin-api/project/mobile/contract/unbind` | 登录用户 | 将订单移出合同，`projectId`、`reason` 必填 |
| PUT | `/admin-api/project/mobile/contract/transfer` | 登录用户 | 将订单转移到目标合同，`projectId`、`targetContractId`、`reason` 必填 |

合同响应字段固定为 `id`、`contractNo`、`attachmentUrls`、`status`、`remark`、`customData`、`projectIds`、`createTime`、`updateTime`。一个合同可对应多个订单，一个订单同一时刻最多属于一个合同。合同不承载费用、成本、收入、回款、利润或利润率汇总；所有财务事实、台账和盈利计算继续按订单 `projectId` 归集，合同绑定、移出、转移和作废均不得修改它们。

#### 业务错误响应

业务校验失败继续使用 HTTP 200 的 Yudao `CommonResult`，由非零 `code` 和明确 `message` 显性返回；认证失败仍使用 HTTP 401。H5 不得把非零业务码当成功处理。

| code | 场景 |
|---:|---|
| `1050100213` | 当前用户不是该交接记录的快照审核人 |
| `1050100214` | 交接审核状态不允许当前动作 |
| `1050100215` | 驳回原因为空 |
| `1050100216` | 同一工序已存在待审交接记录 |
| `1050400304` | 验收批次数量关系不合法 |
| `1050400305` | initial 批次累计超过订单可验收数量 |
| `1050400307` | 复验或其他验收可用数量不足 |
| `1050200305` | 入库引用的验收批次不合法 |
| `1050200306` | 验收批次剩余合格数量不足 |
| `1050401101` | 合同编号已存在 |
| `1050401102` | 合同状态不允许当前动作 |
| `1050401103` | 订单已绑定其他合同，必须使用 transfer |
| `1050401104` | 移出或转移原因为空 |

## 6.5 物料、库存、成本、回款

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/admin-api/project/material/create` | `project:material:create` | 新增物料档案 |
| PUT | `/admin-api/project/material/update` | `project:material:update` | 修改物料档案 |
| DELETE | `/admin-api/project/material/delete?id=` | `project:material:delete` | 删除物料档案 |
| GET | `/admin-api/project/material/get?id=` | `project:material:query` | 物料详情 |
| GET | `/admin-api/project/material/page` | `project:material:query` | 物料分页 |
| POST | `/admin-api/project/material-requisition/create` | `project:material-requisition:create` | 新增领料申请草稿 |
| PUT | `/admin-api/project/material-requisition/update` | `project:material-requisition:update` | 修改领料申请草稿 |
| DELETE | `/admin-api/project/material-requisition/delete?id=` | `project:material-requisition:delete` | 删除领料申请草稿 |
| POST | `/admin-api/project/material-requisition/submit?id=` | `project:material-requisition:update` | 提交领料申请进入 BPM |
| POST | `/admin-api/project/material-requisition/change?id=` | `project:material-requisition:update` | 撤回/取消旧流程并提交新版本 |
| GET | `/admin-api/project/material-requisition/get?id=` | `project:material-requisition:query` | 领料申请详情 |
| GET | `/admin-api/project/material-requisition/version-chain?id=` | `project:material-requisition:query` | 领料申请版本链 |
| GET | `/admin-api/project/material-requisition/page` | `project:material-requisition:query` | 领料申请分页 |
| GET | `/admin-api/project/mobile/material-requisition/page` | 登录用户 | H5 我的领料申请分页 |
| GET | `/admin-api/project/mobile/material-requisition/get?id=` | 登录用户 | H5 我的领料申请详情 |
| POST | `/admin-api/project/mobile/material-requisition/create` | 登录用户 | H5 新增我的领料申请草稿，后端强制使用当前申请人和部门 |
| POST | `/admin-api/project/mobile/material-requisition/submit` | 登录用户 | H5 提交我的领料申请进入 BPM |
| GET | `/admin-api/project/mobile/material-requisition/version-chain?id=` | 登录用户 | H5 我的领料申请版本链 |
| GET | `/admin-api/project/stock-ledger/page` | `project:stock-ledger:query` | 库存流水分页，只读 |
| POST | `/admin-api/project/cost-apply/create` | `project:cost-apply:create` | 新增费用申请草稿 |
| PUT | `/admin-api/project/cost-apply/update` | `project:cost-apply:update` | 修改费用申请草稿 |
| DELETE | `/admin-api/project/cost-apply/delete?id=` | `project:cost-apply:delete` | 删除费用申请草稿 |
| POST | `/admin-api/project/cost-apply/submit?id=` | `project:cost-apply:update` | 提交费用申请进入 BPM |
| POST | `/admin-api/project/cost-apply/change?id=` | `project:cost-apply:update` | 撤回/取消旧流程并提交新版本 |
| GET | `/admin-api/project/cost-apply/get?id=` | `project:cost-apply:query` | 费用申请详情 |
| GET | `/admin-api/project/cost-apply/version-chain?id=` | `project:cost-apply:query` | 费用申请版本链 |
| GET | `/admin-api/project/cost-apply/page` | `project:cost-apply:query` | 费用申请分页 |
| GET | `/admin-api/project/mobile/cost-apply/page` | 登录用户 | H5 我的费用申请分页 |
| GET | `/admin-api/project/mobile/cost-apply/get?id=` | 登录用户 | H5 我的费用申请详情 |
| POST | `/admin-api/project/mobile/cost-apply/create` | 登录用户 | H5 新增我的费用申请草稿，后端强制使用当前申请人和部门 |
| POST | `/admin-api/project/mobile/cost-apply/submit` | 登录用户 | H5 提交我的费用申请进入 BPM |
| GET | `/admin-api/project/mobile/cost-apply/version-chain?id=` | 登录用户 | H5 我的费用申请版本链 |
| GET | `/admin-api/project/cost-ledger/page` | `project:cost-ledger:query` | 成本台账分页，只读 |
| POST | `/admin-api/project/receipt-record/create` | `project:receipt-record:create` | 新增回款记录草稿 |
| PUT | `/admin-api/project/receipt-record/update` | `project:receipt-record:update` | 修改回款记录草稿 |
| DELETE | `/admin-api/project/receipt-record/delete?id=` | `project:receipt-record:delete` | 删除回款记录草稿 |
| GET | `/admin-api/project/receipt-record/get?id=` | `project:receipt-record:query` | 回款记录详情 |
| GET | `/admin-api/project/receipt-record/page` | `project:receipt-record:query` | 回款记录分页 |

采购确认和财务确认属于 BPM 审批流程内节点，不提供流程外 `/confirm` 接口。同一个费用申请或领料申请版本只能提交 BPM 一次；变更必须撤回或取消当前流程，生成新版本后重新提交。

## 6.6 审批中心

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/approval/task/todo-page` | `project:approval:query` | 我的待办 |
| GET | `/admin-api/project/approval/task/done-page` | `project:approval:query` | 我的已办 |
| GET | `/admin-api/project/approval/task/detail` | `project:approval:query` | 审批详情，含 BPM 历史、版本链和最新 AI 结果 |
| PUT | `/admin-api/project/approval/task/approve` | `project:approval:update` | 审批通过 |
| PUT | `/admin-api/project/approval/task/reject` | `project:approval:update` | 审批驳回 |

## 6.7 看板与报表

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/dashboard/summary` | `project:dashboard:query` | 首页汇总 |
| GET | `/admin-api/project/dashboard/project-progress` | `project:dashboard:query` | 项目进度 |
| GET | `/admin-api/project/dashboard/project-status` | `project:dashboard:query` | 项目状态分布 |
| GET | `/admin-api/project/dashboard/project-rank` | `project:dashboard:query` | 项目进度排行 |
| GET | `/admin-api/project/dashboard/profit-rank` | `project:dashboard:query` | 项目利润排行 |
| GET | `/admin-api/project/dashboard/cost-structure` | `project:dashboard:query` | 成本结构 |
| GET | `/admin-api/project/dashboard/receipt-trend` | `project:dashboard:query` | 回款趋势 |
| GET | `/admin-api/project/dashboard/warning-list` | `project:dashboard:query` | 库存预警 |
| GET | `/admin-api/project/dashboard/work-hours` | `project:dashboard:query` | 工时统计 |
| GET | `/admin-api/project/dashboard/material` | `project:dashboard:query` | 领料统计 |
| GET | `/admin-api/project/dashboard/expense` | `project:dashboard:query` | 费用统计 |
| GET | `/admin-api/project/dashboard/overdue-projects` | `project:dashboard:query` | 逾期项目 |
| GET | `/admin-api/project/dashboard/ai-insights` | `project:dashboard:query` | AI 洞察汇总 |
| GET | `/admin-api/project/report/def/page` | `project:report-def:query` | 报表定义分页 |
| POST | `/admin-api/project/report/def/create` | `project:report-def:create` | 新增报表定义 |
| PUT | `/admin-api/project/report/def/update` | `project:report-def:update` | 修改报表定义 |
| POST | `/admin-api/project/report/query` | `project:report:query` | 报表运行时查询 |
| POST | `/admin-api/project/report/export` | `project:report:export` | 报表导出 |

## 6.8 配置中心

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/admin-api/project/form/get` | `project:config:query` | 按对象和场景读取表单配置 |
| GET | `/admin-api/project/list-view/get` | `project:config:query` | 按对象和场景读取列表配置 |
| POST/PUT/DELETE/GET | `/admin-api/project/object-def/*` | `project:object-def:*` | 对象定义管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/field-def/*` | `project:field-def:*` | 字段定义管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/field-permission/*` | `project:field-permission:*` | 字段权限管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/form-def/*` | `project:form-def:*` | 表单定义管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/form-group-def/*` | `project:form-group-def:*` | 表单分组管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/form-field-def/*` | `project:form-field-def:*` | 表单字段管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/list-view-def/*` | `project:list-view-def:*` | 列表视图管理 |
| POST/PUT/DELETE/GET | `/admin-api/project/list-column-def/*` | `project:list-column-def:*` | 列表列管理 |

## 6.9 AI

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/admin-api/project/ai/task/create` | `project:ai:analyze` | 创建 AI 分析任务 |
| GET | `/admin-api/project/ai/task/get?id=` | `project:ai:query` | AI 任务详情 |
| GET | `/admin-api/project/ai/task/page` | `project:ai:query` | AI 任务分页 |
| GET | `/admin-api/project/ai/result/latest` | `project:ai:query` | 最新 AI 结果 |
| GET | `/admin-api/project/ai/result/page` | `project:ai:query` | AI 结果分页 |
| POST | `/admin-api/project/ai/analyze/project` | `project:ai:analyze` | 项目风险规则分析 |
| POST | `/admin-api/project/ai/analyze/cost-apply` | `project:ai:analyze` | 费用申请规则分析 |
| POST | `/admin-api/project/ai/analyze/requisition` | `project:ai:analyze` | 领料申请规则分析 |
| POST | `/admin-api/project/ai/analyze/inventory` | `project:ai:analyze` | 库存规则分析 |
| POST | `/admin-api/project/ai/analyze/report` | `project:ai:analyze` | 报表规则摘要 |
| POST | `/admin-api/project/ai/feedback` | `project:ai:feedback` | AI 结果反馈 |
| GET | `/admin-api/project/ai/feedback/list` | `project:ai:query` | AI 结果反馈列表 |
| POST/PUT/DELETE/GET | `/admin-api/project/ai/rule/*` | `project:ai-rule:*` | AI 规则管理 |

当前 AI 分析为确定性规则引擎和已存结果展示；向量存储使用 PostgreSQL + pgvector 边界，模型提供方、检索策略和聊天编排尚未接入。
