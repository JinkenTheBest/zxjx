# 二期前端页面、表单、列表与详情字段清单

核对日期：2026-09-22。字段规则按UI编号对照需求章节和PH2任务，完整覆盖矩阵见文末附录D。范围：当前项目PC/H5源码＋二期需求。本文件独立于任务清单，只描述页面与字段，不改变任务状态，不代表已实现。

依据：[需求文档](superpowers/specs/2026-09-17-new-requirements-assessment.md)、[二期任务清单](PHASE2_DEVELOPMENT_TASKS.md)、当前前端Vue模板/接口类型及H5路由。若任务建议与已确认需求不同，以需求和用户后续确认优先。

2026-10-21维护范围确认：移动端仅维护`mobile-uni`的H5与微信小程序；旧`mobile-h5`弃用。本文件列出的旧H5文件是迁移前字段基线，后续新增/调整字段及按钮同步到uni-app双端，旧H5不再作为开发或验收对象。

2026-11-03 PC菜单补充：移除“三方登录”分支及其三方应用/用户子菜单，保留正常用户管理。仅收敛菜单展示，不物理删除后台原数据。

2026-11-09 PC左侧菜单补充（PH2-091）：移除“项目物料”导航入口；经营驾驶舱独立置顶，其余按项目经营、申请审批、生产协作、仓库库存、财务成本、系统设置归类。生产协作保留工序、质量、外协子分类，系统设置汇集组织权限、流程配置及智能配置。财务支出分类、原页面路由、权限及后台菜单数据不变，仅对已有授权导航整理，不显示空分类；移动端功能目录不在本次左侧菜单调整范围。

## 阅读方式

**2026-10-29范围更新：**用户取消PH2-064、PH2-066移动端开发和验收。下文UI14～20及页面26的PC规则保持，旧移动映射仅作历史对照；本轮移动字段完整性排除这两个包，不删除既有移动领料等已实现能力，也不扩大为取消其他移动任务。

- 每个模块先写页面组成，再给“二期字段与处理规则”，最后逐文件列“当前代码已有字段”；后者涵盖筛选、表单、表格、详情和H5，避免把已有内容遗漏或误算成新增。
- **已有保留**：现有字段继续使用；**调整**：字段已有但控件/权限/计算/显示条件变；**新增**：需要新增业务字段或展示；**移除**：本期不再输入或展示，未授权物理删数据；**展示建议**：为呈现已确认业务提出的布局，不当作额外必填业务；红色表示待确认。
- 新字段的英文名若标“建议”，只是接口契约建议，当前代码并不存在。未明确新必填约束的旧字段沿现有校验，不把所有字段一律必填。
- “当前代码已有字段”以源码为证据，不等于实际账号能访问，也不表示现有逻辑已满足二期。PC菜单依赖后台权限，未凭文件路径假定真实菜单URL；H5路由另见文末。
- 本期新建客户、公司成本、月费、运费等PC页面；已有H5业务同步改字段。未确认的全新H5管理页面不自动纳入范围；小程序已按uni-app迁移纳入二期；当前H5字段及已确认二期规则作为新端依据，迁移映射见附录E。
- 已有自定义字段按当前配置动态展示，不能在静态文档伪造所有租户自定义列。状态/人员/日期等系统字段只读，不让用户手工填写内部ID。

## 页面目录

| 序号 | 模块/页面组 |
|---|---|
| 01 | [客户档案与客户详情（新增）](#page-01) |
| 02 | [项目档案：列表、表单、详情](#page-02) |
| 03 | [维修普通工费（新增项目详情区）](#page-03) |
| 04 | [技术准备](#page-04) |
| 05 | [工序模板](#page-05) |
| 06 | [工序记录、生成工序与改派](#page-06) |
| 07 | [改派历史](#page-07) |
| 08 | [数量报工](#page-08) |
| 09 | [初验申请：加工自动、维修分批](#page-09) |
| 10 | [质检处理与验收记录](#page-10) |
| 11 | [返工记录与返工完成](#page-11) |
| 12 | [采购申请与计划列表](#page-12) |
| 13 | [审批中心：采购节点定价](#page-13) |
| 14 | [仓库档案（条件新增）](#page-14) |
| 15 | [物料档案及分仓库存](#page-15) |
| 16 | [入库统一列表与验收入库](#page-16) |
| 17 | [采购入库表单与详情](#page-17) |
| 18 | [领料申请、列表与详情](#page-18) |
| 19 | [库存流水与物料批次详情](#page-19) |
| 20 | [红冲与调价记录（新增展示/操作区）](#page-20) |
| 21 | [外协订单与虚拟发出](#page-21) |
| 22 | [外协返回与对账](#page-22) |
| 23 | [财务：月度费用（新增）](#page-23) |
| 24 | [财务：公司成本（新增）](#page-24) |
| 25 | [财务：运费（新增）](#page-25) |
| 26 | [发货/成品出库与技术资料](#page-26) |
| 27 | [成本流水与项目费用详情](#page-27) |
| 28 | [经营报表与驾驶舱](#page-28) |
| 29 | [关联页面中既有字段保留范围](#page-29) |

<a id="page-01"></a>

## 01. 客户档案与客户详情（新增）

PC新增客户列表、新增/编辑弹窗、客户详情。详情分基本信息、经营汇总、所属项目三块。H5客户管理新入口尚未确认，不自动扩展。

### 二期字段与处理规则

本页对照：[需求§1](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI01-001 | 表单/列表/详情 | 客户名称 | 新增 | 建议customerName | 文本；必填；可编辑 | 同名禁止保存；不增加联系人、电话、地址 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-002 | 表单/列表/详情 | 客户创建日期 | 新增 | 建议customerDate | 日期；必填；默认当天；可编辑 | 业务日期与系统创建时间分开 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-003 | 筛选 | 客户名称 | 新增展示建议 | 客户档案查询 | 文本；选填 | 用于检索；不是新增档案字段 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-004 | 详情汇总 | 订单数/项目数 | 新增 | 项目计数 | 只读 | 订单就是项目，不另建销售订单 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-005 | 详情汇总 | 项目成本合计 | 新增 | 项目有效成本汇总 | 金额；只读 | 客户下当前所属项目成本之和 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-006 | 详情汇总 | 项目利润合计 | 新增 | 项目利润汇总 | 金额；只读 | 沿用已收金额减项目成本再汇总 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-007 | 详情项目表 | 项目编号、名称、类型、状态 | 新增展示 | 既有项目字段 | 只读；名称可进入项目详情 | 只展示有数据权限的所属项目 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-008 | 详情项目表 | 产品名称、数量、单位 | 新增展示 | productName/productQty/productUnit | 只读 | 复用现有项目数据 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |
| UI01-009 | 详情项目表 | 项目成本、已收金额、利润 | 新增展示 | totalCostAmount/receivedAmount/profitAmount | 金额；只读 | 不将合同额直接当利润收入 | [§1](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004)、[PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005)、[PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) |

**按钮与交互：** 新增、编辑、详情；客户财务不另设授权。项目改挂后列表及过去月份统计随项目迁移。

客户ID由系统维护，不作为用户手填字段。新页面列布局为本次拆分建议，业务字段来自已确认需求。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-02"></a>

## 02. 项目档案：列表、表单、详情

沿用现有项目页、创建/编辑表单、详情抽屉；列表保留项目编号/名称/客户/产品/数量/验收数量与进度/状态/合同归集状态。详情保留项目与产品、经营与计划、费用明细等。

### 二期字段与处理规则

本页对照：[需求§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI02-001 | 筛选/表单 | 客户名称 | 调整 | 现customerName；新增customerId关联 | 客户选择；表单必选；可改挂 | 保存稳定客户ID，不能继续只存自由文本 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-002 | 列表/详情 | 客户名称 | 调整 | 当前客户档案名称 | 只读；关联客户详情 | 改挂后历史统计归新客户，改名同步回显 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-003 | 表单 | 项目名称、项目类型、产品数量 | 已有保留 | projectName/projectType/productQty | 沿现有必填校验 | 类型区分加工与维修，不新增第三类 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-004 | 表单 | 项目类型、产品数量 | 2026-11-20 用户确认 | projectType/productQty | 新建必填，项目创建后只读 | PC、H5、小程序更新时省略两项，后端拒绝修改并兼容旧客户端提交等值 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-096](PHASE2_DEVELOPMENT_TASKS.md#ph2-096) |
| UI02-005 | 表单 | 产品名称、规格型号、单位、项目金额 | 已有保留 | productName/specModel/productUnit/contractAmount | 沿当前表单校验 | 金额不代替项目实际利润收入 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-006 | 表单 | 开工日期、计划完工、自定义字段、备注 | 已有保留 | startDate/planFinishDate/customData/remark | 沿现有逻辑 | 不是本次新增字段 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-012 | 新建/编辑/详情 | 回厂日期 | 新增 | returnToFactoryDate | 年月日，选填，默认空，可修改和清空 | PC、uni-app H5及小程序同步；不参与状态和成本计算 | 2026-10-10用户确认 | [PH2-074](PHASE2_DEVELOPMENT_TASKS.md#ph2-074) |
| UI02-007 | 列表/详情 | 项目状态 | 调整 | status | 只读 | 维修新增直接开始；加工沿原流转；无手动回退 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-008 | 详情 | 累计工时 | 移除展示 | totalWorkHours | 不再展示工时指标 | 改为相关工序数量与进度，不能将不同工序产量简单当产品完成量相加 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-009 | 详情费用 | 工时列 | 移除展示 | workHours | 删除工时展示 | 固定工费显示实际金额和业务来源 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-010 | 详情 | 实际工费合计 | 新增展示 | 工序/追加/维修/返工有效人工成本 | 只读 | 不等于各个月份分摊基数累加 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI02-011 | 维修详情 | 普通工费记录、普通工费锁定提示 | 新增 | 维修工费记录/首批验收状态 | 按权限显示录入按钮 | 第一批提交即锁整个项目 | [§1、2、5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006)、[PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |

**按钮与交互：** 保留现有项目新增/编辑/查看；项目类型和产品数量创建后只读；维修不显示加工模板生成入口。费用滞后仍可通过各自入口入账，不增加项目状态回退按钮。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目编号 | queryParams.projectCode | [index.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L39) |
| 筛选 | 项目名称 | queryParams.projectName | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L42) |
| 筛选 | 客户名称 | queryParams.customerName | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L45) |
| 筛选 | 项目状态 | queryParams.status | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L48) |
| 表列/明细列 | 项目编号 | projectCode | [index.vue:72](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L72) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:73](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L73) |
| 表列/明细列 | 客户名称 | customerName | [index.vue:74](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L74) |
| 表列/明细列 | 产品 | productName | [index.vue:75](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L75) |
| 表列/明细列 | 数量 | productQty | [index.vue:76](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L76) |
| 表列/明细列 | 验收合格数量 | acceptedQualifiedQty | [index.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L79) |
| 表列/明细列 | 验收进度 | acceptanceProgressPercent | [index.vue:82](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L82) |
| 表列/明细列 | 状态 | status | [index.vue:85](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L85) |
| 表列/明细列 | 合同归集状态 | contractId | [index.vue:88](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L88) |
| 表列/明细列 | 操作 | id | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L91) |
| 表单 | 项目名称 | createForm.projectName | [index.vue:195](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L195) |
| 表单 | 项目类型 | createForm.projectType | [index.vue:198](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L198) |
| 表单 | 客户名称 | createForm.customerName | [index.vue:203](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L203) |
| 表单 | 产品名称 | createForm.productName | [index.vue:206](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L206) |
| 表单 | 规格型号 | createForm.specModel | [index.vue:209](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L209) |
| 表单 | 产品数量 | createForm.productQty | [index.vue:213](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L213) |
| 表单 | 单位 | createForm.productUnit | [index.vue:216](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L216) |
| 表单 | 开工日期 | createForm.startDate | [index.vue:226](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L226) |
| 表单 | 计划完工日期 | createForm.planFinishDate | [index.vue:229](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L229) |
| 表单 | 项目金额 | createForm.contractAmount | [index.vue:232](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L232) |
| 表单 | 自定义字段 | createForm.customData, customFieldsValid | [index.vue:247](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L247) |
| 表单 | 备注 | createForm.remark | [index.vue:250](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L250) |
| 详情卡 | 项目编号 | {{ detail.projectCode }} | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L136) |
| 详情卡 | 项目名称 | {{ detail.projectName }} | [index.vue:137](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L137) |
| 详情卡 | 项目类型 | {{ getProjectTypeLabel(detail.projectType) }} | [index.vue:138](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L138) |
| 详情卡 | 客户名称 | {{ detail.customerName &#124;&#124; '-' }} | [index.vue:139](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L139) |
| 详情卡 | 负责人 | {{ formatBusinessName(detail.ownerUserName, detail.ownerUserId) }} | [index.vue:140](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L140) |
| 详情卡 | 所属部门 | {{ formatBusinessName(detail.ownerDeptName, detail.ownerDeptId) }} | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L141) |
| 详情卡 | 产品名称 | {{ detail.productName &#124;&#124; '-' }} | [index.vue:142](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L142) |
| 详情卡 | 规格型号 | {{ detail.specModel &#124;&#124; '-' }} | [index.vue:143](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L143) |
| 详情卡 | 产品数量 | {{ formatDecimalDisplay(detail.productQty) }} {{ detail.productUnit &#124;&#124; '' }} | [index.vue:144](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L144) |
| 详情卡 | 创建时间 | {{ formatDateTime(detail.createTime) }} | [index.vue:145](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L145) |
| 详情卡 | 已收金额 | {{ formatDecimalDisplay(detail.receivedAmount, '-') }} | [index.vue:151](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L151) |
| 详情卡 | 总成本 | {{ formatDecimalDisplay(detail.totalCostAmount, '-') }} | [index.vue:152](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L152) |
| 详情卡 | 累计工时 | {{ formatDecimalDisplay(detail.totalWorkHours, '0') }} 小时 | [index.vue:153](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L153) |
| 详情卡 | 开工日期 | {{ formatDate(detail.startDate) }} | [index.vue:154](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L154) |
| 详情卡 | 计划完工 | {{ formatDate(detail.planFinishDate) }} | [index.vue:155](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L155) |
| 详情卡 | 实际完工 | {{ formatDate(detail.finishDate) }} | [index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L156) |
| 详情卡 | 项目状态 | {{ getProjectStatusLabel(detail.status) }} | [index.vue:157](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L157) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L63) |
| 概览卡 | 项目金额 | {{ formatDecimalDisplay(detail.contractAmount, '-') }} | [index.vue:129](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L129) |
| 概览卡 | 验收进度 | {{ formatDecimalDisplay(detail.acceptanceProgressPercent, '—') }}%&lt;/strong&gt;&lt;small&gt;{{ getProjectStatusLabel(detail.status) }}&lt;/small&gt;&lt;/article&gt;             &lt;article&gt;&lt;span&gt;回款利润&lt;/span&gt;&lt;strong&gt;{{ formatDecimalDisplay(detail.profitAmount, '-') }} | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L130) |
| 概览卡 | 已收金额 | {{ formatDecimalDisplay(derivedFields.receivedAmount, '-') }} | [index.vue:237](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L237) |
| 概览卡 | 总成本 | {{ formatDecimalDisplay(derivedFields.totalCostAmount, '-') }} | [index.vue:238](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L238) |
| 概览卡 | 回款利润 | {{ formatDecimalDisplay(derivedFields.profitAmount, '-') }} | [index.vue:239](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L239) |
| 概览卡 | 回款利润率 | {{ derivedFields.profitRate === '' ? '-' : `${formatDecimalDisplay(derivedFields.profitRate, '-', 2)}%` }} | [index.vue:240](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue#L240) |

**PC：** [ProjectExpenseDetails.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表列/明细列 | 发生日期 | occurDate | [ProjectExpenseDetails.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L16) |
| 表列/明细列 | 费用类型 | costType | [ProjectExpenseDetails.vue:19](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L19) |
| 表列/明细列 | 业务来源 | sourceType, sourceNo, sourceDescription, sourceId | [ProjectExpenseDetails.vue:22](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L22) |
| 表列/明细列 | 金额（元） | sourceType, costType, amount | [ProjectExpenseDetails.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L29) |
| 表列/明细列 | 工时（小时） | sourceType, costType, workHours | [ProjectExpenseDetails.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L32) |
| 概览卡 | 项目总成本 | {{ formatDecimalDisplay(totalCostAmount, '—') }} | [ProjectExpenseDetails.vue:6](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L6) |
| 概览卡 | 累计工时 | {{ formatDecimalDisplay(totalWorkHours, '—') }} | [ProjectExpenseDetails.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L7) |

**H5：** [ProjectsPage.vue](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 项目名称 | form.projectName | [ProjectsPage.vue:74](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L74) |
| H5表单 | 项目类型 | form.projectType | [ProjectsPage.vue:75](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L75) |
| H5表单 | 客户名称 | form.customerName | [ProjectsPage.vue:83](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L83) |
| H5表单 | 产品名称 | form.productName | [ProjectsPage.vue:84](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L84) |
| H5表单 | 规格型号 | form.specModel | [ProjectsPage.vue:85](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L85) |
| H5表单 | 产品数量 | form.productQty | [ProjectsPage.vue:86](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L86) |
| H5表单 | 产品单位 | form.productUnit | [ProjectsPage.vue:93](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L93) |
| H5表单 | 合同金额 | form.contractAmount | [ProjectsPage.vue:97](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L97) |
| H5表单 | 开工日期 | form.startDate | [ProjectsPage.vue:98](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L98) |
| H5表单 | 计划完工 | form.planFinishDate | [ProjectsPage.vue:99](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L99) |
| H5表单 | 备注 | form.remark | [ProjectsPage.vue:103](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L103) |
| 详情卡 | 客户 | {{ row.customerName &#124;&#124; '—' }} | [ProjectsPage.vue:33](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L33) |
| 详情卡 | 产品 | {{ row.productName &#124;&#124; '—' }} | [ProjectsPage.vue:34](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L34) |
| 概览卡 | 验收合格 | {{ formatDisplayNumber(row.acceptedQualifiedQty ?? '—') }} | [ProjectsPage.vue:38](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L38) |
| 动态详情定义 | 项目编号 | d.projectCode | [ProjectsPage.vue:286](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L286) |
| 动态详情定义 | 项目类型 | d.projectType === 'PROCESS' ? '制作' : '维修' | [ProjectsPage.vue:287](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L287) |
| 动态详情定义 | 客户 | d.customerName | [ProjectsPage.vue:288](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L288) |
| 动态详情定义 | 产品 | d.productName | [ProjectsPage.vue:289](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L289) |
| 动态详情定义 | 型号 | d.specModel | [ProjectsPage.vue:290](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L290) |
| 动态详情定义 | 数量 | `${formatDisplayNumber(d.productQty)} ${d.productUnit &#124;&#124; ''}` | [ProjectsPage.vue:291](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L291) |
| 动态详情定义 | 验收合格 | formatDisplayNumber(d.acceptedQualifiedQty) | [ProjectsPage.vue:292](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L292) |
| 动态详情定义 | 验收进度 | `${formatDisplayNumber(d.acceptanceProgressPercent)}%` | [ProjectsPage.vue:293](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L293) |
| 动态详情定义 | 状态 | statusLabel(d.status) | [ProjectsPage.vue:294](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L294) |
| 动态详情定义 | 负责人 | d.ownerUserName | [ProjectsPage.vue:295](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L295) |
| 动态详情定义 | 部门 | d.ownerDeptName | [ProjectsPage.vue:296](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L296) |
| 动态详情定义 | 合同金额 | formatDisplayNumber(d.contractAmount) | [ProjectsPage.vue:297](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L297) |
| 动态详情定义 | 已收金额 | formatDisplayNumber(d.receivedAmount) | [ProjectsPage.vue:298](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L298) |
| 动态详情定义 | 总成本 | formatDisplayNumber(d.totalCostAmount) | [ProjectsPage.vue:299](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L299) |
| 动态详情定义 | 回款利润 | formatDisplayNumber(d.profitAmount) | [ProjectsPage.vue:300](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L300) |
| 动态详情定义 | 回款利润率 | d.profitRate == null &#124;&#124; d.profitRate === '' ? '—' : `${formatDisplayNumber(d.profitRate, '—', 2)}%` | [ProjectsPage.vue:301](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L301) |
| 动态详情定义 | 累计工时 | formatDisplayNumber(d.totalWorkHours) | [ProjectsPage.vue:302](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L302) |
| 动态详情定义 | 开工日期 | formatDisplayDate(d.startDate) | [ProjectsPage.vue:303](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L303) |
| 动态详情定义 | 计划完工 | formatDisplayDate(d.planFinishDate) | [ProjectsPage.vue:304](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L304) |
| 动态详情定义 | 完工日期 | formatDisplayDate(d.finishDate) | [ProjectsPage.vue:305](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L305) |
| 动态详情定义 | 备注 | d.remark | [ProjectsPage.vue:306](../mobile-h5/src/views/projectBusiness/ProjectsPage.vue#L306) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。


<a id="page-03"></a>

## 03. 维修普通工费（工序独立页面）

2026-11-09用户补充（PH2-092）：PC及uni-app新增表单按部门、负责人、金额、费用日期录入。新增记录必填ownerDeptId/ownerUserId；工费归所选负责人，operatorUserId仍为真实录入人；记录同时展示部门、负责人和录入人。部门及人员启用、负责人属于所选部门由后端校验。历史记录不回填新增字段，展示“历史未记录”，原金额/费用日期/项目范围/首次验收锁定规则保持。

2026-10-10用户确认（PH2-075）：PC入口移到“工序 → 维修工费”，选择维修项目后展示记录、只读合计及新增弹窗。uni-app H5与小程序已有独立列表、详情、表单，同步移至工序分组。项目详情保留只读记录，移除新增操作。沿用原录入权限和首次验收锁定规则。

### 二期字段与处理规则

本页对照：[需求§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI03-001 | 表单/详情 | 项目编号、项目名称 | 新增展示 | 当前维修项目 | 自动回显；不可改 | 只允许维修项目 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI03-002 | 表单/列表 | 工费金额 | 新增 | 建议amount | 金额输入；必填 | 每次新增累计，重复提交不累计两次 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI03-003 | 表单/列表 | 工费日期 | 新增 | 建议feeDate | 日期；必填；默认当天 | 只能当天及以后；选择未来不延迟已符合条件的实际成本合计 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI03-004 | 列表/详情 | 记录人、记录时间 | 新增展示 | 系统审计字段 | 只读 | 区别所填费用日期与系统操作时间 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI03-005 | 详情 | 普通工费累计 | 新增展示 | 有效记录合计 | 只读 | 不含虚构工序、不重复计算返工 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI03-006 | 详情 | 录入锁定状态 | 新增展示 | 首次验收提交事实 | 只读提示 | 验收只提交一部分也锁全部普通工费 | [§2、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009)、[PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |

**按钮与交互：** 有权限新增；首批验收后关闭新增。普通工费补录、作废、修改业务均未批准，不擅自添加。

人员归属沿现有人员权限口径，不将额外“任意选收款人”设为已确认新字段；若需独立工费归属人选择，实施前核对。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-04"></a>

## 04. 技术准备

保留技术准备列表、表单、详情与图纸文件表；沿现有保存即确认，附件编辑沿现有权限。

### 二期字段与处理规则

本页对照：[需求§3](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI04-001 | 表单 | 项目选择 | 已有调整 | projectId | 必选；编辑保持原绑定 | 选择已准备项目按原禁选规则 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-002 | 表单/详情 | 项目编号、名称、类型、客户、数量 | 新增回显 | 项目查询返回字段 | 只读 | 切换项目同步清空/刷新，不能手填覆盖项目属性 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-003 | 表单/详情 | 技术准备单号、技术负责人 | 已有保留 | prepareNo/technicalOwnerUserId | 沿现有规则 | 负责人显示名称，提交ID | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-004 | 表单/详情 | 图纸文件、图纸说明 | 已有保留 | 附件及drawingDescription | 沿现有上传校验 | 修改后其他业务读取最新版本 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-005 | 表单/详情 | 工艺要求、技术要求、安全要求 | 已有保留 | processRequirement/technicalRequirement/safetyRequirement | 沿现有规则 | 不因二期新增重复一套内容 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-006 | 表单/详情 | 自定义字段、备注 | 已有保留 | customData/remark | 沿现有规则 | 附件更新保留操作记录 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |
| UI04-007 | 详情/质检/发货 | 最新技术资料 | 新增共用展示 | 同项目技术准备记录 | 只读文件链接 | 仅该项目有技术准备才展示，不保存快照副本 | [§3](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011)、[PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) |

**按钮与交互：** 保存、编辑沿原权限；维修技术准备存在与否不影响维修项目开始/验收/发货。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 技术准备单号 | queryParams.prepareNo | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L28) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L31) |
| 表列/明细列 | 准备单 | id, prepareNo | [index.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L51) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:56](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L56) |
| 表列/明细列 | 图纸 | id | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L59) |
| 表列/明细列 | 工艺要求 | processRequirement | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L65) |
| 表列/明细列 | 技术要求 | technicalRequirement | [index.vue:66](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L66) |
| 表列/明细列 | 操作 | id | [index.vue:67](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L67) |
| 表单 | 技术准备单号 | formData.prepareNo | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L130) |
| 表单 | 项目 | formData.projectId | [index.vue:133](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L133) |
| 表单 | 技术负责人 | formData.technicalOwnerUserId | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L136) |
| 表单 | 图纸文件 | drawingUrls | [index.vue:146](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L146) |
| 表单 | 图纸补充说明（兼容字段） | formData.drawingDescription | [index.vue:149](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L149) |
| 表单 | 工艺要求 | formData.processRequirement | [index.vue:158](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L158) |
| 表单 | 技术要求 | formData.technicalRequirement | [index.vue:159](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L159) |
| 表单 | 安全要求 | formData.safetyRequirement | [index.vue:160](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L160) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:166](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L166) |
| 表单 | 备注 | formData.remark | [index.vue:169](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L169) |
| 表列/明细列 | 文件名 | fileName | [index.vue:186](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L186) |
| 详情卡 | 技术负责人 | {{ detail.technicalOwnerUserName?.trim() &#124;&#124; (detail.technicalOwnerUserId ? '名称不可用' : '未分配') }} | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L91) |
| 详情卡 | 工艺要求 | {{ detail.processRequirement &#124;&#124; '-' }} | [index.vue:103](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L103) |
| 详情卡 | 技术要求 | {{ detail.technicalRequirement &#124;&#124; '-' }} | [index.vue:104](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L104) |
| 详情卡 | 安全要求 | {{ detail.safetyRequirement &#124;&#124; '-' }} | [index.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L105) |
| 概览卡 | 技术准备单 | {{ detail.prepareNo }} | [index.vue:86](../yudao-ui/yudao-ui-admin-vue3/src/views/project/technicalPrepare/index.vue#L86) |

**H5：** [TechnicalPage.vue](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [TechnicalPage.vue:23](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L23) |
| H5表单 | 准备单号 | form.prepareNo | [TechnicalPage.vue:79](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L79) |
| 共享选择表单 | 项目 | form.projectId | [TechnicalPage.vue:87](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L87) |
| 共享选择表单 | 技术负责人 | form.technicalOwnerUserId | [TechnicalPage.vue:88](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L88) |
| H5表单 | 图纸说明 | form.drawingDescription | [TechnicalPage.vue:102](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L102) |
| H5表单 | 工艺要求 | form.processRequirement | [TechnicalPage.vue:110](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L110) |
| H5表单 | 技术要求 | form.technicalRequirement | [TechnicalPage.vue:118](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L118) |
| H5表单 | 安全要求 | form.safetyRequirement | [TechnicalPage.vue:126](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L126) |
| H5表单 | 备注 | form.remark | [TechnicalPage.vue:148](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L148) |
| 详情卡 | 技术负责人 | {{ row.technicalOwnerUserName &#124;&#124; '未分配' }} | [TechnicalPage.vue:50](../mobile-h5/src/views/projectBusiness/TechnicalPage.vue#L50) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [TechnicalFiles.vue](../mobile-h5/src/views/projectBusiness/components/TechnicalFiles.vue)

该组件以子组件/动态配置渲染，字段继续见所属业务页及下列动态定义，不据此视为“没有字段”。


<a id="page-05"></a>

## 05. 工序模板

保留模板编码/名称/启用状态/备注筛选或表单，以及工序明细编辑表。模板没有独立详情时复用当前查看/编辑承载，不强增一个页面。

### 二期字段与处理规则

本页对照：[需求§4](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI05-001 | 模板表单/列表 | 模板编码、名称、启用状态、备注 | 已有保留 | templateCode/templateName/enabled/remark | 沿现有校验 | 工序数量itemCount只读 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-002 | 工序明细 | 编码、名称；排序自动生成；进度权重不展示 | 已有改造 | processCode/processName；sortNo按行序提交；weightPercent仅保留接口兼容值 | 编码、名称沿现有必填规则；不提供排序及权重输入 | 单工序进度按数量计算，不采用人工权重 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-003 | 工序明细 | 默认部门、默认负责人、备注 | 已有保留 | defaultOwnerDeptId/defaultOwnerUserId/remark | 现有选择控件 | 继续沿用部门人员绑定 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-004 | 工序明细 | 工序初始工费 | 新增 | 建议initialLaborAmount | 金额；必填；非负 | 整道工序总工费，不是每件单价；0不参与月费分摊 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-005 | 工序明细 | 目标产出数量 | 新增 | 建议targetQty | 数量；必填；大于0 | 生成时不允许现场调整 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-006 | 工序明细 | 计划开始日期 | 新增 | 建议planStartDate | 具体日期；必填 | 生成时快照到工序；不采用月份或工期天数输入 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |
| UI05-007 | 工序明细 | 计划结束日期 | 新增 | 建议planFinishDate | 具体日期；必填 | 不得早于开始；生成后的工序计划不允许更改 | [§4](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) |

**按钮与交互：** 保留模板新增/编辑、行新增删除；保存时按当前行顺序生成排序，不提供进度权重输入；生成前校验末道数量等于项目数量。生成后的工序不受模板后续编辑影响。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 模板编码 | queryParams.templateCode | [index.vue:20](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L20) |
| 筛选 | 模板名称 | queryParams.templateName | [index.vue:23](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L23) |
| 筛选 | 启用状态 | queryParams.enabled | [index.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L26) |
| 表列/明细列 | 模板编码 | templateCode | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L45) |
| 表列/明细列 | 模板名称 | templateName | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L46) |
| 表列/明细列 | 工序数量 | itemCount | [index.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L47) |
| 表列/明细列 | 状态 | enabled | [index.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L50) |
| 表列/明细列 | 备注 | remark | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L53) |
| 表列/明细列 | 操作 | id | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L54) |
| 表单 | 模板编码 | formData.templateCode | [index.vue:69](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L69) |
| 表单 | 模板名称 | formData.templateName | [index.vue:72](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L72) |
| 表单 | 启用状态 | formData.enabled | [index.vue:75](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L75) |
| 表单 | 备注 | formData.remark | [index.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L79) |
| 表列/明细列 | 工序编码 | row.processCode | [index.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L87) |
| 表列/明细列 | 工序名称 | row.processName | [index.vue:88](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L88) |
| 表列/明细列 | 默认部门 | row.defaultOwnerDeptId | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L91) |
| 表列/明细列 | 默认负责人 | row.defaultOwnerUserId | [index.vue:92](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L92) |
| 表列/明细列 | 备注 | row.remark | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L93) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTemplate/index.vue#L94) |

**H5：** [ProcessTemplatesPage.vue](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 模板编码 | form.templateCode | [ProcessTemplatesPage.vue:98](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L98) |
| H5表单 | 模板名称 | form.templateName | [ProcessTemplatesPage.vue:105](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L105) |
| H5表单 | 启用 | form.enabled | [ProcessTemplatesPage.vue:112](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L112) |
| H5表单 | 备注 | form.remark | [ProcessTemplatesPage.vue:115](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L115) |
| H5表单 | 工序编码 | item.processCode | [ProcessTemplatesPage.vue:119](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L119) |
| H5表单 | 工序名称 | item.processName | [ProcessTemplatesPage.vue:126](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L126) |
| 共享选择表单 | 默认部门 | item.defaultOwnerDeptId | [ProcessTemplatesPage.vue:148](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L148) |
| 共享选择表单 | 默认负责人 | item.defaultOwnerUserId | [ProcessTemplatesPage.vue:149](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L149) |
| 共享选择表单 | 默认部门 | 由模板/子组件展示，未见静态prop绑定 | [ProcessTemplatesPage.vue:152](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L152) |
| 共享选择表单 | 默认负责人 | 由模板/子组件展示，未见静态prop绑定 | [ProcessTemplatesPage.vue:159](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L159) |
| H5表单 | 备注 | item.remark | [ProcessTemplatesPage.vue:167](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L167) |
| H5表单 | 删除原因 | reason | [ProcessTemplatesPage.vue:198](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L198) |
| 详情卡 | 工序数量 | {{ row.itemCount ?? '—' }} 道 | [ProcessTemplatesPage.vue:50](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L50) |
| 详情卡 | 备注 | {{ row.remark &#124;&#124; '—' }} | [ProcessTemplatesPage.vue:54](../mobile-h5/src/views/projectBusiness/ProcessTemplatesPage.vue#L54) |


<a id="page-06"></a>

## 06. 工序记录、生成工序与改派

PC管理列表/详情、生成弹窗、分配改派弹窗；H5管理工序页与我的工序/工序详情共用业务口径。

### 二期字段与处理规则

本页对照：[需求§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI06-001 | 生成表单 | 项目、工序模板 | 已有调整 | projectId/templateId | 必选 | 维修不可生成；末道目标数不等项目数拒绝 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-002 | 列表/详情 | 计划开始日期、计划完成日期 | 已有调整 | planStartDate/planFinishDate | 只读 | 已有列不重复新增；值改由模板生成快照 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-003 | 列表/详情 | 是否逾期 | 新增 | 建议overdue | 布尔/标签；只读 | 管理人员查看，完成后仍显示 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-004 | 列表/详情 | 逾期天数 | 新增 | 建议overdueDays | 整数；只读 | 未完截至今天，已完截至实际完成日；计划日当天0 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-005 | 列表/详情 | 目标数量、已报数量、剩余数量 | 新增展示 | 任务快照及有效报工合计 | 只读 | 当前进度由累计数量/目标计算 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-006 | 列表/详情 | 初始工费、累计追加工费、工序总工费 | 新增 | 人工费用来源汇总 | 金额；只读 | 总工费=初始+各次追加，不表示每月重复入账 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-007 | 改派表单 | 部门、负责人、原因 | 已有保留 | ownerDeptId/ownerUserId/reason | 沿当前选择及校验 | 追加费用归新负责人 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-008 | 改派表单 | 本次追加工费 | 新增 | 建议additionalLaborAmount | 金额输入 | 增派/改派同规则；未开始累积初始工费，已开始计操作当月新增工费 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-009 | 改派表单 | 工费日期 | 新增 | 建议feeDate | 日期；默认当天；当天及以后 | 日期字段不决定已开始追加的统计月；按2026-10-20确认归操作当月 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |
| UI06-010 | 详情 | 来源模板、实际开始/结束、负责人、部门 | 已有保留 | 既有任务字段 | 只读 | 模板快照不被编辑模板覆盖 | [§4、5、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014)、[PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015)、[PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) |

**按钮与交互：** 保留开始、暂停、交接等既有合法操作；报满仍点完成；末道完成直接发起初验，失败不能假完成；已完成不能回退报工。

<span style="color: #d32f2f;">D01已确认（2026-10-20）：制造工序实际开始起算、跨月不均摊；增派和改派均以是否已开始判断，未开始累积初始工费，已开始直接作为操作当月新增工费。逐月按实际人工费上报统计，同笔不重复；不因此增加独立补录入口。</span>

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L46) |
| 筛选 | 工序编号 | queryParams.processCode | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L53) |
| 筛选 | 工序名称 | queryParams.processName | [index.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L62) |
| 筛选 | 执行状态 | queryParams.status | [index.vue:71](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L71) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:121](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L121) |
| 表列/明细列 | 项目 | projectName | [index.vue:122](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L122) |
| 表列/明细列 | 工序编号 | processCode | [index.vue:125](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L125) |
| 表列/明细列 | 工序名称 | processName | [index.vue:126](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L126) |
| 表列/明细列 | 排序 | sortNo | [index.vue:129](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L129) |
| 表列/明细列 | 权重 | weightPercent | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L130) |
| 表列/明细列 | 责任部门 | ownerDeptName | [index.vue:133](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L133) |
| 表列/明细列 | 责任人 | ownerUserName | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L136) |
| 表列/明细列 | 状态 | status | [index.vue:139](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L139) |
| 表列/明细列 | 进度 | progressPercent | [index.vue:146](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L146) |
| 表列/明细列 | 实际开始时间 | startTime | [index.vue:153](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L153) |
| 表列/明细列 | 实际完成时间 | finishTime | [index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L156) |
| 表列/明细列 | 计划开始日期 | planStartDate | [index.vue:159](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L159) |
| 表列/明细列 | 计划完成日期 | planFinishDate | [index.vue:162](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L162) |
| 表列/明细列 | 操作 | id, ownerUserId | [index.vue:165](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L165) |
| 表单 | 项目 | generateForm.projectId | [index.vue:239](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L239) |
| 表单 | 工序模板 | generateForm.templateId | [index.vue:246](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L246) |
| 表单 | 部门 | assignmentForm.ownerDeptId | [index.vue:381](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L381) |
| 表单 | 负责人 | assignmentForm.ownerUserId | [index.vue:392](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L392) |
| 详情卡 | 项目名称 | {{ detail.projectName?.trim() &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:326](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L326) |
| 详情卡 | 工序编号 | {{ detail.processCode }} | [index.vue:327](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L327) |
| 详情卡 | 工序名称 | {{ detail.processName }} | [index.vue:328](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L328) |
| 详情卡 | 工序模板 | {{ detail.templateName?.trim() &#124;&#124; (detail.templateId ? '名称不可用' : '—') }} | [index.vue:329](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L329) |
| 详情卡 | 责任部门 | {{ detail.ownerDeptName?.trim() &#124;&#124; (detail.ownerDeptId ? '名称不可用' : '未分配') }} | [index.vue:330](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L330) |
| 详情卡 | 责任人 | {{ detail.ownerUserName?.trim() &#124;&#124; (detail.ownerUserId ? '名称不可用' : '未分配') }} | [index.vue:331](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L331) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:99](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L99) |
| 概览卡 | 当前进度 | {{ detail.progressPercent == null ? '-' : `${formatDecimalDisplay(detail.progressPercent)}%` }} | [index.vue:310](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L310) |
| 概览卡 | 工序权重 | {{ detail.weightPercent == null ? '-' : `${formatDecimalDisplay(detail.weightPercent)}%` }} | [index.vue:314](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L314) |
| 概览卡 | 执行顺序 | {{ detail.sortNo ?? '-' }} | [index.vue:318](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L318) |
| 概览卡 | 计划开始 | {{ displayDate(detail.planStartDate) }} | [index.vue:339](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L339) |
| 概览卡 | 实际开始 | {{ displayTime(detail.startTime) }} | [index.vue:342](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L342) |
| 概览卡 | 实际完成 | {{ displayTime(detail.finishTime) }} | [index.vue:345](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L345) |
| 概览卡 | 计划完成 | {{ displayDate(detail.planFinishDate) }} | [index.vue:348](../yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue#L348) |

**H5：** [ProcessTasksPage.vue](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [ProcessTasksPage.vue:30](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L30) |
| 共享选择表单 | 项目 | generateProjectId | [ProcessTasksPage.vue:130](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L130) |
| 共享选择表单 | 工序模板 | templateId | [ProcessTasksPage.vue:131](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L131) |
| 共享选择表单 | 负责部门 | ownerDeptId | [ProcessTasksPage.vue:153](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L153) |
| 共享选择表单 | 负责人 | ownerUserId | [ProcessTasksPage.vue:154](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L154) |
| H5表单 | 原因 | reason | [ProcessTasksPage.vue:156](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L156) |
| 详情卡 | 负责人 | {{ row.ownerUserName &#124;&#124; '未分配' }} | [ProcessTasksPage.vue:65](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L65) |
| 详情卡 | 负责部门 | {{ row.ownerDeptName &#124;&#124; '未分配部门' }} | [ProcessTasksPage.vue:69](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L69) |
| 概览卡 | 工序进度 | {{ formatDisplayNumber(row.progressPercent ?? '—') }}%&lt;/strong&gt;             &lt;/div&gt;             &lt;div&gt;               &lt;span&gt;工序权重&lt;/span&gt;               &lt;strong&gt;{{ formatDisplayNumber(row.weightPercent ?? '—') }}%&lt;/strong&gt;             &lt;/div&gt;           &lt;/div&gt;           &lt;div class="business-actions project-card-actions"&gt;             &lt;van-button size="small" @click="showDetail(row.id)"&gt;详情&lt;/van-button&gt;             &lt;template               v-if="                 can('project:process-task:update') &&                 ['pending', 'in_progress', 'paused'].includes(row.status)               "             &gt;               &lt;van-button size="small" @click="openAssignment(row, 'assign')"&gt;派工&lt;/van-button&gt;               &lt;van-button size="small" @click="openAssignment(row, 'supplement')"&gt;补派&lt;/van-button&gt;             &lt;/template&gt;             &lt;van-button               v-if="                 can('project:process-task:update') &&                 row.status === 'pending' &&                 row.ownerDeptId != null &&                 row.ownerUserId != null               "               size="small"               type="danger"               plain               @click="openAssignment(row, 'withdraw')"             &gt;               撤回派工             &lt;/van-button&gt;           &lt;/div&gt;         &lt;/article&gt;         &lt;van-empty v-if="!rows.length && !error" description="暂无工序任务" /&gt;         &lt;van-pagination           v-model="pageNo"           class="business-pagination"           :total-items="total"           :items-per-page="10"           @change="load"         /&gt;       &lt;/template&gt;     &lt;/template&gt;     &lt;section v-if="generateVisible" class="business-form-page mobile-business-form-page"&gt;       &lt;van-nav-bar         title="从模板生成工序"         left-arrow         left-text="返回列表"         @click-left="generateVisible = false"       /&gt;       &lt;van-form class="business-form" @submit="generate"&gt;         &lt;section class="business-form-card"&gt;           &lt;h2&gt;项目与工序模板&lt;/h2&gt;           &lt;ProjectSelectField v-model="generateProjectId" required /&gt;           &lt;TemplateSelectField v-model="templateId" /&gt;         &lt;/section&gt;         &lt;p v-if="formError" class="business-error"&gt;{{ formError }}&lt;/p&gt;         &lt;van-button block type="primary" native-type="submit" :loading="saving"&gt;           生成工序         &lt;/van-button&gt;       &lt;/van-form&gt;     &lt;/section&gt;     &lt;section v-if="assignVisible" class="business-form-page mobile-business-form-page"&gt;       &lt;van-nav-bar         :title="actionLabels[action]"         left-arrow         left-text="返回列表"         @click-left="assignVisible = false"       /&gt;       &lt;section class="business-detail"&gt;         {{ target?.projectName }} · {{ target?.processName }}       &lt;/section&gt;       &lt;van-form class="business-form" @submit="assign"&gt;         &lt;section class="business-form-card"&gt;           &lt;h2&gt;责任分配&lt;/h2&gt;           &lt;template v-if="action !== 'withdraw'"&gt;             &lt;OwnerSelectField v-model="ownerDeptId" kind="dept" label="负责部门" /&gt;             &lt;OwnerSelectField v-model="ownerUserId" kind="user" label="负责人" /&gt;           &lt;/template&gt;           &lt;van-field             v-model="reason"             label="原因"             type="textarea"             :required="action === 'withdraw'"           /&gt;         &lt;/section&gt;         &lt;p v-if="formError" class="business-error"&gt;{{ formError }}&lt;/p&gt;         &lt;van-button block type="primary" native-type="submit" :loading="saving"&gt;           确认{{ actionLabels[action] }}         &lt;/van-button&gt;       &lt;/van-form&gt;     &lt;/section&gt;     &lt;section v-if="detailVisible && detail" class="process-detail-page mobile-business-form-page"&gt;       &lt;van-nav-bar title="工序详情" left-arrow left-text="返回列表" @click-left="detailVisible = false" /&gt;       &lt;header class="project-overview business-card"&gt;         &lt;div class="project-card-heading"&gt;           &lt;div&gt;&lt;span class="project-eyebrow"&gt;工序任务&lt;/span&gt;&lt;h1&gt;{{ detail.processName }}&lt;/h1&gt;&lt;/div&gt;           &lt;span class="project-status"&gt;{{ statuses[detail.status] &#124;&#124; detail.status }}&lt;/span&gt;         &lt;/div&gt;         &lt;p&gt;{{ detail.projectName &#124;&#124; '项目名称暂缺' }}&lt;/p&gt;         &lt;div class="project-metrics"&gt;           &lt;div&gt;&lt;span&gt;工序进度&lt;/span&gt;&lt;strong&gt;{{ detail.progressPercent == null ? '—' : `${formatDisplayNumber(detail.progressPercent)}%` }} | [ProcessTasksPage.vue:75](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L75) |
| 概览卡 | 工序权重 | {{ detail.weightPercent == null ? '—' : `${formatDisplayNumber(detail.weightPercent)}%` }} | [ProcessTasksPage.vue:179](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L179) |
| 动态字段映射 | 计划开始 | formatDisplayDate(d.planStartDate), 计划完成: formatDisplayDate(d.planFinishDate) | [ProcessTasksPage.vue:372](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L372) |
| 动态字段映射 | 实际开始 | formatDisplayDateTime(d.startTime), 实际完成: formatDisplayDateTime(d.finishTime) | [ProcessTasksPage.vue:373](../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue#L373) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [MyProcessPage.vue](../mobile-h5/src/views/MyProcessPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | filters.projectId | [MyProcessPage.vue:45](../mobile-h5/src/views/MyProcessPage.vue#L45) |
| 详情卡 | 项目编号 | {{ task.projectCode &#124;&#124; '未设置' }} | [MyProcessPage.vue:127](../mobile-h5/src/views/MyProcessPage.vue#L127) |
| 详情卡 | 负责部门 | {{ task.ownerDeptName &#124;&#124; (task.ownerDeptId ? '部门信息不可用' : '未分配') }} | [MyProcessPage.vue:131](../mobile-h5/src/views/MyProcessPage.vue#L131) |
| 详情卡 | 负责人 | {{ task.ownerUserName &#124;&#124; (task.ownerUserId ? '负责人信息不可用' : '未分配') }} | [MyProcessPage.vue:135](../mobile-h5/src/views/MyProcessPage.vue#L135) |
| 详情卡 | 计划完成 | {{ displayPlanDate(task.planFinishDate) }} | [MyProcessPage.vue:139](../mobile-h5/src/views/MyProcessPage.vue#L139) |

**H5：** [ProcessDetailPage.vue](../mobile-h5/src/views/ProcessDetailPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 详情卡 | 工序编号 | {{ task.processCode &#124;&#124; '未设置' }} | [ProcessDetailPage.vue:74](../mobile-h5/src/views/ProcessDetailPage.vue#L74) |
| 详情卡 | 项目名称 | {{ task.projectName &#124;&#124; '项目名称不可用' }} | [ProcessDetailPage.vue:78](../mobile-h5/src/views/ProcessDetailPage.vue#L78) |
| 详情卡 | 项目编号 | {{ task.projectCode &#124;&#124; '未设置' }} | [ProcessDetailPage.vue:82](../mobile-h5/src/views/ProcessDetailPage.vue#L82) |
| 详情卡 | 负责人 | {{ task.ownerUserName &#124;&#124; (task.ownerUserId ? '负责人信息不可用' : '未分配') }} | [ProcessDetailPage.vue:86](../mobile-h5/src/views/ProcessDetailPage.vue#L86) |
| 详情卡 | 负责部门 | {{ task.ownerDeptName &#124;&#124; (task.ownerDeptId ? '部门信息不可用' : '未分配') }} | [ProcessDetailPage.vue:90](../mobile-h5/src/views/ProcessDetailPage.vue#L90) |
| 详情卡 | 开始时间 | {{ formatDateTime(task.startTime) }} | [ProcessDetailPage.vue:105](../mobile-h5/src/views/ProcessDetailPage.vue#L105) |
| 详情卡 | 完成时间 | {{ displayFinishTime(task) }} | [ProcessDetailPage.vue:109](../mobile-h5/src/views/ProcessDetailPage.vue#L109) |
| 概览卡 | 当前完成进度 | {{ formatPercent(task.progressPercent) }} | [ProcessDetailPage.vue:46](../mobile-h5/src/views/ProcessDetailPage.vue#L46) |
| 概览卡 | 计划开始 | {{ displayPlanDate(task.planStartDate) }} | [ProcessDetailPage.vue:54](../mobile-h5/src/views/ProcessDetailPage.vue#L54) |
| 概览卡 | 计划完成 | {{ displayPlanDate(task.planFinishDate) }} | [ProcessDetailPage.vue:59](../mobile-h5/src/views/ProcessDetailPage.vue#L59) |


<a id="page-07"></a>

## 07. 改派历史

保留列表和原人员/部门→新人员/部门详情。

### 二期字段与处理规则

本页对照：[需求§5](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI07-001 | 列表/详情 | 原/新负责人、原/新部门、动作、原因、操作人、操作时间 | 已有保留 | 现有派工历史字段 | 只读 | 原费用归属不因改派追溯改人 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018) |
| UI07-002 | 列表/详情 | 本次追加工费 | 新增 | 改派费用事实 | 只读 | 每次单独显示，不用当前总费覆盖每条历史 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018) |
| UI07-003 | 列表/详情 | 工费日期 | 新增 | 费用日期 | 只读 | 区别操作时间 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018) |
| UI07-004 | 详情 | 追加后的工序总工费 | 新增展示建议 | 当次费用快照/可追溯结果 | 只读 | 明确不是每次新增的金额 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018) |

**按钮与交互：** 保留查看与筛选；历史不是新的工费编辑入口。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:37](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L37) |
| 筛选 | 工序任务 | queryParams.processTaskId | [index.vue:43](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L43) |
| 筛选 | 派工动作 | queryParams.actionType | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L46) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:97](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L97) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:98](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L98) |
| 表列/明细列 | 工序名称 | processName | [index.vue:101](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L101) |
| 表列/明细列 | 动作 | actionType | [index.vue:104](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L104) |
| 表列/明细列 | 原负责人 | fromOwnerUserName, fromOwnerUserId | [index.vue:111](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L111) |
| 表列/明细列 | 原部门 | fromOwnerDeptName, fromOwnerDeptId | [index.vue:114](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L114) |
| 表列/明细列 | 新负责人 | toOwnerUserName, toOwnerUserId | [index.vue:117](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L117) |
| 表列/明细列 | 新部门 | toOwnerDeptName, toOwnerDeptId | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L120) |
| 表列/明细列 | 转移进度 | transferProgress | [index.vue:123](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L123) |
| 表列/明细列 | 原因 | reason | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L130) |
| 表列/明细列 | 操作人 | operatorUserName | [index.vue:131](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L131) |
| 表列/明细列 | 操作时间 | operateTime | [index.vue:134](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L134) |
| 表列/明细列 | 操作 | id | [index.vue:135](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L135) |
| 详情卡 | 项目名称 | {{ detail.projectName?.trim() &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:201](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L201) |
| 详情卡 | 工序名称 | {{ detail.processName?.trim() &#124;&#124; '名称不可用' }} | [index.vue:202](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L202) |
| 详情卡 | 操作人 | {{ detail.operatorUserName?.trim() &#124;&#124; '名称不可用' }} | [index.vue:203](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L203) |
| 详情卡 | 变更原因 | {{ detail.reason &#124;&#124; '-' }} | [index.vue:204](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L204) |
| 详情卡 | 备注 | {{ detail.remark &#124;&#124; '-' }} | [index.vue:205](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L205) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L80) |
| 概览卡 | 转移进度 | {{ detail.transferProgress == null ? '-' : `${formatDecimalDisplay(detail.transferProgress)}%` }} | [index.vue:177](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L177) |
| 概览卡 | 操作时间 | {{ displayTime(detail.operateTime) }} | [index.vue:178](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L178) |
| 概览卡 | 变更前 | {{ detail.fromOwnerUserName?.trim() &#124;&#124; (detail.fromOwnerUserId ? '名称不可用' : '未分配负责人') }} | [index.vue:185](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L185) |
| 概览卡 | 变更后 | {{ detail.toOwnerUserName?.trim() &#124;&#124; (detail.toOwnerUserId ? '名称不可用' : '未分配负责人') }} | [index.vue:191](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue#L191) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [DispatchPage.vue](../mobile-h5/src/views/projectBusiness/DispatchPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [DispatchPage.vue:22](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L22) |
| 共享选择表单 | 工序 | processTaskId | [DispatchPage.vue:23](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L23) |
| 详情卡 | 原负责人 | {{ row.fromOwnerUserName &#124;&#124; '未分配' }} | [DispatchPage.vue:49](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L49) |
| 详情卡 | 新负责人 | {{ row.toOwnerUserName &#124;&#124; '未分配' }} | [DispatchPage.vue:53](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L53) |
| 动态字段映射 | 项目 | d.projectName | [DispatchPage.vue:198](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L198) |
| 动态字段映射 | 工序 | d.processName | [DispatchPage.vue:199](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L199) |
| 动态字段映射 | 动作 | actions[d.actionType] &#124;&#124; d.actionType | [DispatchPage.vue:200](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L200) |
| 动态字段映射 | 原部门 | d.fromOwnerDeptName | [DispatchPage.vue:201](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L201) |
| 动态字段映射 | 原负责人 | d.fromOwnerUserName | [DispatchPage.vue:202](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L202) |
| 动态字段映射 | 新部门 | d.toOwnerDeptName | [DispatchPage.vue:203](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L203) |
| 动态字段映射 | 新负责人 | d.toOwnerUserName | [DispatchPage.vue:204](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L204) |
| 动态字段映射 | 交接进度 | d.transferProgress | [DispatchPage.vue:205](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L205) |
| 动态字段映射 | 调度原因 | d.reason | [DispatchPage.vue:206](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L206) |
| 动态字段映射 | 操作人 | d.operatorUserName | [DispatchPage.vue:207](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L207) |
| 动态字段映射 | 操作时间 | formatDisplayDateTime(d.operateTime) | [DispatchPage.vue:208](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L208) |
| 动态字段映射 | 备注 | d.remark | [DispatchPage.vue:209](../mobile-h5/src/views/projectBusiness/DispatchPage.vue#L209) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。


<a id="page-08"></a>

## 08. 数量报工

PC报工记录/编辑与H5报工表单/列表。工序上下文固定，用户主要填写本次产品数量。

### 二期字段与处理规则

本页对照：[需求§5](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI08-001 | 表单 | 产品数量/本次完成数量 | 已有调整；PC需补展示 | completedQty | 数量；必填 | H5现在为可选，二期改必填；不能超剩余量 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-002 | 表单 | 工时 | 移除输入 | workHours | 不填写 | 不可隐藏后仍由接口强制必填 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-003 | 表单 | 完成进度/进度 | 调整为只读 | progressPercent | 自动计算 | 移除可手填百分比/滑动设置；由服务端数量计算 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-004 | 表单上下文 | 项目、工序、目标、累计已报、剩余 | 已有＋新增回显 | 任务及报工汇总 | 只读 | 不用用户输入工序ID、部门ID或人员ID | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-005 | 表单上下文 | 报工人、部门、报工时间 | 已有调整 | 当前账号及业务发生时间 | 自动带出 | 不增加新的手工必填项；保留系统记录追溯 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-006 | 列表/详情 | 本次数量、当前进度 | 已有调整 | completedQty/progressPercent | 只读 | PC工时列换数量，H5数量保持展示 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-007 | 列表/详情 | 工时、投入工时 | 移除展示 | workHours | 不展示 | 与工序/人员产能报表同步 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |
| UI08-008 | 既有辅助输入 | 工作内容、问题说明、下一步计划、照片、自定义字段 | 已确认选填 | reportContent/problemDesc/nextPlan/attachmentUrls/customData | 默认折叠的选填补充信息区；不得强制填写 | 2026-09-24用户确认保留；仅填产品数量可提交，历史记录完整保留 | [§5](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016)、[PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) |

**按钮与交互：** 完成工序后没有报工更正、回退入口。未完成阶段既有撤销如仍存在，不能改变固定工费；不新增撤销业务。

2026-09-24用户确认：原非数量辅助记录保留为默认折叠的选填补充信息，核心提交只需填写数量；历史记录完整保留。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L42) |
| 筛选 | 工序任务 | queryParams.processTaskId | [index.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L49) |
| 筛选 | 汇报人 | queryParams.reportUserId | [index.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L52) |
| 筛选 | 开始日期 | queryParams.reportDateBegin | [index.vue:55](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L55) |
| 筛选 | 结束日期 | queryParams.reportDateEnd | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L64) |
| 筛选 | 汇报状态 | queryParams.status | [index.vue:73](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L73) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L120) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:121](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L121) |
| 表列/明细列 | 工序名称 | processName | [index.vue:124](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L124) |
| 表列/明细列 | 汇报人 | reportUserName | [index.vue:127](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L127) |
| 表列/明细列 | 汇报日期 | reportDate | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L130) |
| 表列/明细列 | 工时 | workHours | [index.vue:131](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L131) |
| 表列/明细列 | 进度 | progressPercent | [index.vue:134](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L134) |
| 表列/明细列 | 汇报内容 | reportContent | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L141) |
| 表列/明细列 | 状态 | status | [index.vue:142](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L142) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:149](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L149) |
| 表列/明细列 | 操作 | id | [index.vue:150](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L150) |
| 表单 | 项目名称 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:320](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L320) |
| 表单 | 工序任务 ID | formData.processTaskId | [index.vue:323](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L323) |
| 表单 | 汇报人 ID | formData.reportUserId | [index.vue:326](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L326) |
| 表单 | 汇报部门 ID | formData.reportDeptId | [index.vue:329](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L329) |
| 表单 | 状态 | formData.status | [index.vue:332](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L332) |
| 表单 | 汇报日期 | formData.reportDate | [index.vue:341](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L341) |
| 表单 | 工时 | formData.workHours | [index.vue:350](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L350) |
| 表单 | 完成进度 | formData.progressPercent | [index.vue:355](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L355) |
| 表单 | 汇报内容 | formData.reportContent | [index.vue:365](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L365) |
| 表单 | 问题说明 | formData.problemDesc | [index.vue:376](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L376) |
| 表单 | 下一步计划 | formData.nextPlan | [index.vue:385](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L385) |
| 表单 | 现场照片/附件 | formData.attachmentUrls | [index.vue:399](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L399) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:402](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L402) |
| 详情卡 | 项目名称 | {{ detail.projectName?.trim() &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:229](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L229) |
| 详情卡 | 工序名称 | {{ detail.processName?.trim() &#124;&#124; '名称不可用' }} | [index.vue:230](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L230) |
| 详情卡 | 汇报人 | {{ detail.reportUserName?.trim() &#124;&#124; '名称不可用' }} | [index.vue:231](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L231) |
| 详情卡 | 汇报部门 | {{ detail.reportDeptName?.trim() &#124;&#124; '名称不可用' }} | [index.vue:232](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L232) |
| 详情卡 | 汇报日期 | {{ displayDate(detail.reportDate) }} | [index.vue:233](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L233) |
| 详情卡 | 创建时间 | {{ displayTime(detail.createTime) }} | [index.vue:234](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L234) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:101](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L101) |
| 概览卡 | 本次工时 | {{ formatDecimalDisplay(detail.workHours, '-') }} | [index.vue:219](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L219) |
| 概览卡 | 汇报后进度 | {{ detail.progressPercent == null ? '-' : `${formatDecimalDisplay(detail.progressPercent)}%` }} | [index.vue:221](../yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue#L221) |

**H5：** [WorkReportFormPage.vue](../mobile-h5/src/views/WorkReportFormPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 报工日期 | form.reportDate | [WorkReportFormPage.vue:46](../mobile-h5/src/views/WorkReportFormPage.vue#L46) |
| H5表单 | 工时 | form.workHours | [WorkReportFormPage.vue:47](../mobile-h5/src/views/WorkReportFormPage.vue#L47) |
| H5表单 | 完成数量 | form.completedQty | [WorkReportFormPage.vue:55](../mobile-h5/src/views/WorkReportFormPage.vue#L55) |
| H5表单 | 进度 | form.progressPercent | [WorkReportFormPage.vue:62](../mobile-h5/src/views/WorkReportFormPage.vue#L62) |
| H5表单 | 工作内容 | form.reportContent | [WorkReportFormPage.vue:86](../mobile-h5/src/views/WorkReportFormPage.vue#L86) |
| H5表单 | 问题说明 | form.problemDesc | [WorkReportFormPage.vue:96](../mobile-h5/src/views/WorkReportFormPage.vue#L96) |
| H5表单 | 下一步计划 | form.nextPlan | [WorkReportFormPage.vue:105](../mobile-h5/src/views/WorkReportFormPage.vue#L105) |
| 附件 | 现场照片 | form.attachmentUrls | [WorkReportFormPage.vue:124](../mobile-h5/src/views/WorkReportFormPage.vue#L124) |
| 概览卡 | 当前进度 | {{ formatDisplayNumber(form.progressPercent &#124;&#124; '0') }}%&lt;/strong&gt;&lt;/div&gt;           &lt;div class="progress-preview" role="progressbar" aria-label="当前进度" :aria-valuetext="`${formatDisplayNumber(form.progressPercent &#124;&#124; '0')}%`"&gt;             &lt;span :style="{ width: progressWidth(form.progressPercent) }"&gt;&lt;/span&gt;           &lt;/div&gt;         &lt;/div&gt;       &lt;/section&gt;        &lt;section class="mobile-section-card" aria-labelledby="report-content-title"&gt;         &lt;header class="section-heading"&gt;           &lt;span class="section-icon is-gold" aria-hidden="true"&gt;&lt;van-icon name="edit" /&gt;&lt;/span&gt;           &lt;div&gt;             &lt;h2 id="report-content-title"&gt;现场记录&lt;/h2&gt;             &lt;p&gt;说明本次完成内容、问题和下一步计划&lt;/p&gt;           &lt;/div&gt;         &lt;/header&gt;         &lt;van-field           v-model="form.reportContent"           label="工作内容"           type="textarea"           rows="4"           maxlength="500"           show-word-limit           placeholder="填写本次完成内容"           required         /&gt;         &lt;van-field           v-model="form.problemDesc"           label="问题说明"           type="textarea"           rows="3"           maxlength="300"           show-word-limit           placeholder="如有问题，请说明影响与所需支持"         /&gt;         &lt;van-field           v-model="form.nextPlan"           label="下一步计划"           type="textarea"           rows="3"           maxlength="300"           show-word-limit           placeholder="填写下一步安排"         /&gt;       &lt;/section&gt;        &lt;section class="mobile-section-card upload-section" aria-labelledby="report-photo-title"&gt;         &lt;header class="section-heading"&gt;           &lt;span class="section-icon" aria-hidden="true"&gt;&lt;van-icon name="photograph" /&gt;&lt;/span&gt;           &lt;div&gt;             &lt;h2 id="report-photo-title"&gt;现场照片&lt;/h2&gt;             &lt;p&gt;最多上传 6 张；失败文件保留，可单独重试&lt;/p&gt;           &lt;/div&gt;         &lt;/header&gt;         &lt;FileUploadField           ref="photoField"           v-model="form.attachmentUrls"           class="work-report-photo-field"           label="现场照片"           hint="最多上传 6 张；失败文件保留，可单独重试。"           accept="image/*"           capture="environment"           multiple           :max-count="6"           :upload="uploadWorkReportPhoto"         /&gt;       &lt;/section&gt;        &lt;CustomFieldsEditor ref="customFieldsEditor" v-model="form.customData" class="custom-data-editor" /&gt;        &lt;section v-if="submitError" class="submit-error" role="alert"&gt;         &lt;div&gt;           &lt;strong&gt;{{ isEditMode ? '报工修改保存失败' : '报工提交失败' }} | [WorkReportFormPage.vue:71](../mobile-h5/src/views/WorkReportFormPage.vue#L71) |

**H5：** [WorkReportListPage.vue](../mobile-h5/src/views/WorkReportListPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | filters.projectId | [WorkReportListPage.vue:19](../mobile-h5/src/views/WorkReportListPage.vue#L19) |
| 附件 | 现场照片 | 由模板/子组件展示，未见静态prop绑定 | [WorkReportListPage.vue:115](../mobile-h5/src/views/WorkReportListPage.vue#L115) |
| 详情卡 | 项目编号 | {{ report.projectCode &#124;&#124; '—' }} | [WorkReportListPage.vue:96](../mobile-h5/src/views/WorkReportListPage.vue#L96) |
| 详情卡 | 工序 | {{ report.processName &#124;&#124; (report.processTaskId ? '工序名称不可用' : '—') }} | [WorkReportListPage.vue:97](../mobile-h5/src/views/WorkReportListPage.vue#L97) |
| 详情卡 | 报工人 | {{ report.reportUserName &#124;&#124; (report.reportUserId ? '人员名称不可用' : '—') }} | [WorkReportListPage.vue:98](../mobile-h5/src/views/WorkReportListPage.vue#L98) |
| 详情卡 | 报工部门 | {{ report.reportDeptName &#124;&#124; (report.reportDeptId ? '部门名称不可用' : '—') }} | [WorkReportListPage.vue:99](../mobile-h5/src/views/WorkReportListPage.vue#L99) |
| 详情卡 | 工时 | 工时：{{ formatDisplayNumber(report.workHours) }} 小时 | [WorkReportListPage.vue:100](../mobile-h5/src/views/WorkReportListPage.vue#L100) |
| 详情卡 | 完成数量 | {{ report.completedQty == null ? '—' : formatDisplayNumber(report.completedQty) }} | [WorkReportListPage.vue:101](../mobile-h5/src/views/WorkReportListPage.vue#L101) |


<a id="page-09"></a>

## 09. 初验申请：加工自动、维修分批

沿用申请列表/详情/处理入口；加工取消手工初验入口，维修保留有权限发起批次。

### 二期字段与处理规则

本页对照：[需求§6](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI09-001 | 列表/详情 | 验收单号、轮次、类型、项目、申请人/时间、状态/结果 | 已有调整 | 既有申请字段 | 只读 | 加工项目唯一初验；维修每批独立单号、状态及结果；复验沿来源单和返工单关联 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-002 | 加工初验 | 验收数量 | 已有调整 | batchQty | 只读自动值 | 末道数量=项目数量；不可分批 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-003 | 加工初验 | 来源工序 | 新增回显 | processTaskId及名称 | 只读 | 来源为末道完成，操作人沿审计，不虚构固定发起人 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-004 | 维修申请 | 本次数量 | 已有保留 | batchQty | 必填；可分批或全部 | 每批新建独立初验单；不超过剩余可验收量；第一批即锁全项目普通工费 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-005 | 详情 | 累计已申请、剩余可申请数量 | 新增展示建议 | 验收容量查询 | 只读 | 解释维修分批剩余，防止重复累计 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-006 | 复验表单/详情 | 来源验收记录、返工记录 | 已有保留 | sourceAcceptanceId/reworkId | 按现有复验规则 | 不把复验误算成第二张初验 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI09-007 | 表单/详情 | 附件、备注、自定义字段 | 已有保留 | 既有字段 | 沿现有规则 | 不要求仓库，质量验收不是验收入库 | [§6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |

**按钮与交互：** 加工末道完成自动提交，无额外确认草稿；维修发起按权限。详情新增同项目最新技术附件展示。

D05已确认：维修每批一张独立INITIAL初验单，列表逐单展示，详情显示本单数量及结果；加工仍保持项目唯一初验。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 验收单号 | queryParams.acceptanceNo | [index.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L47) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:56](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L56) |
| 筛选 | 状态 | queryParams.status | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L64) |
| 筛选 | 结果 | queryParams.result | [index.vue:69](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L69) |
| 表列/明细列 | 验收单号 | acceptanceNo | [index.vue:118](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L118) |
| 表列/明细列 | 轮次 | roundNo | [index.vue:119](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L119) |
| 表列/明细列 | 验收类型 | acceptanceType | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L120) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:123](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L123) |
| 表列/明细列 | 申请人 | applicantUserName | [index.vue:124](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L124) |
| 表列/明细列 | 申请时间 | applyTime | [index.vue:125](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L125) |
| 表列/明细列 | 批次数量 | batchQty | [index.vue:126](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L126) |
| 表列/明细列 | 结果 | result | [index.vue:127](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L127) |
| 表列/明细列 | 状态 | status | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L130) |
| 表列/明细列 | 操作 | id, status | [index.vue:133](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L133) |
| 表单 | 申请类型 | formData.acceptanceType | [index.vue:299](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L299) |
| 表单 | 项目 | formData.projectId | [index.vue:309](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L309) |
| 表单 | 批次数量 | formData.batchQty | [index.vue:318](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L318) |
| 表单 | 来源验收记录 | formData.sourceAcceptanceId | [index.vue:322](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L322) |
| 表单 | 返工记录 | formData.reworkId | [index.vue:339](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L339) |
| 表单 | 验收申请 ID | id | [index.vue:360](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L360) |
| 表单 | 批次数量 | batchQty | [index.vue:361](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L361) |
| 表单 | 合格数量 | formData.qualifiedQty | [index.vue:362](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L362) |
| 表单 | 不合格数量 | formData.unqualifiedQty | [index.vue:365](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L365) |
| 表单 | 问题描述 | formData.problemDesc | [index.vue:368](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L368) |
| 表单 | 返修要求 | formData.reworkRequirement | [index.vue:371](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L371) |
| 表单 | 是否整单返修 | formData.fullRework | [index.vue:374](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L374) |
| 表单 | 附件 | formData.attachmentUrls | [index.vue:384](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L384) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:387](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L387) |
| 表单 | 备注 | formData.remark | [index.vue:390](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L390) |
| 详情卡 | 申请类型 | {{ getAcceptanceTypeLabel(detail.acceptanceType) }} | [index.vue:204](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L204) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:205](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L205) |
| 详情卡 | 申请人 | {{ detail.applicantUserName &#124;&#124; (detail.applicantUserId ? '名称不可用' : '未记录申请人') }} | [index.vue:206](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L206) |
| 详情卡 | 申请时间 | {{ displayDateTime(detail.applyTime, '未记录申请时间') }} | [index.vue:207](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L207) |
| 详情卡 | 来源验收申请单号 | {{ detail.sourceAcceptanceNo &#124;&#124; (detail.sourceAcceptanceId ? '单号不可用' : '—') }} | [index.vue:208](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L208) |
| 详情卡 | 返工单号 | {{ detail.reworkNo &#124;&#124; (detail.reworkId ? '单号不可用' : '—') }} | [index.vue:209](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L209) |
| 详情卡 | 验收记录单号 | {{ detail.acceptanceRecordNo &#124;&#124; (detail.acceptanceRecordId ? '单号不可用' : '—') }} | [index.vue:210](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L210) |
| 详情卡 | 处理状态 | {{ getInspectionStage(detail.status) }} | [index.vue:217](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L217) |
| 详情卡 | 检验结果 | {{ getInspectionResult(detail) }} | [index.vue:218](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L218) |
| 详情卡 | 检验人 | {{ detail.inspectorUserName?.trim() &#124;&#124; (detail.inspectorUserId ? '名称不可用' : isInspectionPending(detail.status) ? '检验人待确定' : '未记录检验人') }} | [index.vue:219](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L219) |
| 详情卡 | 检验时间 | {{ displayDateTime(detail.inspectTime, isInspectionPending(detail.status) ? '尚未检验' : '未记录检验时间') }} | [index.vue:220](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L220) |
| 详情卡 | 独立检验意见 | {{ isInspectionPending(detail.status) ? '尚无检验意见' : '未提供独立检验意见' }} | [index.vue:221](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L221) |
| 详情卡 | 问题描述 | {{ detail.problemDesc &#124;&#124; '-' }} | [index.vue:222](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L222) |
| 概览卡 | 验收申请 | {{ detail.acceptanceNo &#124;&#124; '单号不可用' }} | [index.vue:184](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L184) |
| 概览卡 | 批次数量 | {{ formatDecimalDisplay(detail.batchQty) }} | [index.vue:195](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L195) |
| 概览卡 | 合格数量 | {{ formatDecimalDisplay(detail.qualifiedQty, '-') }} | [index.vue:196](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L196) |
| 概览卡 | 不合格数量 | {{ formatDecimalDisplay(detail.unqualifiedQty, '-') }} | [index.vue:197](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L197) |
| 概览卡 | 整单返修 | {{ detail.fullRework ? '是' : '否' }} | [index.vue:198](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue#L198) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [AcceptanceApplicationPage.vue](../mobile-h5/src/views/AcceptanceApplicationPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | selectedProjectId | [AcceptanceApplicationPage.vue:25](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L25) |
| H5表单 | 申请数量 | form.batchQty | [AcceptanceApplicationPage.vue:50](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L50) |
| H5表单 | 申请备注 | form.remark | [AcceptanceApplicationPage.vue:61](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L61) |
| 附件 | 申请附件 | form.attachmentUrls | [AcceptanceApplicationPage.vue:74](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L74) |
| 详情卡 | 来源验收 | {{ sourceAcceptanceNo &#124;&#124; '名称不可用' }} | [AcceptanceApplicationPage.vue:29](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L29) |
| 详情卡 | 返工记录 | {{ sourceReworkNo &#124;&#124; '名称不可用' }} | [AcceptanceApplicationPage.vue:30](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L30) |
| 概览卡 | 申请类型 | {{ isReinspection ? '返工复验' : '初次验收' }} | [AcceptanceApplicationPage.vue:27](../mobile-h5/src/views/AcceptanceApplicationPage.vue#L27) |

**H5：** [AcceptanceRecordsPage.vue](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [AcceptanceRecordsPage.vue:32](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L32) |
| H5表单 | 验收单号 | acceptanceNo | [AcceptanceRecordsPage.vue:33](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L33) |
| 附件 | 附件 | attachmentUrls | [AcceptanceRecordsPage.vue:140](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L140) |

已核对动态字段定义：验收单号（acceptanceNo，[AcceptanceRecordsPage.vue:283](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L283)）；项目（projectName，[AcceptanceRecordsPage.vue:284](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L284)）；工序（processName，[AcceptanceRecordsPage.vue:285](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L285)）；状态（status，[AcceptanceRecordsPage.vue:286](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L286)）；结果（result，[AcceptanceRecordsPage.vue:287](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L287)）；批次数量（batchQty，[AcceptanceRecordsPage.vue:288](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L288)）；合格数量（qualifiedQty，[AcceptanceRecordsPage.vue:289](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L289)）；不合格数量（unqualifiedQty，[AcceptanceRecordsPage.vue:290](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L290)）；来源验收（sourceAcceptanceNo，[AcceptanceRecordsPage.vue:291](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L291)）；返工单号（reworkNo，[AcceptanceRecordsPage.vue:292](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L292)）；验收记录（acceptanceRecordNo，[AcceptanceRecordsPage.vue:293](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L293)）；申请人（applicantUserName，[AcceptanceRecordsPage.vue:294](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L294)）；验收人（inspectorUserName，[AcceptanceRecordsPage.vue:295](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L295)）；申请时间（applyTime，[AcceptanceRecordsPage.vue:296](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L296)）；处理时间（inspectTime，[AcceptanceRecordsPage.vue:297](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L297)）；验收日期（acceptanceDate，[AcceptanceRecordsPage.vue:298](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L298)）；问题描述（problemDesc，[AcceptanceRecordsPage.vue:299](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L299)）；备注（remark，[AcceptanceRecordsPage.vue:300](../mobile-h5/src/views/applicationBusiness/AcceptanceRecordsPage.vue#L300)）。

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。


<a id="page-10"></a>

## 10. 质检处理与验收记录

保留检验处理表单和验收记录列表/详情；不要混同仓库验收入库。

### 二期字段与处理规则

本页对照：[需求§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI10-001 | 处理表单/列表 | 本批数量、合格、不合格数量 | 已有调整 | batchQty/qualifiedQty/unqualifiedQty | 数量；既有校验 | 合格+不合格=本批；加工初验本批固定全部，维修可批次 | [§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI10-002 | 处理表单 | 问题/返工原因、返工要求、整单返修 | 已有保留 | problemDesc/reworkReason/reworkRequirement/fullRework | 沿现有条件必填 | 不合格沿当前返工流程 | [§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI10-003 | 处理表单/详情 | 验收日期、附件、自定义字段、备注 | 已有保留 | acceptanceDate/attachmentUrls/customData/remark | 沿原规则 | 检验人和时间记录由现有机制维护 | [§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI10-004 | 详情 | 项目技术附件 | 新增共用展示 | 项目技术准备最新记录 | 只读；有则显示 | 不复制附件，不删除技术操作记录 | [§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |
| UI10-005 | 所有质量验收界面 | 仓库选择 | 不新增 | 无 | 不要求 | 只有验收入库要选仓库 | [§3、6](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020)、[PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021)、[PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) |

**按钮与交互：** 检验处理仍需质量权限；自动初验不授予工序操作人检验权限。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目/订单 | queryParams.projectId | [index.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L39) |
| 筛选 | 工序任务 | queryParams.processTaskId | [index.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L47) |
| 筛选 | 验收单号 | queryParams.acceptanceNo | [index.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L50) |
| 筛选 | 验收状态 | queryParams.status | [index.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L58) |
| 表列/明细列 | 验收单号 | acceptanceNo | [index.vue:146](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L146) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L147) |
| 表列/明细列 | 检验人 | inspectorUserName | [index.vue:148](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L148) |
| 表列/明细列 | 本批数量 | batchQty | [index.vue:149](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L149) |
| 表列/明细列 | 合格数量 | qualifiedQty | [index.vue:150](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L150) |
| 表列/明细列 | 不合格数量 | unqualifiedQty | [index.vue:151](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L151) |
| 表列/明细列 | 验收日期 | acceptanceDate | [index.vue:152](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L152) |
| 表列/明细列 | 状态 | status | [index.vue:153](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L153) |
| 表列/明细列 | 结果 | result | [index.vue:160](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L160) |
| 表列/明细列 | 检验备注 | remark | [index.vue:165](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L165) |
| 表列/明细列 | 操作 | id | [index.vue:166](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L166) |
| 表单 | 验收单号 | formData.acceptanceNo | [index.vue:338](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L338) |
| 表单 | 项目/订单 | formData.projectId | [index.vue:341](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L341) |
| 表单 | 验收日期 | formData.acceptanceDate | [index.vue:350](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L350) |
| 表单 | 本批数量 | formData.batchQty | [index.vue:368](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L368) |
| 表单 | 合格数量 | formData.qualifiedQty | [index.vue:379](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L379) |
| 表单 | 不合格数量 | formData.unqualifiedQty | [index.vue:390](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L390) |
| 表单 | 返工原因 | formData.reworkReason | [index.vue:408](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L408) |
| 表单 | 返工要求 | formData.reworkRequirement | [index.vue:418](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L418) |
| 表单 | 验收附件 | formData.attachmentUrls | [index.vue:435](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L435) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:438](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L438) |
| 表单 | 备注 | formData.remark | [index.vue:441](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L441) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:243](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L243) |
| 详情卡 | 工序名称 | {{ detail.processName &#124;&#124; (detail.processTaskId ? '名称不可用' : '—') }} | [index.vue:244](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L244) |
| 详情卡 | 验收类型 | {{ getAcceptanceTypeLabel(detail.acceptanceType) }} | [index.vue:245](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L245) |
| 详情卡 | 验收日期 | {{ displayDate(detail.acceptanceDate) }} | [index.vue:246](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L246) |
| 详情卡 | 检验人 | {{ detail.inspectorUserName?.trim() &#124;&#124; (detail.inspectorUserId ? '名称不可用' : '未记录检验人') }} | [index.vue:247](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L247) |
| 详情卡 | 来源验收单号 | {{ detail.sourceAcceptanceNo &#124;&#124; (detail.sourceAcceptanceId ? '单号不可用' : '—') }} | [index.vue:248](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L248) |
| 详情卡 | 返修单号 | {{ detail.reworkNo &#124;&#124; (detail.reworkId ? '单号不可用' : '—') }} | [index.vue:249](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L249) |
| 详情卡 | 检验备注 | {{ detail.remark?.trim() &#124;&#124; '未记录意见' }} | [index.vue:250](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L250) |
| 概览卡 | 订单生产数量 | {{ formatDecimalDisplay(capacity.productQty) }} | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L93) |
| 概览卡 | 累计已验收 | {{ formatDecimalDisplay(capacity.acceptedQty) }} | [index.vue:97](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L97) |
| 概览卡 | 本次可验收 | {{ formatDecimalDisplay(capacity.remainingQty) }} | [index.vue:102](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L102) |
| 概览卡 | 质量验收详情 | {{ detail ? detail.acceptanceNo : '正在加载' }} | [index.vue:200](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L200) |
| 概览卡 | 验收单号 | {{ detail.acceptanceNo }} | [index.vue:216](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L216) |
| 概览卡 | 本批数量 | {{ formatDecimalDisplay(detail.batchQty) }} | [index.vue:230](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L230) |
| 概览卡 | 合格数量 | {{ formatDecimalDisplay(detail.qualifiedQty) }} | [index.vue:231](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L231) |
| 概览卡 | 不合格数量 | {{ formatDecimalDisplay(detail.unqualifiedQty) }} | [index.vue:232](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L232) |
| 概览卡 | 验收结果 | {{ getResultLabel(detail.result) }} | [index.vue:233](../yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue#L233) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [AcceptanceProcessPage.vue](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 实际验收数量 | form.batchQty | [AcceptanceProcessPage.vue:20](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L20) |
| H5单元 | 整单返修 | form.fullRework | [AcceptanceProcessPage.vue:27](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L27) |
| H5表单 | 合格数量 | form.qualifiedQty | [AcceptanceProcessPage.vue:31](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L31) |
| H5表单 | 不合格数量 | form.unqualifiedQty | [AcceptanceProcessPage.vue:38](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L38) |
| H5表单 | 问题描述 | form.problemDesc | [AcceptanceProcessPage.vue:48](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L48) |
| H5表单 | 返修要求 | form.reworkRequirement | [AcceptanceProcessPage.vue:54](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L54) |
| H5表单 | 备注 | form.remark | [AcceptanceProcessPage.vue:60](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L60) |
| 附件 | 验收附件 | form.attachmentUrls | [AcceptanceProcessPage.vue:69](../mobile-h5/src/views/applicationBusiness/AcceptanceProcessPage.vue#L69) |


<a id="page-11"></a>

## 11. 返工记录与返工完成

保留返工列表、详情、完成返工弹窗/卡片。

2026-10-30用户确认：返工记录及返工工费沿可见项目范围只读查看；新增、更正仍须既有返工操作权限，不扩大写入授权。

### 二期字段与处理规则

本页对照：[需求§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI11-001 | 列表/详情 | 返工单号、项目、来源验收、轮次、数量、状态 | 已有保留 | 既有返工字段 | 只读 | 维修及加工均沿返工/复验流程 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-002 | 表单/详情 | 返工工费合计 | 调整名称和分类 | costAmount | 当前有效明细合计；只读 | 归直接人工；逐月上报独立录入，不在完成时重复填写，不包括材料与外协 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-003 | 表单/列表/详情 | 返工工费日期 | 新增 | 明细feeDate；父feeDate仅旧单笔 | 授权人员选日期；默认当天 | 仅当天及以后；各明细按有效日期归月；新逐月费用不写父日期，上报即入成本 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-004 | 表单/详情 | 返工附件、完成备注 | 已有保留 | attachmentUrls/remark | 沿现有规则 | 不用新增提前或延后确认动作 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-005 | 详情 | 开始时间、完成时间、复验单号 | 已有保留 | startTime/finishTime/verifyAcceptanceNo | 只读 | 工费日期与这些实际时间不同 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-006 | 授权更正表单 | 工费金额、工费日期 | 新增更正入口 | 有效费用及审计 | 2026-10-08确认沿用`project:rework-record:update`及原项目数据范围 | 原金额和新金额可追溯，有权限才能修改 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) |
| UI11-007 | 跨月返工 | 月度实际工费明细、费用月份 | 2026-10-20已确认 | D02：逐月上报实际工费、不均摊 | 每月实际金额、费用日期及操作记录；未完成可新增，完成后只更正；沿用原权限和日期限制 | 不按总额/天数/月数拆分；每月上报即入实际成本，不等完成；总额为有效月记录之和，同笔不重复 | [§6、10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043) |

**按钮与交互：** 保留开始、完成、复验；合法费用更正不重复计算原工序初始费用。跨月按实际逐月填写，上报即入实际成本，不等返工完成；完成时不重复计费，不预填均摊结果。2026-10-21确认：返工完成后不再新增工费，只能按原权限更正已有有效记录；未完成的月度上报独立于完成返工表单，附件、备注及复验入口保留。

2026-11-09入口展示调整：PC完成返工窗口直接嵌入工费明细及“登记返工工费”入口，H5/小程序提供本单工费登记定位入口；保存仍走独立工费接口。完成前二次确认“返工完成后不能新增工费，请确认已登记完整”，保留已有工费授权更正；读取失败、保存中或有未处理草稿时先提示处理工费。

2026-10-21进一步确认：已作废返工保持只读。列表/详情及已有工费明细仍可查询，状态显示“已作废”；新增、更正、完成等写入口隐藏，已打开表单后的再次提交也必须校验只读状态，服务端同样拒绝写操作。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目/订单 | queryParams.projectId | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L30) |
| 筛选 | 返工单号 | queryParams.reworkNo | [index.vue:37](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L37) |
| 筛选 | 返工状态 | queryParams.status | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L46) |
| 表列/明细列 | 返工单 | displayName, reworkNo | [index.vue:78](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L78) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L81) |
| 表列/明细列 | 来源验收单号 | acceptanceNo | [index.vue:82](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L82) |
| 表列/明细列 | 轮次 | roundNo | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L83) |
| 表列/明细列 | 返工数量 | reworkQty | [index.vue:84](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L84) |
| 表列/明细列 | 状态 | status | [index.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L87) |
| 表列/明细列 | 返工原因 | reason | [index.vue:92](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L92) |
| 表列/明细列 | 返工要求 | requirement | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L93) |
| 表列/明细列 | 操作 | id, status | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L94) |
| 表单 | 返工单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:137](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L137) |
| 表单 | 返工成本 | finishForm.costAmount | [index.vue:140](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L140) |
| 表单 | 返工附件 | finishForm.attachmentUrls | [index.vue:151](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L151) |
| 表单 | 完成备注 | finishForm.remark | [index.vue:154](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L154) |
| 详情 | 返工单号 | reworkNo | [index.vue:186](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L186) |
| 详情 | 返工数量 | reworkQty | [index.vue:187](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L187) |
| 详情 | 项目名称 | projectName, projectId | [index.vue:188](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L188) |
| 详情 | 来源验收单号 | acceptanceNo, acceptanceId | [index.vue:189](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L189) |
| 详情 | 复验验收单号 | verifyAcceptanceNo, verifyAcceptanceId | [index.vue:190](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L190) |
| 详情 | 状态 | status | [index.vue:191](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L191) |
| 详情 | 开始时间 | startTime, status | [index.vue:192](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L192) |
| 详情 | 完成时间 | finishTime, status | [index.vue:193](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L193) |
| 详情卡 | 返工原因 | {{ detail.reason &#124;&#124; '-' }} | [index.vue:198](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L198) |
| 详情卡 | 返工要求 | {{ detail.requirement &#124;&#124; '-' }} | [index.vue:198](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L198) |
| 详情卡 | 完成备注 | {{ detail.remark?.trim() &#124;&#124; (isReworkPending(detail.status) ? '尚无完成备注' : '未记录意见') }} | [index.vue:198](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L198) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:69](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L69) |
| 概览卡 | REWORK DETAIL | {{ detail.displayName &#124;&#124; detail.reworkNo }} | [index.vue:177](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L177) |
| 概览卡 | 当前状态 | {{ statusMeta(detail.status).label }} | [index.vue:179](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L179) |
| 概览卡 | 返工轮次 | {{ detail.roundNo }} | [index.vue:180](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L180) |
| 概览卡 | 返工成本 | {{ formatDecimalDisplay(detail.costAmount ?? '-') }} | [index.vue:181](../yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue#L181) |

**H5：** [ReworkPage.vue](../mobile-h5/src/views/ReworkPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 附件 | 返工附件 | 由模板/子组件展示，未见静态prop绑定 | [ReworkPage.vue:85](../mobile-h5/src/views/ReworkPage.vue#L85) |
| H5表单 | 返工成本 | finishForms[recordKey(item.id)].costAmount | [ReworkPage.vue:103](../mobile-h5/src/views/ReworkPage.vue#L103) |
| H5表单 | 完成备注 | finishForms[recordKey(item.id)].remark | [ReworkPage.vue:123](../mobile-h5/src/views/ReworkPage.vue#L123) |
| 详情卡 | 原验收单 | {{ item.acceptanceNo &#124;&#124; (item.acceptanceId ? '验收单号不可用' : '—') }} | [ReworkPage.vue:53](../mobile-h5/src/views/ReworkPage.vue#L53) |
| 详情卡 | 复验单 | {{ item.verifyAcceptanceNo &#124;&#124; '验收单号不可用' }} | [ReworkPage.vue:57](../mobile-h5/src/views/ReworkPage.vue#L57) |
| 详情卡 | 不合格原因 | {{ item.reason &#124;&#124; '未记录' }} | [ReworkPage.vue:61](../mobile-h5/src/views/ReworkPage.vue#L61) |
| 详情卡 | 整改要求 | {{ item.requirement &#124;&#124; '未记录' }} | [ReworkPage.vue:65](../mobile-h5/src/views/ReworkPage.vue#L65) |
| 详情卡 | 开始整改 | {{ formatDateTime(item.startTime) }} | [ReworkPage.vue:72](../mobile-h5/src/views/ReworkPage.vue#L72) |
| 详情卡 | 完成整改 | {{ formatDateTime(item.finishTime) }} | [ReworkPage.vue:76](../mobile-h5/src/views/ReworkPage.vue#L76) |
| 详情卡 | 返工成本 | {{ formatDisplayNumber(item.costAmount) }} | [ReworkPage.vue:80](../mobile-h5/src/views/ReworkPage.vue#L80) |


<a id="page-12"></a>

## 12. 采购申请与计划列表

2026-10-10用户确认（PH2-076）：计划审批与采购审批拆成独立入口、列表、表单及流程设置，PC与uni-app H5/小程序同步。采购沿用现有物料明细及采购流程，计划使用独立待配置流程，配置前禁止提交；复用单据存储，不新建第二套采购审批引擎。

### 二期字段与处理规则

本页对照：[需求§7](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)。

2026-11-20 确认（[PH2-097](PHASE2_DEVELOPMENT_TASKS.md#ph2-097)）：下表物料下拉和回填规则适用于历史采购。新采购表单改为手填物料名称、规格型号和单位，三项均必填，采购节点有权办理人可修改三项并定价。批准内容作为入库快照，仓库确认时再关联同租户匹配的档案。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI12-001 | 申请表单 | 计划名称、类型、供应商、预算、内容、原因、附件、备注 | 已有保留 | 现有计划字段 | 沿原校验 | 采购定价变化不影响非采购类型 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-002 | 采购分组 | 归属类型 | 新增 | 建议ownerType | 必选：项目/公司 | 公司采购不是公司费用直接入账 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-003 | 采购分组 | 项目 | 已有调整 | purchaseItems[].projectId | 项目归属时必选 | 一张申请可A项目/B项目/公司分组 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-004 | 采购明细 | 物料、单位、采购数量 | 已有调整 | materialId/unit/qty | 物料和数量必填；数量为正整数，单位回显 | 2026-10-08确认数量不接受小数；申请人不填采购单价，随PH2-028补增量回归 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI12-005 | 采购明细/详情 | 产品/物料名称 | 已有保留 | materialName | 选择物料回显 | 项目和公司分组均展示，不用内部ID代替名称 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-006 | 采购明细/详情 | 规格型号 | 新增展示 | 物料档案specModel；现采购行需补响应 | 只读回填 | 需求§7已列规格；现PurchaseItems未单列，PC/H5及后续审批同步补齐 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-007 | 采购申请明细 | 单价 | 移除申请输入 | unitPrice | 申请阶段为空 | 不再从物料档案带价格到采购申请，不能提交0代替未知 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-008 | 申请列表/详情 | 申请金额/采购总金额 | 已有调整 | amount | 未定价显示待定价 | 采购节点定价后显示计算总价；不是申请人自由输入 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |
| UI12-009 | 采购详情 | 项目/公司归属、采购单价、行金额 | 已有＋新增展示 | 采购明细及有效价格 | 只读；阶段可见 | 未定价与0区分，后续审批用新金额 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025)、[PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026)、[PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) |

**按钮与交互：** 保留流程申请/提交与已有动作权限；2026-10-08用户确认按节点采购权限识别采购节点，采购流程缺此节点不允许保存；缺采购节点或节点无采购角色人员时明确不能发起。审批到采购节点由有当前办理权的采购人员填价，未填完整不允许通过。不添加采购退货入口。

采购表组件当前group.projectId是分组位置，不是另一主项目字段；公司标识应加在该分组/明细归属处。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 计划名称 | queryParams.planNo | [index.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L49) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L58) |
| 筛选 | 计划类型 | queryParams.planType | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L64) |
| 筛选 | 审批状态 | queryParams.status | [index.vue:73](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L73) |
| 表列/明细列 | 计划名称 | planNo | [index.vue:106](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L106) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:107](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L107) |
| 表列/明细列 | 计划类型 | planType | [index.vue:108](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L108) |
| 表列/明细列 | 供应商 | supplier | [index.vue:111](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L111) |
| 表列/明细列 | 申请金额 | amount | [index.vue:114](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L114) |
| 表列/明细列 | 预算金额 | budget | [index.vue:117](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L117) |
| 表列/明细列 | 附件 | attachmentUrls | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L120) |
| 表列/明细列 | 申请人 | applicantUserName | [index.vue:123](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L123) |
| 表列/明细列 | 状态 | status | [index.vue:124](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L124) |
| 表列/明细列 | 提交时间 | submitTime | [index.vue:134](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L134) |
| 表列/明细列 | 备注 | remark | [index.vue:135](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L135) |
| 表列/明细列 | 操作 | id | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L136) |
| 表单 | 撤回原因 | withdrawReason | [index.vue:215](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue#L215) |

**PC：** [PlanApprovalForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 计划名称 | formData.planNo | [PlanApprovalForm.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L45) |
| 表单 | 项目 | formData.projectId | [PlanApprovalForm.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L52) |
| 表单 | 计划类型 | formData.planType | [PlanApprovalForm.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L58) |
| 表单 | 供应商 | formData.supplier | [PlanApprovalForm.vue:75](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L75) |
| 表单 | 申请金额 | formData.amount | [PlanApprovalForm.vue:78](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L78) |
| 表单 | 预算金额 | formData.budget | [PlanApprovalForm.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L87) |
| 表单 | 计划内容 | formData.content | [PlanApprovalForm.vue:111](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L111) |
| 表单 | 申请原因 | formData.reason | [PlanApprovalForm.vue:121](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L121) |
| 表单 | 附件 | formData.attachmentUrls | [PlanApprovalForm.vue:142](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L142) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [PlanApprovalForm.vue:145](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L145) |
| 表单 | 备注 | formData.remark | [PlanApprovalForm.vue:152](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L152) |
| 详情卡 | 申请金额 | {{ formatDecimalDisplay(formData.amount, '—') }} | [PlanApprovalForm.vue:169](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L169) |
| 详情卡 | 预算金额 | {{ formData.budget &#124;&#124; '—' }} | [PlanApprovalForm.vue:170](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L170) |
| 概览卡 | PLAN REQUEST | {{ dialogTitle }} | [PlanApprovalForm.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalForm.vue#L28) |

**PC：** [PurchaseItems.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表列/明细列 | # | 由模板/子组件展示，未见静态prop绑定 | [PurchaseItems.vue:13](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L13) |
| 表列/明细列 | 物料 | item, index | [PurchaseItems.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L14) |
| 表列/明细列 | 采购数量 | item, index | [PurchaseItems.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L15) |
| 表列/明细列 | 单价（元） | item, index | [PurchaseItems.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L16) |
| 表列/明细列 | 金额（元） | item | [PurchaseItems.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L17) |
| 表列/明细列 | 操作 | index | [PurchaseItems.vue:18](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PurchaseItems.vue#L18) |

**PC：** [PlanApprovalDetailDialog.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 详情 | 计划名称 | planNo | [PlanApprovalDetailDialog.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L62) |
| 详情 | 项目名称 | projectId, projectName | [PlanApprovalDetailDialog.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L63) |
| 详情 | 计划类型 | planType | [PlanApprovalDetailDialog.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L64) |
| 详情 | 供应商 | supplier | [PlanApprovalDetailDialog.vue:67](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L67) |
| 详情 | 申请金额 | amount | [PlanApprovalDetailDialog.vue:68](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L68) |
| 详情 | 预算金额 | budget | [PlanApprovalDetailDialog.vue:69](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L69) |
| 详情 | 申请人 | applicantUserName, applicantUserId | [PlanApprovalDetailDialog.vue:70](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L70) |
| 详情 | 申请部门 | applicantDeptName, applicantDeptId | [PlanApprovalDetailDialog.vue:73](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L73) |
| 详情 | 提交时间 | submitTime | [PlanApprovalDetailDialog.vue:76](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L76) |
| 详情 | 通过时间 | approveTime | [PlanApprovalDetailDialog.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L79) |
| 详情 | 创建时间 | createTime | [PlanApprovalDetailDialog.vue:82](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L82) |
| 概览卡 | 计划类型 | {{ getPlanApprovalTypeLabel(detail.planType) }} | [PlanApprovalDetailDialog.vue:38](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L38) |
| 概览卡 | 供应商 | {{ detail.supplier &#124;&#124; '-' }} | [PlanApprovalDetailDialog.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L42) |
| 概览卡 | 申请金额 | {{ formatDecimalDisplay(detail.amount, '-') }} | [PlanApprovalDetailDialog.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L46) |
| 概览卡 | 预算金额 | {{ detail.budget &#124;&#124; '-' }} | [PlanApprovalDetailDialog.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue#L50) |

**H5：** [ApplicationFormPage.vue](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | form.projectId | [ApplicationFormPage.vue:15](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L15) |
| H5表单 | 单据号 | documentNo | [ApplicationFormPage.vue:22](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L22) |
| H5表单 | 计划名称 | form.planNo | [ApplicationFormPage.vue:29](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L29) |
| H5表单 | 申请人 | 由模板/子组件展示，未见静态prop绑定 | [ApplicationFormPage.vue:31](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L31) |
| H5表单 | 申请部门 | 由模板/子组件展示，未见静态prop绑定 | [ApplicationFormPage.vue:32](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L32) |
| H5表单 | 费用类型 | form.costType | [ApplicationFormPage.vue:61](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L61) |
| H5表单 | 金额 | form.amount | [ApplicationFormPage.vue:67](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L67) |
| H5表单 | 发生日期 | form.occurDate | [ApplicationFormPage.vue:74](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L74) |
| H5表单 | 费用说明 | form.description | [ApplicationFormPage.vue:80](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L80) |
| H5表单 | 申请金额 | form.amount | [ApplicationFormPage.vue:91](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L91) |
| H5表单 | 预算金额 | form.budget | [ApplicationFormPage.vue:97](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L97) |
| H5表单 | 计划内容 | form.content | [ApplicationFormPage.vue:102](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L102) |
| 附件 | 附件 | form.attachmentUrls | [ApplicationFormPage.vue:108](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L108) |
| H5表单 | 申请原因 | form.reason | [ApplicationFormPage.vue:115](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L115) |
| H5表单 | AI 风险等级 | 由模板/子组件展示，未见静态prop绑定 | [ApplicationFormPage.vue:122](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L122) |
| H5表单 | 备注 | form.remark | [ApplicationFormPage.vue:128](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L128) |
| 共享选择表单 | 物料 | item.materialId | [ApplicationFormPage.vue:143](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L143) |
| H5表单 | 数量 | item.qty | [ApplicationFormPage.vue:144](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L144) |
| H5表单 | 单价 | item.unitPrice | [ApplicationFormPage.vue:150](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L150) |
| H5表单 | 备注 | item.remark | [ApplicationFormPage.vue:155](../mobile-h5/src/views/applicationBusiness/ApplicationFormPage.vue#L155) |

**H5：** [ApplicationListPage.vue](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [ApplicationListPage.vue:26](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L26) |
| H5表单 | 单据号 | keyword | [ApplicationListPage.vue:27](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L27) |
| 附件 | 附件 | attachmentUrls | [ApplicationListPage.vue:177](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L177) |
| H5表单 | 原因 | reason | [ApplicationListPage.vue:212](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L212) |
| 详情卡 | 申请部门 | {{ detail.applicantDeptName &#124;&#124; '—' }} | [ApplicationListPage.vue:152](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L152) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(detail.createTime, '—') }} | [ApplicationListPage.vue:153](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L153) |
| 概览卡 | 申请类型 | {{ definition.title }} | [ApplicationListPage.vue:145](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L145) |
| 概览卡 | 申请金额 | {{ detail.amount == null &#124;&#124; detail.amount === '' ? '—' : `${formatDisplayNumber(detail.amount)} 元` }} | [ApplicationListPage.vue:146](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L146) |
| 概览卡 | 领料明细 | {{ detail.items?.length ?? 0 }} 项&lt;/strong&gt;&lt;/article&gt;               &lt;article&gt;&lt;span&gt;申请人&lt;/span&gt;&lt;strong&gt;{{ detail.applicantUserName &#124;&#124; '—' }} | [ApplicationListPage.vue:147](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L147) |
| 概览卡 | 风险等级 | {{ detailRiskText }} | [ApplicationListPage.vue:149](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L149) |

已核对动态字段定义：计划来源（planApprovalNo，[ApplicationListPage.vue:420](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L420)）；费用类型（costType，[ApplicationListPage.vue:421](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L421)）；申请金额（amount，[ApplicationListPage.vue:422](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L422)）；发生日期（occurDate，[ApplicationListPage.vue:423](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L423)）；费用说明（description，[ApplicationListPage.vue:424](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L424)）；计划来源（planApprovalNo，[ApplicationListPage.vue:427](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L427)）；领料原因（reason，[ApplicationListPage.vue:428](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L428)）；计划类型（planType，[ApplicationListPage.vue:431](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L431)）；供应商（supplier，[ApplicationListPage.vue:432](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L432)）；申请金额（amount，[ApplicationListPage.vue:433](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L433)）；预算金额（budget，[ApplicationListPage.vue:434](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L434)）；计划内容（content，[ApplicationListPage.vue:435](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L435)）；备注（remark，[ApplicationListPage.vue:440](../mobile-h5/src/views/applicationBusiness/ApplicationListPage.vue#L440)）。

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [PlanApplicationRecords.vue](../mobile-h5/src/views/components/PlanApplicationRecords.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 |  | filters.projectId | [PlanApplicationRecords.vue:11](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L11) |
| 附件 | 附件 | 由模板/子组件展示，未见静态prop绑定 | [PlanApplicationRecords.vue:160](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L160) |
| 详情卡 | 项目名称 | {{ relatedName(item.projectName, item.projectId) }} | [PlanApplicationRecords.vue:60](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L60) |
| 详情卡 | 计划类型 | {{ item.planType &#124;&#124; '—' }} | [PlanApplicationRecords.vue:61](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L61) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(item.createTime, item.createTime ? '时间异常' : '—') }} | [PlanApplicationRecords.vue:62](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L62) |
| 详情卡 | 申请金额 | {{ formatAmount(item.amount) }} | [PlanApplicationRecords.vue:63](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L63) |
| 详情卡 | 计划名称 | {{ selectedPlan.planNo }} | [PlanApplicationRecords.vue:146](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L146) |
| 详情卡 | 项目名称 | {{ relatedName(selectedPlan.projectName, selectedPlan.projectId) }} | [PlanApplicationRecords.vue:147](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L147) |
| 详情卡 | 计划类型 | {{ selectedPlan.planType &#124;&#124; '—' }} | [PlanApplicationRecords.vue:148](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L148) |
| 详情卡 | 供应商 | {{ selectedPlan.supplier &#124;&#124; '—' }} | [PlanApplicationRecords.vue:149](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L149) |
| 详情卡 | 申请金额 | {{ formatAmount(selectedPlan.amount) }} | [PlanApplicationRecords.vue:150](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L150) |
| 详情卡 | 预算金额 | {{ formatAmount(selectedPlan.budget) }} | [PlanApplicationRecords.vue:151](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L151) |
| 详情卡 | 申请人 | {{ relatedName(selectedPlan.applicantUserName, selectedPlan.applicantUserId) }} | [PlanApplicationRecords.vue:152](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L152) |
| 详情卡 | 申请部门 | {{ relatedName(selectedPlan.applicantDeptName, selectedPlan.applicantDeptId) }} | [PlanApplicationRecords.vue:153](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L153) |
| 详情卡 | 提交时间 | {{ formatDisplayDateTime(selectedPlan.submitTime, selectedPlan.submitTime ? '时间异常' : '—') }} | [PlanApplicationRecords.vue:154](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L154) |
| 详情卡 | 通过时间 | {{ formatDisplayDateTime(selectedPlan.approveTime, selectedPlan.approveTime ? '时间异常' : '—') }} | [PlanApplicationRecords.vue:155](../mobile-h5/src/views/components/PlanApplicationRecords.vue#L155) |


<a id="page-13"></a>

## 13. 审批中心：采购节点定价

沿我的审批列表与当前任务详情；只采购角色当前任务开放价格区，其他审批详情只读。

### 二期字段与处理规则

本页对照：[需求§7](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI13-001 | 列表/详情 | 申请单号、业务类型、项目、申请人/部门、节点 | 已有保留 | 审批申请与任务字段 | 只读 | 继续区分我的待办/已办 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-002 | 采购节点表单 | 每条物料采购单价 | 新增可编辑区 | purchaseItems[].unitPrice | 必填；大于0 | 仅有采购角色且可办理该任务者可填 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-003 | 采购节点表单 | 行金额 | 已有计算展示调整 | qty×unitPrice | 只读 | 2026-10-08确认：整数数量×最多两位单价直接计算，各行直接相加，不四舍五入 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-004 | 采购节点详情 | 产品名称、规格型号、数量、单位、项目/公司归属 | 已有＋补齐规格展示 | 采购明细及物料档案 | 只读 | 让采购人员能确认正在定价的是哪种物料，不因定价页复用漏规格 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-005 | 采购节点表单/后续详情 | 总金额 | 已有调整 | amount | 只读 | 根据全部行重新计算；后续节点使用新值 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-006 | 审批表单 | 审批意见 | 已有保留 | reason | 沿现有校验 | 采购节点退回即驳回该流程 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |
| UI13-007 | 操作校验 | 未定价明细提示 | 新增 | 价格完整性校验结果 | 定位到缺价行 | 缺价、0价均禁止通过，流程也不能结束 | [§7](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027)、[PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) |

**按钮与交互：** 采购通过前必须定价；普通用户不能通过伪造请求填价。原审批流程金额分支仅核对已有配置，不新增用户未批准的金额路由。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 业务类型 | queryParams.applicationType | [index.vue:22](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L22) |
| 表列/明细列 | 申请单号 | applicationNo | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L48) |
| 表列/明细列 | 业务类型 | applicationType | [index.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L49) |
| 表列/明细列 | 项目名称 | projectName, projectId | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L53) |
| 表列/明细列 | 申请人 | applicantUserName, applicantUserId | [index.vue:56](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L56) |
| 表列/明细列 | 申请部门 | applicantDeptName, applicantDeptId | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L59) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:68](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L68) |

已核对动态字段定义：申请单号（applyNo，[index.vue:253](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L253)）；项目名称（project，[index.vue:254](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L254)）；申请人（applicant，[index.vue:255](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L255)）；申请部门（department，[index.vue:256](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L256)）；费用类型（costType，[index.vue:257](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L257)）；费用金额（amount，[index.vue:258](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L258)）；发生日期（occurDate，[index.vue:259](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L259)）；费用说明（description，[index.vue:260](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L260)）；创建时间（createTime，[index.vue:261](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L261)）；申请单号（requisitionNo，[index.vue:264](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L264)）；项目名称（project，[index.vue:265](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L265)）；申请人（applicant，[index.vue:266](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L266)）；申请部门（department，[index.vue:267](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L267)）；申请原因（reason，[index.vue:268](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L268)）；物料明细（items，[index.vue:269](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L269)）；创建时间（createTime，[index.vue:276](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L276)）；计划单号（planNo，[index.vue:279](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L279)）；项目名称（project，[index.vue:280](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L280)）；申请人（applicant，[index.vue:281](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L281)）；申请部门（department，[index.vue:282](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L282)）；计划类型（planType，[index.vue:283](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L283)）；供应商（supplier，[index.vue:284](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L284)）；计划金额（amount，[index.vue:285](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L285)）；预算金额（budget，[index.vue:286](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L286)）；计划内容（content，[index.vue:287](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L287)）；申请原因（reason，[index.vue:288](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L288)）；备注（remark，[index.vue:289](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L289)）；提交时间（submitTime，[index.vue:290](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L290)）；创建时间（createTime，[index.vue:291](../yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue#L291)）。

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**PC：** [ProjectApplicationApprovalActions.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectApplicationApprovalActions.vue)

该组件以子组件/动态配置渲染，字段继续见所属业务页及下列动态定义，不据此视为“没有字段”。

**H5：** [ApprovalTaskListPage.vue](../mobile-h5/src/views/ApprovalTaskListPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 详情卡 | 当前节点 | {{ task.taskName &#124;&#124; '审批处理中' }} | [ApprovalTaskListPage.vue:102](../mobile-h5/src/views/ApprovalTaskListPage.vue#L102) |
| 详情卡 | 所属项目 | {{ relatedName(task.projectName, task.projectId) }} | [ApprovalTaskListPage.vue:106](../mobile-h5/src/views/ApprovalTaskListPage.vue#L106) |
| 详情卡 | 申请人 | {{ relatedName(task.applicantUserName, task.applicantUserId) }} | [ApprovalTaskListPage.vue:110](../mobile-h5/src/views/ApprovalTaskListPage.vue#L110) |
| 概览卡 | 业务筛选 | {{ activeTypeLabel }} | [ApprovalTaskListPage.vue:39](../mobile-h5/src/views/ApprovalTaskListPage.vue#L39) |
| 概览卡 | 加载失败 | {{ loadError }} | [ApprovalTaskListPage.vue:139](../mobile-h5/src/views/ApprovalTaskListPage.vue#L139) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**H5：** [ApprovalDetailPage.vue](../mobile-h5/src/views/ApprovalDetailPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 附件 | 业务附件 | 由模板/子组件展示，未见静态prop绑定 | [ApprovalDetailPage.vue:112](../mobile-h5/src/views/ApprovalDetailPage.vue#L112) |
| H5表单 | 审批意见 | reason | [ApprovalDetailPage.vue:218](../mobile-h5/src/views/ApprovalDetailPage.vue#L218) |
| 详情卡 | 申请部门 | {{ relatedName(detail.application.applicantDeptName, detail.application.applicantDeptId) }} | [ApprovalDetailPage.vue:85](../mobile-h5/src/views/ApprovalDetailPage.vue#L85) |
| 详情卡 | 当前任务 | {{ detail.application.taskName &#124;&#124; '-' }} | [ApprovalDetailPage.vue:86](../mobile-h5/src/views/ApprovalDetailPage.vue#L86) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(detail.application.createTime, detail.application.createTime ? '时间异常' : '—') }} | [ApprovalDetailPage.vue:87](../mobile-h5/src/views/ApprovalDetailPage.vue#L87) |
| 详情卡 | 处理时间 | {{ formatDisplayDateTime(detail.application.endTime, '时间异常') }} | [ApprovalDetailPage.vue:88](../mobile-h5/src/views/ApprovalDetailPage.vue#L88) |
| 详情卡 | 当前意见 | {{ detail.application.reason }} | [ApprovalDetailPage.vue:89](../mobile-h5/src/views/ApprovalDetailPage.vue#L89) |
| 详情卡 | 物料名称 | {{ relatedName(item.materialName, item.materialId) }} | [ApprovalDetailPage.vue:140](../mobile-h5/src/views/ApprovalDetailPage.vue#L140) |
| 详情卡 | 数量 | {{ formatDisplayNumber(item.qty) }} | [ApprovalDetailPage.vue:141](../mobile-h5/src/views/ApprovalDetailPage.vue#L141) |
| 详情卡 | 单价 | {{ amountText(item.unitPrice) }} | [ApprovalDetailPage.vue:142](../mobile-h5/src/views/ApprovalDetailPage.vue#L142) |
| 详情卡 | 总价 | {{ amountText(item.amount) }} | [ApprovalDetailPage.vue:143](../mobile-h5/src/views/ApprovalDetailPage.vue#L143) |
| 概览卡 | 详情加载失败 | {{ loadError }} | [ApprovalDetailPage.vue:14](../mobile-h5/src/views/ApprovalDetailPage.vue#L14) |
| 概览卡 | 申请类型 | {{ typeText(detail.application.applicationType) }} | [ApprovalDetailPage.vue:68](../mobile-h5/src/views/ApprovalDetailPage.vue#L68) |
| 概览卡 | 申请金额 | {{ amountText(detail.application.amount) }} | [ApprovalDetailPage.vue:72](../mobile-h5/src/views/ApprovalDetailPage.vue#L72) |
| 概览卡 | 申请人 | {{ relatedName(detail.application.applicantUserName, detail.application.applicantUserId) }} | [ApprovalDetailPage.vue:76](../mobile-h5/src/views/ApprovalDetailPage.vue#L76) |
| 概览卡 | 风险等级 | {{ riskText(aiResult?.riskLevel) }} | [ApprovalDetailPage.vue:80](../mobile-h5/src/views/ApprovalDetailPage.vue#L80) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。


<a id="page-14"></a>

## 14. 仓库档案（自建新增）

2026-11-04用户确认：仓库新增/编辑增加“单价必填”开关（`initialPriceRequired`），控制本仓首次库存初始化；旧仓和新仓默认开启，成品库可关闭，由用户配置，不能根据仓库名称猜测用途。沿原仓库新增/修改权限，初始化仍用独立初始化权限。[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)

2026-10-22入口权限补充：已有入库、出库或库存查看权限的账号可查看真实仓名并进入对应仓库；业务查询与操作继续各自菜单权限，不附带仓库维护、出入库操作或库存修改授权。

2026-10-22已选自建，新增仓库列表/表单/详情，详情包含该仓库存和出入库记录。API映射仅保留备选说明，本轮不实施。

同日最新确认：仓库菜单下按实际仓库进入详情，在本仓查看库存、入库和出库记录并办理业务。直接办理的出入库单固定本仓；领料申请保持独立的多行、多物料、多仓库选择，审批成功后按仓形成领料出库单，在对应仓库内展示并追溯原领料单，不重复扣库或记成本。

同日实施确认：原默认仓库存统一迁移到“物料库”，不保留“默认仓库”入口或自动默认选项；历史单据/流水仍可追溯，业务显示实际仓库名称。

2026-11-03最终菜单确认：侧栏不再显示单个仓库及仓库档案子菜单，仅保留“仓库 → 仓库管理”，点击进入仓库列表，再从列表进入实际仓库。已有业务导航权限可读目录并进入仓内，档案查看/维护与具体业务操作仍按原权限执行。

同日补充确认：已核实的历史`123`入库及对应流水、`A01`草稿出库也归各自租户的物料库；不新增两个独立仓。仅更新业务仓关联，数量/金额及原操作审计不变，归档库存不重复计入。

### 二期字段与处理规则

本页对照：[需求§8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)；[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)为未选API分支。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI14-001 | 菜单/列表/选择/详情 | 仓库标识、仓库名称 | 选仓基础资料 | 真实仓库档案 | 仓库下按实际仓库显示入口，进入本仓详情；提交稳定标识 | 本仓库存与入出库记录均由服务端按仓限定；不额外要求单仓授权，不自动扩大业务权限 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |
| UI14-002 | 列表/详情 | 可用/停用状态 | 停用条件已确认 | 仓库可用状态 | 按权限维护 | 库存清零且相关入库/领料单全部处理完才允许停用；有库存或未完单据时拒绝并中文提示原因 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI14-003 | 详情/库存明细 | 存货名称、规格型号、单位、库存数量 | 已确认最低字段 | 物料资料及仓库+物料余额 | 只读，按选定仓库查询 | 库存数量为该仓当前结存，不以全公司总量或单次出入库数量替代 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |
| UI14-004 | API映射详情 | 本地标识、对方仓库标识 | 未选API分支，本轮不实施 | 接口映射 | 仅管理人员；普通领料不手填 | 接口方提供资料，业务方不用再次确认接口能否支持 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI14-005 | 详情/出入库明细 | 入库时间、出库时间 | 已确认最低字段 | 实际入库、领料/出库单据与流水 | 只读，分别展示对应业务时间 | 按每次业务记录保留，不用操作时间或仓库主档最近时间替代 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |
| UI14-006 | 详情/出入库及批次明细 | 数量、单价 | 已确认最低字段 | 单据明细、入库批次和领用批次成本 | 只读；单价8位，计算过程多位、汇总后四舍五入至最终金额2位 | 数量为本次出入库数量；单价按实际批次展示，跨批次不统一替换为最新价 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |
| UI14-007 | 详情/操作记录 | 操作人、操作时间 | 已确认最低字段 | 对应单据/流水的操作记录 | 只读，显示人员名称与实际操作时间 | 与入库时间、出库时间分别保留，不覆盖历史操作记录 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |
| UI14-008 | 详情/出入库及批次明细 | 入库单号 | 已确认最低字段 | 来源入库单与批次关联 | 只读，支持追溯原入库记录 | 多次入库、跨批次领用分别保留来源单号，不合并成仓库主档单值 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) |

**按钮与交互：** 仓库维护、库存查看仅做菜单权限并在接口校验，不做单个仓库授权；不增加仓库人员/角色范围配置。租户隔离及库存之外的项目数据权限保留，不追加库位/盘点/调拨/退料/采购退货。

D03已确认自建；D06最低11项字段、仅菜单权限及停用规则已确认。仓库基础资料与库存/出入库明细分别落点，实际录入资料和角色菜单配置不再作为字段及权限模型待确认事项；本次不自动赋权，也不表示页面已实现。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-15"></a>

## 15. 物料档案及分仓库存

物料档案保留；在库存查看中增加仓库维度和入库明细入口。

### 二期字段与处理规则

本页对照：[需求§8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI15-001 | 表单/列表/详情 | 物料编码、名称、规格、单位、档案状态 | 已有保留 | materialCode/materialName/specModel/unit/status | 沿现有规则 | API方案由映射连接，不由用户手输外部ID | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-002 | 表单/列表/详情 | 安全库存、最大库存、预警等级 | 已有基线 | safeStock/maxStock/warningLevel | 保持既有功能边界 | 二期未新增分仓预警算法 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-003 | 筛选/库存明细 | 仓库 | 新增 | 仓库选择 | 查询选填；出入库创建时必选 | 不同仓库库存分开 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-004 | 库存列表/详情 | 当前库存、可用库存 | 已有调整 | currentStock/availableStock | 只读库存事实 | 明确当前是某仓还是汇总，领料可用数只取所选仓 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-005 | 详情 | 入库批次明细 | 新增展示 | 批次列表 | 只读 | 入库时间、仓库、数量、已领、剩余、原价、有效价 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-006 | 表单/详情 | 参考单价 | 已有调整 | referencePrice | 档案参考值 | 不能替代领料FIFO单价；不能申请时自动作为采购价 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-007 | 物料表单/库存详情 | 当前库存、可用库存 | 后续直接编辑已禁止 | 现PC物料表单字段及库存事实 | 初始确认后只读；接口拒绝直接改库存 | 仅第一次建立库存可确认初始数量与单价，之后通过出入库计算，不能以重新清零绕过初始化限制 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) |
| UI15-008 | 首次建立库存 | 初始数量、初始单价、初始批次来源及确认记录 | 2026-10-22已确认 | 初始库存确认及批次事实 | 首次确认数量和单价后生成可追溯初始批次；后续不得重置 | 为后续领料提供数量和成本来源；单价8位、计算过程多位，汇总后最终金额四舍五入2位，不能静默套参考价 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036) |

**按钮与交互：** 库存查看按新增权限；操作错误不能显示成库存为0。

2026-10-22用户已确认关闭后续直接库存编辑，仅首次建立库存确认初始数量和初始单价、生成可追溯初始批次；后续数量通过出入库计算。页面只读与后端禁止直接改数必须一致，不扩展成日常库存调整、盘点或批量重置功能。

2026-10-26用户确认：首次初始化按钮和接口使用独立初始化权限，授予租户166角色186/191/193/194并加入套餐111；不能仅凭仓库修改权限显示或执行，也不设单仓授权。

同日确认：初始化数量、单价均必填且大于0；没有库存暂不初始化，前后端同时拒绝零数量、零单价。

2026-11-04用户调整（覆盖上述统一单价必填）：首次初始化直接填写“名称”“初始库存”（必填），规格、单位选填；不再选物料。同名称＋规格＋单位精确复用档案，同仓业务历史仍防重。初始单价根据本仓`initialPriceRequired`显示必填或选填，填值仍大于0且最多8位小数；未填价的批次/流水显示“未定价/未计价”，不显示0元。可选价仓未填价成品正常出库，材料领料计成本仍需已定价；数量最多4位小数，原确认/取消/错误及出入库只读边界保留。[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)

2026-11-04用户进一步确认：初始库存默认0，允许以0确认，负数禁止；覆盖此前“初始数量必须大于0”的限制。零库存确认仍属于首次初始化，后续不得重复初始化或直接改库存；单价按本仓配置填写，填写时仍须大于0，不改变其他出入库数量规则。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 物料编码 | queryParams.materialCode | [index.vue:24](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L24) |
| 筛选 | 物料名称 | queryParams.materialName | [index.vue:25](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L25) |
| 筛选 | 规格型号 | queryParams.specModel | [index.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L26) |
| 筛选 | 预警等级 | queryParams.warningLevel | [index.vue:27](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L27) |
| 筛选 | 档案状态 | queryParams.status | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L28) |
| 表列/明细列 | 物料编码 | materialCode | [index.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L39) |
| 表列/明细列 | 物料名称 | materialName | [index.vue:40](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L40) |
| 表列/明细列 | 规格型号 | specModel | [index.vue:41](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L41) |
| 表列/明细列 | 单位 | unit | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L42) |
| 表列/明细列 | 当前库存 | currentStock | [index.vue:43](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L43) |
| 表列/明细列 | 可用库存 | availableStock | [index.vue:44](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L44) |
| 表列/明细列 | 安全库存 | safeStock | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L45) |
| 表列/明细列 | 预警 | warningLevel | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L46) |
| 表列/明细列 | 状态 | status | [index.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L47) |
| 表列/明细列 | 操作 | id | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L48) |
| 详情卡 | 物料编码 | {{ detail.materialCode }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 物料名称 | {{ detail.materialName }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 规格型号 | {{ detail.specModel &#124;&#124; '-' }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 计量单位 | {{ detail.unit }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 档案状态 | {{ getMaterialStatusLabel(detail.status) }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 最大库存 | {{ formatDecimalDisplay(detail.maxStock, '-') }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 详情卡 | 预警等级 | {{ getWarningMeta(detail.warningLevel).label }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L65) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L34) |
| 概览卡 | 物料档案详情 | {{ detail?.materialName &#124;&#124; '正在加载' }} | [index.vue:56](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L56) |
| 概览卡 | 当前库存 | {{ formatDecimalDisplay(detail.currentStock, '-') }} | [index.vue:61](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L61) |
| 概览卡 | 可用库存 | {{ formatDecimalDisplay(detail.availableStock, '-') }} | [index.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L62) |
| 概览卡 | 参考单价 | {{ formatDecimalDisplay(detail.referencePrice, '-') }} | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue#L63) |

**PC：** [MaterialForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 物料编码 | formData.materialCode | [MaterialForm.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L50) |
| 表单 | 物料名称 | formData.materialName | [MaterialForm.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L60) |
| 表单 | 规格型号 | formData.specModel | [MaterialForm.vue:70](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L70) |
| 表单 | 计量单位 | formData.unit | [MaterialForm.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L80) |
| 表单 | 安全库存 | formData.safeStock | [MaterialForm.vue:102](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L102) |
| 表单 | 最大库存 | formData.maxStock | [MaterialForm.vue:107](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L107) |
| 表单 | 当前库存 | formData.currentStock | [MaterialForm.vue:112](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L112) |
| 表单 | 可用库存 | formData.availableStock | [MaterialForm.vue:117](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L117) |
| 表单 | 参考单价 | formData.referencePrice | [MaterialForm.vue:133](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L133) |
| 表单 | 预警等级 | formData.warningLevel | [MaterialForm.vue:140](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L140) |
| 表单 | 档案状态 | formData.status | [MaterialForm.vue:149](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L149) |
| 概览卡 | 档案状态 | {{ formData.status === 0 ? '启用' : '停用' }} | [MaterialForm.vue:20](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/MaterialForm.vue#L20) |

**H5：** [MaterialsPage.vue](../mobile-h5/src/views/warehouse/MaterialsPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 物料名称 | query.materialName | [MaterialsPage.vue:33](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L33) |
| H5表单 | 物料编码 | query.materialCode | [MaterialsPage.vue:34](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L34) |
| H5表单 | 规格型号 | query.specModel | [MaterialsPage.vue:35](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L35) |
| H5单元 | 状态 | status | [MaterialsPage.vue:124](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L124) |
| H5表单 | 物料编码 | form.materialCode | [MaterialsPage.vue:147](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L147) |
| H5表单 | 物料名称 | form.materialName | [MaterialsPage.vue:154](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L154) |
| H5表单 | 规格型号 | form.specModel | [MaterialsPage.vue:161](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L161) |
| H5表单 | 计量单位 | form.unit | [MaterialsPage.vue:162](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L162) |
| H5表单 | 预警等级 | form.warningLevel | [MaterialsPage.vue:179](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L179) |
| H5表单 | 档案状态 | form.status | [MaterialsPage.vue:189](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L189) |
| H5表单 | 删除原因 | deleteReason | [MaterialsPage.vue:221](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L221) |
| 概览卡 | 当前库存 | {{ formatDisplayNumber(row.currentStock ?? '—') }} {{ row.unit }} | [MaterialsPage.vue:79](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L79) |
| 概览卡 | 可用库存 | {{ formatDisplayNumber(row.availableStock ?? '—') }} {{ row.unit }} | [MaterialsPage.vue:83](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L83) |

已核对动态字段定义：安全库存（safeStock，[MaterialsPage.vue:325](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L325)）；最大库存（maxStock，[MaterialsPage.vue:326](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L326)）；当前库存（currentStock，[MaterialsPage.vue:327](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L327)）；可用库存（availableStock，[MaterialsPage.vue:328](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L328)）；参考单价（referencePrice，[MaterialsPage.vue:329](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L329)）；物料编码（materialCode，[MaterialsPage.vue:332](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L332)）；物料名称（materialName，[MaterialsPage.vue:333](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L333)）；规格型号（specModel，[MaterialsPage.vue:334](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L334)）；单位（unit，[MaterialsPage.vue:335](../mobile-h5/src/views/warehouse/MaterialsPage.vue#L335)）。


<a id="page-16"></a>

## 16. 入库统一列表与验收入库

在单个仓库详情复用入库列表及采购入库/验收入库两种入口；表单固定当前仓，明细继续选择相应来源，服务端拒绝混入其他仓。uni-app H5及微信小程序同步，旧H5仅作字段基线。

2026-11-03 PC仓内操作区调整：新增验收入库及采购入库位于列表标题栏右侧，数量冲销审批设置收入“更多”；不再单独占据筛选区上方。成品出库的新增草稿同样与数量统计组成右侧工具区，沿原权限及流程。

2026-10-26排序时间确认：FIFO按单据入库日期，不按系统确认/操作时间；补录仍按填写的入库日期排序，同日按批次稳定编号。确认/操作时间保留原审计用途。

### 二期字段与处理规则

本页对照：[需求§8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI16-001 | 列表 | 入库单号、类型、采购计划、项目、送货单位、日期、状态、创建时间 | 已有保留 | 现统一列表字段 | 只读 | 继续区分两种入库类型 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-002 | 验收入库主表 | 单号、项目、日期、送货单位、备注 | 已有保留 | inboundNo/projectId/inboundDate/deliveryUnit/remark | 沿现有必填规则 | 不是质量检验结果填写页 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-003 | 验收入库明细 | 验收来源、剩余可入库 | 已有保留 | acceptanceRecordId/剩余容量 | 选择/只读 | 不得超过实际可入库量 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-004 | 验收入库明细 | 物料、成品名称、规格、单位、数量、单价、备注 | 已有保留/精度已确认 | materialId/productName/specModel/unit/qty/unitPrice/remark | 沿现有档案回填和校验 | 单价8位；计算多位先汇总，最终入账/对账四舍五入2位，不提前截价或行小计 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-005 | 表单/明细 | 仓库 | 仓内单仓办理 | items[].warehouseId及当前仓上下文 | 从仓库详情带入，单据所有明细固定本仓 | 创建/草稿及正式办理均校验；无仓或混仓拒绝，不自动替换请求中的其他仓 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-006 | 列表/详情 | 仓库 | 调整 | 各行真实仓库 | 只读 | 不能固定“默认仓库”；多仓单不可误显示某一个仓代表全部 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-007 | 详情明细 | 原入库单价、当前有效价、批次关联 | 新增展示 | 批次与价修订事实 | 只读 | 红冲保留原单，不增减库存数量 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI16-008 | 入库数量冲销申请/详情 | 原入库单、冲销原因、审批状态和审批结果 | 审批规则已确认 | 原单关联、冲销申请及审批记录 | 提交冲销审批；待审批不执行，通过才冲销，拒绝不冲销 | 原单已有领用禁止数量冲销；申请和执行均查原批次，不能以其他批次补库存绕过。通过后产生反向流水且只执行一次；拒绝不动库存，不新增部分数量冲销 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053)、[PH2-064](PHASE2_DEVELOPMENT_TASKS.md#ph2-064) |

**按钮与交互：** 普通入库沿既有办理动作；数量冲销按2026-10-22确认增加审批，旧直接冲销入口改为提交申请；原单已有领用就禁止数量冲销，符合条件且审批通过后执行，拒绝不执行。价格红冲另按页面20成本调整流程处理，不以价格红冲代替数量审批，不新增采购退货。

2026-10-30确认：数量冲销审批流程由用户自定义配置；本机库管审批仅为已授权测试配置，页面与接口不得将正式审批人硬编码。

2026-10-27补充：被拒绝后允许填写新原因再次申请，保留每次申请和审批记录；待审批时不再显示重复申请动作，已冲销后不能再次申请。服务端同步检查，不能仅依靠按钮限制。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目/订单 | queryParams.projectId | [index.vue:22](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L22) |
| 筛选 | 入库单号 | queryParams.inboundNo | [index.vue:23](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L23) |
| 筛选 | 送货单位 | queryParams.deliveryUnit | [index.vue:24](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L24) |
| 筛选 | 状态 | queryParams.status | [index.vue:25](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L25) |
| 表列/明细列 | 验收单号 | acceptanceNo | [index.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L34) |
| 表列/明细列 | 验收类型 | acceptanceType | [index.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L34) |
| 表列/明细列 | 合格数量 | qualifiedQty | [index.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L35) |
| 表列/明细列 | 已入库 | inboundQty | [index.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L35) |
| 表列/明细列 | 剩余可入库 | availableQty | [index.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L35) |
| 表列/明细列 | 入库单号 | inboundNo | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L46) |
| 表列/明细列 | 入库类型 | inboundType | [index.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L47) |
| 表列/明细列 | 采购计划 | planNo | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L48) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L49) |
| 表列/明细列 | 送货单位 | deliveryUnit | [index.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L50) |
| 表列/明细列 | 入库日期 | inboundDate | [index.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L51) |
| 表列/明细列 | 备注 | remark | [index.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L52) |
| 表列/明细列 | 状态 | status | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L53) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L54) |
| 表列/明细列 | 操作 | status | [index.vue:55](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L55) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 来源验收单号 | acceptanceNo | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 物料名称 | materialName | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 成品名称 | productName | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 规格型号 | specModel | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 数量 | qty | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 单价 | unitPrice | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 金额 | amount | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表列/明细列 | 备注 | remark | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L83) |
| 表单 | 入库单号 | formData.inboundNo | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L94) |
| 表单 | 项目/订单 | formData.projectId | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L94) |
| 表单 | 入库日期 | formData.inboundDate | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L94) |
| 表单 | 送货单位 | formData.deliveryUnit | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L94) |
| 表列/明细列 | # | 由模板/子组件展示，未见静态prop绑定 | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 验收来源 | row.acceptanceRecordId | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 剩余容量 | acceptanceRecordId | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 物料 | row.materialId | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 成品名称 | row.productName | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 规格型号 | row.specModel | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 单位 | row.unit | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 入库数量 | row.qty | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 单价 | row.unitPrice | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 备注 | row.remark | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表列/明细列 | 操作 | items | [index.vue:95](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L95) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:96](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L96) |
| 表单 | 备注 | formData.remark | [index.vue:96](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L96) |
| 表单 | 入库单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L105) |
| 表单 | 冲销原因 | reverseReason | [index.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L105) |
| 详情卡 | 入库单号 | {{ detail.inboundNo }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 送货单位 | {{ detail.deliveryUnit &#124;&#124; '-' }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 入库日期 | {{ displayDate(detail.inboundDate) }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 入库仓库 | 默认仓库 | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 创建时间 | {{ displayDateTime(detail.createTime) }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 详情卡 | 备注 | {{ detail.remark &#124;&#124; '-' }} | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L81) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:40](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L40) |
| 概览卡 | 验收入库详情 | {{ detail?.inboundNo &#124;&#124; '正在加载' }} | [index.vue:76](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L76) |
| 概览卡 | 入库状态 | {{ getStatusMeta(detail.status).label }} | [index.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L80) |
| 概览卡 | 入库日期 | {{ displayDate(detail.inboundDate) }} | [index.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L80) |
| 概览卡 | 明细数量 | {{ detail.items?.length &#124;&#124; 0 }} | [index.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue#L80) |

**H5：** [InboundsPage.vue](../mobile-h5/src/views/warehouse/InboundsPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 入库单号 | query.inboundNo | [InboundsPage.vue:30](../mobile-h5/src/views/warehouse/InboundsPage.vue#L30) |
| 共享选择表单 | 项目 | query.projectId | [InboundsPage.vue:31](../mobile-h5/src/views/warehouse/InboundsPage.vue#L31) |
| H5表单 | 交货单位 | query.deliveryUnit | [InboundsPage.vue:32](../mobile-h5/src/views/warehouse/InboundsPage.vue#L32) |
| H5单元 | 入库单号 | inboundNo | [InboundsPage.vue:137](../mobile-h5/src/views/warehouse/InboundsPage.vue#L137) |
| H5单元 | 项目 | projectName | [InboundsPage.vue:138](../mobile-h5/src/views/warehouse/InboundsPage.vue#L138) |
| H5单元 | 状态 | status | [InboundsPage.vue:139](../mobile-h5/src/views/warehouse/InboundsPage.vue#L139) |
| H5单元 | 入库日期 | inboundDate | [InboundsPage.vue:140](../mobile-h5/src/views/warehouse/InboundsPage.vue#L140) |
| H5单元 | 交货单位 | deliveryUnit | [InboundsPage.vue:141](../mobile-h5/src/views/warehouse/InboundsPage.vue#L141) |
| H5单元 | 仓库 | warehouseName, warehouseCode | [InboundsPage.vue:142](../mobile-h5/src/views/warehouse/InboundsPage.vue#L142) |
| H5单元 | 确认人 | confirmUserName | [InboundsPage.vue:150](../mobile-h5/src/views/warehouse/InboundsPage.vue#L150) |
| H5单元 | 确认时间 | confirmTime | [InboundsPage.vue:151](../mobile-h5/src/views/warehouse/InboundsPage.vue#L151) |
| H5单元 | 备注 | remark | [InboundsPage.vue:152](../mobile-h5/src/views/warehouse/InboundsPage.vue#L152) |
| H5单元 | 验收批次 | 由模板/子组件展示，未见静态prop绑定 | [InboundsPage.vue:160](../mobile-h5/src/views/warehouse/InboundsPage.vue#L160) |
| H5单元 | 数量 | 由模板/子组件展示，未见静态prop绑定 | [InboundsPage.vue:161](../mobile-h5/src/views/warehouse/InboundsPage.vue#L161) |
| H5单元 | 单价 | 由模板/子组件展示，未见静态prop绑定 | [InboundsPage.vue:162](../mobile-h5/src/views/warehouse/InboundsPage.vue#L162) |
| H5单元 | 备注 | 由模板/子组件展示，未见静态prop绑定 | [InboundsPage.vue:163](../mobile-h5/src/views/warehouse/InboundsPage.vue#L163) |
| H5表单 | 冲销原因 | reason | [InboundsPage.vue:180](../mobile-h5/src/views/warehouse/InboundsPage.vue#L180) |
| 概览卡 | 所属项目 | {{ row.projectName &#124;&#124; '项目名称未返回' }} | [InboundsPage.vue:68](../mobile-h5/src/views/warehouse/InboundsPage.vue#L68) |
| 概览卡 | 入库日期 | {{ formatDisplayDate(row.inboundDate) }} | [InboundsPage.vue:72](../mobile-h5/src/views/warehouse/InboundsPage.vue#L72) |

**H5：** [InboundFormPage.vue](../mobile-h5/src/views/warehouse/InboundFormPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 入库单号 | form.inboundNo | [InboundFormPage.vue:30](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L30) |
| 共享选择表单 | 项目 | form.projectId | [InboundFormPage.vue:36](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L36) |
| H5表单 | 入库日期 | form.inboundDate | [InboundFormPage.vue:42](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L42) |
| H5表单 | 交货单位 | form.deliveryUnit | [InboundFormPage.vue:45](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L45) |
| H5表单 | 备注 | form.remark | [InboundFormPage.vue:46](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L46) |
| H5表单 | 验收批次 | item.acceptanceRecordId | [InboundFormPage.vue:55](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L55) |
| 共享选择表单 | 物料 | item.materialId | [InboundFormPage.vue:69](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L69) |
| H5表单 | 成品名称 | item.productName | [InboundFormPage.vue:74](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L74) |
| H5表单 | 规格型号 | item.specModel | [InboundFormPage.vue:80](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L80) |
| H5表单 | 单位 | item.unit | [InboundFormPage.vue:81](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L81) |
| H5表单 | 入库数量 | item.qty | [InboundFormPage.vue:82](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L82) |
| H5表单 | 单价 | item.unitPrice | [InboundFormPage.vue:83](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L83) |
| H5表单 | 明细备注 | item.remark | [InboundFormPage.vue:84](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L84) |
| 概览卡 | 入库明细 | {{ form.items.length }} | [InboundFormPage.vue:15](../mobile-h5/src/views/warehouse/InboundFormPage.vue#L15) |

**H5：** [AcceptanceInboundPage.vue](../mobile-h5/src/views/AcceptanceInboundPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 入库单号 | form.inboundNo | [AcceptanceInboundPage.vue:124](../mobile-h5/src/views/AcceptanceInboundPage.vue#L124) |
| H5表单 | 入库日期 | form.inboundDate | [AcceptanceInboundPage.vue:125](../mobile-h5/src/views/AcceptanceInboundPage.vue#L125) |
| H5表单 | 送货单位 | form.deliveryUnit | [AcceptanceInboundPage.vue:126](../mobile-h5/src/views/AcceptanceInboundPage.vue#L126) |
| H5表单 | 成品名称 | form.productName | [AcceptanceInboundPage.vue:131](../mobile-h5/src/views/AcceptanceInboundPage.vue#L131) |
| H5表单 | 物料 ID | form.materialId | [AcceptanceInboundPage.vue:132](../mobile-h5/src/views/AcceptanceInboundPage.vue#L132) |
| H5表单 | 规格型号 | form.specModel | [AcceptanceInboundPage.vue:133](../mobile-h5/src/views/AcceptanceInboundPage.vue#L133) |
| H5表单 | 单位 | form.unit | [AcceptanceInboundPage.vue:134](../mobile-h5/src/views/AcceptanceInboundPage.vue#L134) |
| H5表单 | 入库数量 | form.qty | [AcceptanceInboundPage.vue:135](../mobile-h5/src/views/AcceptanceInboundPage.vue#L135) |
| H5表单 | 备注 | form.remark | [AcceptanceInboundPage.vue:144](../mobile-h5/src/views/AcceptanceInboundPage.vue#L144) |
| 概览卡 | 项目名称 | {{ projectName }} | [AcceptanceInboundPage.vue:14](../mobile-h5/src/views/AcceptanceInboundPage.vue#L14) |
| 概览卡 | 已选验收批次 | {{ selectedCapacity.acceptanceNo }} | [AcceptanceInboundPage.vue:116](../mobile-h5/src/views/AcceptanceInboundPage.vue#L116) |


<a id="page-17"></a>

## 17. 采购入库表单与详情

2026-11-05用户确认（PH2-029）：表单“采购审批”候选只保留尚有物料未完成有效入库的整张审批；所有明细全部有效入库后排除，部分完成保留，草稿不计已入库。项目/公司两路径在后端分页前过滤，普通审批列表默认查询不变。编辑草稿的原来源名称可回显，但不能将已完成来源重新塞回候选。跨仓/混合归属按同张审批所有来源行判断，不仅看当前选中归属行；领料自动出库保持，不恢复已取消关联计划字段。

沿采购审批→归属分组→明细回填的既有表单和详情；不重新做采购入库列表。H5采购入库专门入口未由当前页面核实，不伪称已具备。

### 二期字段与处理规则

本页对照：[需求§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI17-001 | 主表 | 入库单号、采购审批、日期、备注 | 已有保留 | inboundNo/planApprovalId/inboundDate/remark | 沿当前校验 | 只选已批准来源 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-002 | 主表/明细 | 项目 | 已有调整 | projectId/ownerType | 项目或公司归属 | 兼容同一采购来源中的公司分组 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-003 | 明细 | 物料、单位、审批数量、本次入库数量 | 已确认按仓拆单 | materialName/unit/qty/receiveQty及来源采购明细 | 选择进入本仓的来源行，每条明细一次全量入库 | 同一采购审批可按仓分多张单；不强制同项目全部行同单，禁止同一行拆数量/分批收货及重复入库，覆盖并发校验 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-004 | 明细/详情 | 规格型号 | 新增展示 | 来源物料specModel | 只读回填 | 与采购申请及定价明细同一物料规格，不能在入库重填另一版本 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-005 | 明细 | 单价 | 已有调整 | unitPrice | 只读 | 取采购节点有效定价，不让入库另填一套采购价 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-006 | 表单/明细 | 仓库 | 仓内单仓办理 | items[].warehouseId及当前仓上下文 | 当前仓带入；创建即校验所有行同仓 | 多仓分别开单，各单固定本仓；不生成默认仓或混仓单 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI17-007 | 详情 | 来源采购行、批次、原价/有效价 | 新增展示 | 明细关联 | 只读 | 采购/入库不计项目或公司成本 | [§7、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)、[PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |

**按钮与交互：** 创建沿原审批限制；入库成功只增加库存事实，成本通过领料产生。2026-10-27用户确认：同一租户公司采购入库按已有入库查询及各操作菜单权限查看、办理；项目采购入库保留原项目范围，不自动新增角色授权。

### 当前代码已有字段（保留与改造基线）

**PC：** [PurchaseInboundForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 入库单号 | form.inboundNo | [PurchaseInboundForm.vue:8](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L8) |
| 表单 | 采购审批 | form.planApprovalId | [PurchaseInboundForm.vue:9](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L9) |
| 表单 | 项目 | form.projectId | [PurchaseInboundForm.vue:10](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L10) |
| 表单 | 入库日期 | form.inboundDate | [PurchaseInboundForm.vue:11](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L11) |
| 表列/明细列 | 项目 | projectName | [PurchaseInboundForm.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L17) |
| 表列/明细列 | 物料 | materialName | [PurchaseInboundForm.vue:18](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L18) |
| 表列/明细列 | 单位 | unit | [PurchaseInboundForm.vue:19](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L19) |
| 表列/明细列 | 审批数量 | qty | [PurchaseInboundForm.vue:20](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L20) |
| 表列/明细列 | 单价（元） | unitPrice | [PurchaseInboundForm.vue:21](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L21) |
| 表列/明细列 | 本次入库数量 | receiveQty | [PurchaseInboundForm.vue:22](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L22) |
| 表单 | 备注 | form.remark | [PurchaseInboundForm.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundForm.vue#L26) |

**PC：** [PurchaseInboundDetail.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [PurchaseInboundDetail.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L14) |
| 表列/明细列 | 项目 | projectName | [PurchaseInboundDetail.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L14) |
| 表列/明细列 | 物料名称 | materialName | [PurchaseInboundDetail.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L14) |
| 表列/明细列 | 单位 | unit | [PurchaseInboundDetail.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L14) |
| 表列/明细列 | 数量 | qty | [PurchaseInboundDetail.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L15) |
| 表列/明细列 | 单价（元） | unitPrice | [PurchaseInboundDetail.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L15) |
| 详情卡 | 入库单号 | {{ detail.inboundNo }} | [PurchaseInboundDetail.vue:9](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L9) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; '—' }} | [PurchaseInboundDetail.vue:9](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L9) |
| 详情卡 | 采购计划 | {{ detail.planNo }} | [PurchaseInboundDetail.vue:10](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L10) |
| 详情卡 | 入库日期 | {{ formatDisplayDate(detail.inboundDate) }} | [PurchaseInboundDetail.vue:10](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L10) |
| 详情卡 | 入库仓库 | 默认仓库 | [PurchaseInboundDetail.vue:11](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L11) |
| 详情卡 | 备注 | {{ detail.remark &#124;&#124; '—' }} | [PurchaseInboundDetail.vue:11](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L11) |
| 概览卡 | 采购入库详情 | {{ detail?.inboundNo &#124;&#124; '正在加载' }} | [PurchaseInboundDetail.vue:3](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L3) |
| 概览卡 | 入库状态 | {{ statuses[detail.status &#124;&#124; ''] &#124;&#124; detail.status }} | [PurchaseInboundDetail.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L7) |
| 概览卡 | 入库日期 | {{ formatDisplayDate(detail.inboundDate) }} | [PurchaseInboundDetail.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L7) |
| 概览卡 | 明细数量 | {{ detail.items.length }} | [PurchaseInboundDetail.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/PurchaseInboundDetail.vue#L7) |


<a id="page-18"></a>

## 18. 领料申请、列表与详情

沿原领料审批：主表归属/原因，明细物料/数量/仓库；领料申请保持独立，一单可多行多物料多仓库。审批成功后按仓形成对应领料出库单，仓库详情只展示本仓行并关联原领料单；详情展开FIFO批次金额，不增加一次仓库确认或重复成本。

2026-11-05用户确认（PH2-032，PC领料表单）：每条明细先选仓库再选本仓物料，名称/编码检索按仓在分页前过滤；同名物料不合并，按物料ID选中并用编码/规格辅助识别。未选仓库不可选物料，换仓清空旧物料及库存展示。申请部门有值则回显，无值留空且非必填；创建仍由服务端使用登录人及其实际部门，编辑保留原申请主体，不以0补部门、不改历史值。本表单移除AI风险等级展示。

2026-11-05用户最新跨端确认（PH2-032/PH2-062）：上述逻辑同步PC及uni-app的H5/小程序，不再限PC。数量在前端输入完成和保存前截去小数、按最多14位正整数校验；同仓同物料多行合计核可用库存，加载/失败/无有效库存不能保存。后端创建、更新、提交再次核余额，审批保留原FIFO并发扣减。移动新增只读申请人/部门，新建取个人资料、编辑取原单，部门无值留空不做必填且不提交部门伪造值，保持无AI评估控件。

2026-11-05最新手机端展示调整（PH2-089）：物料选择改为共用近全屏选择面板，名称及剩余库存/单位分行展示；选中回显也仅名称/库存。不再沿此前手机端“编码/规格辅助识别”的显示口径，ID/编码不显示给用户，内部仍按ID保留同名选项。普通无库存上下文的物料选项只显示名称，不伪造剩余量；PC展示不在此次全手机端交互调整范围内。

2026-11-05手机端展示补充（PH2-090）：费用/领料/计划/采购共用申请列表，以及我的审批待办/已办和对应详情，使用有底色、边框的“审批状态＋状态文字”状态牌；领料出库结果加明确说明并用辅助字号。全部二级业务操作区按钮采用明显底色、边框、至少80rpx点击高度，主操作及危险操作区分；原动作可见性、禁用与确认条件不变。日历、主导航和选择面板保留专用布局，H5/小程序共用。

2026-11-05申请详情流程补齐（PH2-062）：费用/领料/计划/采购申请人详情均有“审批流程”区域，展示本单实际流程节点名称、状态、办理人/部门、候选人、审批意见及到达/完成时间，位置在出库辅助结果之前。草稿未发起明确说明，读取失败局部中文提示/重试，失败不冒充无流程；页面返回重读、隐藏/换单/会话变化隔离晚响应。PC已有四类轨迹、uni审批办理页现有节点保留，不授予新增审批权限。

2026-10-26实施确认：旧仓库数据本轮不补批次或猜价，原记录保留；批次入库、出库扣减和成本三段按原任务顺序开发、接通后统一启用。不得把尚未接入生产链的批次能力展示成已生效的领料成本。

### 二期字段与处理规则

本页对照：[需求§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI18-001 | 主表 | 成本归属类型 | 新增 | 建议ownerType | 必选：项目/公司 | 公司仍必须领料审批 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-002 | 主表 | 项目 | 已有调整 | projectId | 项目类型必选，公司类型不选 | 公司采购库存允许任何合法项目领用 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-003 | 主表 | 单号、领料原因、自定义字段；取消计划来源 | 已有调整 | requisitionNo/reason/customData；planApprovalId退出新申请契约 | 2026-10-28确认取消关联计划，表单不再选择或提交计划，提交不再校验计划/采购审批 | 历史关联记录保留，不批量改写旧数据；不新建公司独立采购审批流 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-004 | 明细表单 | 物料、数量、备注 | 已有保留 | materialId/qty/remark | 物料数量必填 | 所选仓库存不足不允许业务成功 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-005 | 明细表单 | 仓库 | 新增 | 建议warehouseId | 必选；每行独立 | 创建/草稿即检查；不能跨仓自动补足 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-006 | 明细表单/详情 | 单价 | 调整为成本事实只读 | unitPrice或批次明细 | 不由申请人定最终成本 | 当前PC有输入；二期实际按FIFO批次取价 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-007 | 明细表单 | 所选仓可用库存 | 新增展示 | 仓库库存接口 | 只读 | 提交与审批时后端仍校验 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-008 | 详情分摊行 | 入库批次、仓库、领用数量、有效单价、小计 | 新增展示 | 实际批次消耗关系 | 只读 | 领30显示20×1.5和10×3，不只一个均价 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-009 | 详情/列表 | 领料有效金额 | 已有调整 | 批次小计合计 | 只读 | 审批通过计成本；调价追溯改有效金额 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI18-010 | 详情 | 调价记录、原金额/新金额 | 新增展示 | 价格修订记录 | 只读 | 无领料数量更正/退料入口 | [§8、11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |

**按钮与交互：** 仍有申请、提交、审批等既有流程动作；审批通过即扣所选仓库存并计归属成本。公司成本不另做一遍成本审批。仓内领料出库单只读，显示原领料单号、本仓、原行、数量/金额及真实出库流水；同仓多行归一份，跨仓分开，待审批/拒绝不显示成已出库。不增加独立编辑、确认、审批或发货/签收动作。

2026-10-28确认：已审批并完成出库的领料单不显示“变更”入口，追加领料另建申请，后端同时拒绝旧变更请求。领料成本按审批通过并实际出库日期归月，不按申请创建日期；PC和uni-app H5/小程序同步移除表单计划关联。下面的计划字段仅记载旧代码基线，不再作为新表单保留要求。

同日确认：公司领料详情的操作日志沿原单可见范围，能查看原单才可查看日志；公司单据无项目时不以虚构项目编号请求日志，不扩大其他单据权限。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 申请单号 | queryParams.requisitionNo | [index.vue:36](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L36) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L39) |
| 筛选 | 申请人 | queryParams.applicantUserId | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L42) |
| 筛选 | 申请部门 | queryParams.applicantDeptId | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L45) |
| 筛选 | 审批状态 | queryParams.approvalStatus | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L48) |
| 筛选 | AI 风险 | queryParams.aiRiskLevel | [index.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L51) |
| 表列/明细列 | 申请单号 | requisitionNo | [index.vue:80](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L80) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:81](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L81) |
| 表列/明细列 | 计划审批单号 | planApprovalNo, planApprovalId | [index.vue:82](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L82) |
| 表列/明细列 | 申请人 | applicantUserName | [index.vue:85](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L85) |
| 表列/明细列 | 申请部门 | applicantDeptName | [index.vue:86](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L86) |
| 表列/明细列 | 版本 | versionNo, latestFlag | [index.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L87) |
| 表列/明细列 | 明细数 | itemCount, items | [index.vue:90](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L90) |
| 表列/明细列 | 审批状态 | approvalStatus | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L91) |
| 表列/明细列 | AI 风险 | aiRiskLevel | [index.vue:92](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L92) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L93) |
| 表列/明细列 | 操作 | id | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L94) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 物料名称 | materialName | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 数量 | qty | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 单价 | unitPrice | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 金额 | amount | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 备注 | remark | [index.vue:141](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L141) |
| 表列/明细列 | 申请单号 | requisitionNo | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L147) |
| 表列/明细列 | 版本 | versionNo | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L147) |
| 表列/明细列 | 最新 | latestFlag | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L147) |
| 表列/明细列 | 审批状态 | approvalStatus | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L147) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L147) |
| 详情卡 | 申请单号 | {{ detail.requisitionNo }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | 计划审批单号 | {{ formatBusinessName(detail.planApprovalNo, detail.planApprovalId) }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | 申请人 | {{ formatBusinessName(detail.applicantUserName, detail.applicantUserId) }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | 申请部门 | {{ formatBusinessName(detail.applicantDeptName, detail.applicantDeptId) }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(detail.createTime, detail.createTime ? '时间异常' : '—') }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 详情卡 | AI 风险 | {{ getRiskLabel(detail.aiRiskLevel) }} | [index.vue:132](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L132) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L64) |
| 概览卡 | 业务详情 · 版本留痕 | {{ detail?.requisitionNo &#124;&#124; '正在加载' }} | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L120) |
| 概览卡 | 审批状态 | {{ getStatusMeta(detail.approvalStatus).label }} | [index.vue:128](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L128) |
| 概览卡 | 领料明细 | {{ detail.items?.length ?? 0 }} | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue#L130) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**PC：** [MaterialRequisitionForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 申请单号 | formData.requisitionNo | [MaterialRequisitionForm.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L58) |
| 表单 | 项目名称 | formData.projectId | [MaterialRequisitionForm.vue:61](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L61) |
| 表单 | 计划审批单 ID（可选） | formData.planApprovalId | [MaterialRequisitionForm.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L64) |
| 表单 | AI 风险等级 | aiRiskLevel | [MaterialRequisitionForm.vue:73](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L73) |
| 表单 | 领料原因 | formData.reason | [MaterialRequisitionForm.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L87) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [MaterialRequisitionForm.vue:90](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L90) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [MaterialRequisitionForm.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L105) |
| 表列/明细列 | 物料 * | item.materialId | [MaterialRequisitionForm.vue:106](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L106) |
| 表列/明细列 | 数量 * | item.qty | [MaterialRequisitionForm.vue:109](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L109) |
| 表列/明细列 | 单价 | item.unitPrice | [MaterialRequisitionForm.vue:112](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L112) |
| 表列/明细列 | 备注 | item.remark | [MaterialRequisitionForm.vue:119](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L119) |
| 表列/明细列 | 操作 | items | [MaterialRequisitionForm.vue:122](../yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue#L122) |

**H5：** [MaterialApplyFormPage.vue](../mobile-h5/src/views/MaterialApplyFormPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 单据号 | form.requisitionNo | [MaterialApplyFormPage.vue:53](../mobile-h5/src/views/MaterialApplyFormPage.vue#L53) |
| 共享选择表单 | 项目 | form.projectId | [MaterialApplyFormPage.vue:62](../mobile-h5/src/views/MaterialApplyFormPage.vue#L62) |
| H5表单 | 领料原因 | form.reason | [MaterialApplyFormPage.vue:71](../mobile-h5/src/views/MaterialApplyFormPage.vue#L71) |
| 共享选择表单 | 物料 | item.materialId | [MaterialApplyFormPage.vue:108](../mobile-h5/src/views/MaterialApplyFormPage.vue#L108) |
| H5表单 | 数量 | item.qty | [MaterialApplyFormPage.vue:117](../mobile-h5/src/views/MaterialApplyFormPage.vue#L117) |
| H5表单 | 参考单价 | 由模板/子组件展示，未见静态prop绑定 | [MaterialApplyFormPage.vue:128](../mobile-h5/src/views/MaterialApplyFormPage.vue#L128) |
| H5表单 | 明细备注 | item.remark | [MaterialApplyFormPage.vue:142](../mobile-h5/src/views/MaterialApplyFormPage.vue#L142) |
| 概览卡 | 明细小计 | {{ calculateAmount(item) === '-' ? '待计算' : `¥ ${formatDisplayNumber(calculateAmount(item))}` }} | [MaterialApplyFormPage.vue:139](../mobile-h5/src/views/MaterialApplyFormPage.vue#L139) |
| 概览卡 | 物料种类 | {{ form.items.length }} 项&lt;/strong&gt;&lt;/div&gt;           &lt;div&gt;&lt;span&gt;预计总金额&lt;/span&gt;&lt;strong&gt;{{ materialSummaryAmount }} | [MaterialApplyFormPage.vue:152](../mobile-h5/src/views/MaterialApplyFormPage.vue#L152) |

**H5：** [ApplyListPage.vue](../mobile-h5/src/views/ApplyListPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 |  | filters.projectId | [ApplyListPage.vue:48](../mobile-h5/src/views/ApplyListPage.vue#L48) |
| 详情卡 | 项目名称 | {{ relatedName(item.projectName, item.projectId) }} | [ApplyListPage.vue:117](../mobile-h5/src/views/ApplyListPage.vue#L117) |
| 详情卡 | 申请内容 | {{ summaryText(item) }} | [ApplyListPage.vue:118](../mobile-h5/src/views/ApplyListPage.vue#L118) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(item.createTime, item.createTime ? '时间异常' : '—') }} | [ApplyListPage.vue:119](../mobile-h5/src/views/ApplyListPage.vue#L119) |
| 详情卡 | 当前版本 | V{{ item.versionNo &#124;&#124; 1 }}{{ item.latestFlag === false ? ' · 历史' : '' }} | [ApplyListPage.vue:120](../mobile-h5/src/views/ApplyListPage.vue#L120) |
| 详情卡 | 申请单号 | {{ selectedCostApply.applyNo }} | [ApplyListPage.vue:277](../mobile-h5/src/views/ApplyListPage.vue#L277) |
| 详情卡 | 项目名称 | {{ relatedName(selectedCostApply.projectName, selectedCostApply.projectId) }} | [ApplyListPage.vue:278](../mobile-h5/src/views/ApplyListPage.vue#L278) |
| 详情卡 | 计划来源 | {{ relatedName(selectedCostApply.planApprovalNo, selectedCostApply.planApprovalId) }} | [ApplyListPage.vue:279](../mobile-h5/src/views/ApplyListPage.vue#L279) |
| 详情卡 | 申请人 | {{ relatedName(selectedCostApply.applicantUserName, selectedCostApply.applicantUserId) }} | [ApplyListPage.vue:280](../mobile-h5/src/views/ApplyListPage.vue#L280) |
| 详情卡 | 部门 | {{ relatedName(selectedCostApply.applicantDeptName, selectedCostApply.applicantDeptId) }} | [ApplyListPage.vue:281](../mobile-h5/src/views/ApplyListPage.vue#L281) |
| 详情卡 | 费用类型 | {{ selectedCostApply.costType }} | [ApplyListPage.vue:282](../mobile-h5/src/views/ApplyListPage.vue#L282) |
| 详情卡 | 金额 | {{ formatAmount(selectedCostApply.amount) }} 元 | [ApplyListPage.vue:283](../mobile-h5/src/views/ApplyListPage.vue#L283) |
| 详情卡 | 发生日期 | {{ formatDisplayDate(selectedCostApply.occurDate, selectedCostApply.occurDate ? '日期异常' : '—') }} | [ApplyListPage.vue:284](../mobile-h5/src/views/ApplyListPage.vue#L284) |
| 详情卡 | 审批状态 | {{ statusText(selectedCostApply.approvalStatus) }} | [ApplyListPage.vue:285](../mobile-h5/src/views/ApplyListPage.vue#L285) |
| 详情卡 | 申请单号 | {{ selectedMaterialRequisition.requisitionNo }} | [ApplyListPage.vue:307](../mobile-h5/src/views/ApplyListPage.vue#L307) |
| 详情卡 | 项目名称 | {{ relatedName(selectedMaterialRequisition.projectName, selectedMaterialRequisition.projectId) }} | [ApplyListPage.vue:308](../mobile-h5/src/views/ApplyListPage.vue#L308) |
| 详情卡 | 计划来源 | {{ relatedName(selectedMaterialRequisition.planApprovalNo, selectedMaterialRequisition.planApprovalId) }} | [ApplyListPage.vue:309](../mobile-h5/src/views/ApplyListPage.vue#L309) |
| 详情卡 | 申请人 | {{ relatedName(selectedMaterialRequisition.applicantUserName, selectedMaterialRequisition.applicantUserId) }} | [ApplyListPage.vue:310](../mobile-h5/src/views/ApplyListPage.vue#L310) |
| 详情卡 | 部门 | {{ relatedName(selectedMaterialRequisition.applicantDeptName, selectedMaterialRequisition.applicantDeptId) }} | [ApplyListPage.vue:311](../mobile-h5/src/views/ApplyListPage.vue#L311) |
| 详情卡 | 审批状态 | {{ statusText(selectedMaterialRequisition.approvalStatus) }} | [ApplyListPage.vue:312](../mobile-h5/src/views/ApplyListPage.vue#L312) |


<a id="page-19"></a>

## 19. 库存流水与物料批次详情

保留流水筛选/列表/详情；补真仓库维度与批次来源，显示库存数量与价格修订的区别。

### 二期字段与处理规则

本页对照：[需求§8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI19-001 | 筛选/列表/详情 | 仓库 | 新增/调整 | 仓库标识与名称 | 筛选选填；详情只读 | 取消固定默认仓标签 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI19-002 | 列表/详情 | 物料、来源单据、业务类型、变动量、前后数量、时间、操作人 | 已有保留 | 现库存流水字段 | 只读 | 真实物理出入库流水，外协虚拟不混入 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI19-003 | 列表/详情 | 单价、金额 | 已有调整 | unitPrice/amount | 只读 | 单价8位、计算多位先汇总，最终入账/对账四舍五入2位；未领库存同步调价金额 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI19-004 | 详情 | 采购明细、入库明细/批次 | 新增关联 | 原始来源ID及业务单号 | 只读链接 | 名称不是关联主键 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI19-005 | 批次详情 | 入库量、已领量、剩余量 | 新增展示 | 批次数量事实 | 只读 | FIFO核对，不提供手改余额 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI19-006 | 批次详情 | 原价格、有效价、红冲记录 | 新增展示 | 价格版本事实 | 只读 | 价格变化不能冒充新增出/入库数量 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031)、[PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033)、[PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |

**按钮与交互：** 保留查询与来源追溯；禁止因为红冲删除原流水。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:12](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L12) |
| 筛选 | 物料 | queryParams.materialId | [index.vue:13](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L13) |
| 筛选 | 业务类型 | queryParams.bizType | [index.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L14) |
| 筛选 | 业务单据 | queryParams.bizId | [index.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L15) |
| 筛选 | 库存流水 | queryParams.ledgerId | [index.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L16) |
| 筛选 | 创建时间 | queryParams.createTime | [index.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L17) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L28) |
| 表列/明细列 | 物料名称 | materialName, materialId | [index.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L29) |
| 表列/明细列 | 项目名称 | projectName, projectId | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L30) |
| 表列/明细列 | 业务来源 | bizType | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L31) |
| 表列/明细列 | 库存动作 | changeQty | [index.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L32) |
| 表列/明细列 | 库存位置 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:33](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L33) |
| 表列/明细列 | 该位置数量（前 → 后） | beforeQty, afterQty, quantityScope | [index.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L34) |
| 表列/明细列 | 业务单号 / 描述 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L35) |
| 表列/明细列 | 记录关系 | reverseFlag, reverseSourceId | [index.vue:36](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L36) |
| 表列/明细列 | 本条变动数量 | changeQty | [index.vue:37](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L37) |
| 表列/明细列 | 原记录物料总量（前） | 由模板/子组件展示，未见静态prop绑定 | [index.vue:38](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L38) |
| 表列/明细列 | 原记录物料总量（后） | 由模板/子组件展示，未见静态prop绑定 | [index.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L39) |
| 表列/明细列 | 操作人 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:40](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L40) |
| 表列/明细列 | 原记录可用库存（前） | 由模板/子组件展示，未见静态prop绑定 | [index.vue:41](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L41) |
| 表列/明细列 | 原记录可用库存（后） | 由模板/子组件展示，未见静态prop绑定 | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L42) |
| 表列/明细列 | 金额 | amount | [index.vue:43](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L43) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:44](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L44) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L45) |
| 详情卡 | 操作人 | {{ getOperatorLabel(detail) }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 原记录可用库存（前） | {{ totalQty(detail, 'beforeAvailableQty') }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 原记录可用库存（后） | {{ totalQty(detail, 'afterAvailableQty') }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 业务类型 | {{ getBusinessType(detail.bizType).label }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 业务单号 / 描述 | {{ getBusinessLabel(detail) }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 创建时间 | {{ formatDateTime(detail.createTime) }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 物料名称 | {{ formatBusinessName(detail.materialName, detail.materialId) }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 记录关系 | {{ detail.reverseFlag ? '反向流水' : '原始流水' }} | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 冲销来源 | 查看原始流水— | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L59) |
| 详情卡 | 库存位置 | {{ warehouseLabel(detail) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 原始数量口径 | {{ scopeLabel(detail) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 原口径可用（前） | {{ formatDecimal(detail.beforeAvailableQty) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 原口径可用（后） | {{ formatDecimal(detail.afterAvailableQty) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 变动数量 | {{ formatDecimal(detail.changeQty) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 原口径现存（前） | {{ formatDecimal(detail.beforeQty) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 原口径现存（后） | {{ formatDecimal(detail.afterQty) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 单价 | {{ formatDecimal(detail.unitPrice) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 金额 | {{ formatDecimal(detail.amount) }} | [index.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L60) |
| 详情卡 | 项目编号 | {{ scope.projectId ?? '未关联项目' }} | [index.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L65) |
| 详情卡 | 仓库 | {{ scope.warehouseCode === 'default' ? '默认仓库' : scope.warehouseCode &#124;&#124; '未记录' }} | [index.vue:66](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L66) |
| 详情卡 | 原记录现存（前 → 后） | {{ formatDecimal(scope.beforeQty) }} → {{ formatDecimal(scope.afterQty) }} | [index.vue:67](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L67) |
| 详情卡 | 原记录可用（前 → 后） | {{ formatDecimal(scope.beforeAvailableQty) }} → {{ formatDecimal(scope.afterAvailableQty) }} | [index.vue:68](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L68) |
| 概览卡 | 流水总数 | {{ total }} | [index.vue:23](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L23) |
| 概览卡 | 库存流水详情 | {{ detail ? getBusinessLabel(detail) : sourceLoading ? '正在加载原始流水' : '原始流水详情' }} | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L53) |
| 概览卡 | 库存动作 | {{ movementLabel(detail) }} | [index.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L58) |
| 概览卡 | 本条变动数量 | {{ formatDecimal(detail.changeQty) }} | [index.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L58) |
| 概览卡 | 原记录物料总量（后） | {{ totalQty(detail, 'afterQty') }} | [index.vue:58](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L58) |

已核对动态字段定义：现存未变（flat，[index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L156)）；减少（out，[index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L156)）；增加（in，[index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue#L156)）。

**H5：** [StockLedgerPage.vue](../mobile-h5/src/views/warehouse/StockLedgerPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | query.projectId | [StockLedgerPage.vue:15](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L15) |
| 共享选择表单 | 物料 | query.materialId | [StockLedgerPage.vue:16](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L16) |
| H5单元 | 物料 | materialName | [StockLedgerPage.vue:123](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L123) |
| H5单元 | 项目 | projectName | [StockLedgerPage.vue:124](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L124) |
| H5单元 | 业务类型 | bizType | [StockLedgerPage.vue:125](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L125) |
| H5单元 | 操作人 | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:126](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L126) |
| H5单元 | 业务单据 | bizNo, bizDescription | [StockLedgerPage.vue:127](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L127) |
| H5单元 | 物料总现存（前） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:131](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L131) |
| H5单元 | 记录变动数量 | changeQty | [StockLedgerPage.vue:132](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L132) |
| H5单元 | 物料总现存（后） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:133](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L133) |
| H5单元 | 物料总可用（前） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:134](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L134) |
| H5单元 | 物料总可用（后） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:135](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L135) |
| H5单元 | 单价 | unitPrice | [StockLedgerPage.vue:136](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L136) |
| H5单元 | 金额 | amount | [StockLedgerPage.vue:137](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L137) |
| H5单元 | 数量口径 | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:141](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L141) |
| H5单元 | 原口径现存（前） | beforeQty | [StockLedgerPage.vue:142](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L142) |
| H5单元 | 原口径现存（后） | afterQty | [StockLedgerPage.vue:143](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L143) |
| H5单元 | 原口径可用（前） | beforeAvailableQty | [StockLedgerPage.vue:144](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L144) |
| H5单元 | 原口径可用（后） | afterAvailableQty | [StockLedgerPage.vue:145](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L145) |
| H5单元 | 项目编号 | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:151](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L151) |
| H5单元 | 原记录位置 | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:152](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L152) |
| H5单元 | 原记录数量（前 → 后） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:153](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L153) |
| H5单元 | 原记录可用（前 → 后） | 由模板/子组件展示，未见静态prop绑定 | [StockLedgerPage.vue:154](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L154) |
| H5单元 | 记录关系 | reverseFlag | [StockLedgerPage.vue:159](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L159) |
| H5单元 | 创建时间 | createTime | [StockLedgerPage.vue:160](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L160) |
| 概览卡 | 记录变动数量 | {{ formatDisplayNumber(row.changeQty) }} | [StockLedgerPage.vue:88](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L88) |
| 概览卡 | 物料总现存（前） → 物料总现存（后） | {{ totalQty(row, 'beforeQty') }} → {{ totalQty(row, 'afterQty') }} | [StockLedgerPage.vue:92](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L92) |
| 概览卡 | 物料总可用（前） | {{ totalQty(row, 'beforeAvailableQty') }} | [StockLedgerPage.vue:95](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L95) |
| 概览卡 | 物料总可用（后） | {{ totalQty(row, 'afterAvailableQty') }} | [StockLedgerPage.vue:96](../mobile-h5/src/views/warehouse/StockLedgerPage.vue#L96) |


<a id="page-20"></a>

## 20. 红冲与调价记录（新增展示/操作区）

与原预估入库单、采购明细及实际入库批次关联的红字/蓝字单、成本调整单及调价记录。2026-10-22用户确认自建及下列字段/流程；页面布局在既有视觉规范内设计，不能删减已确认字段或动作。

### 二期字段与处理规则

本页对照：[需求§8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI20-001 | 表单上下文 | 原采购单/行、入库单/批次、仓库、物料 | 新增 | 原业务关联 | 选择来源后回显；不得靠手写名称匹配 | 只改对应批次 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI20-002 | 表单 | 正式单价/新单价 | 新增；精度已确认 | 建议effectiveUnitPrice | 授权角色输入，保留8位 | 金额计算保留多位，先汇总后四舍五入，最终入账/对账2位 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI20-003 | 记录列表 | 原价、最终价、调价差额 | 新增展示建议 | 价格版本记录 | 只读 | 原始明细始终保留 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI20-004 | 记录详情 | 受影响领料、数量、原成本、新成本 | 新增展示 | 批次消耗追溯 | 只读 | 覆盖项目/公司/历史月/已完成项目；2026-11-06确认PC/H5/小程序审批前展示预计影响及剩余库存金额，明确未生效，入账后展示实际保存结果 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |
| UI20-005 | 记录详情 | 操作人、时间、处理结果 | 新增展示 | 审计与接口结果 | 只读 | API失败明确提示，不伪装同步成功 | [§8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034)、[PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037)、[PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) |

2026-10-22确认的字段补充（与UI20-001～005共同覆盖，字段存在不等于全部改为手填或必填）：

| 字段规则ID | 区域 | 字段 | 来源与限制 | 对应任务 |
|---|---|---|---|---|
| UI20-006 | 成本调整单/调价记录 | 存货编码（成本调整单）、存货名称、规格型号、单位、数量 | 关联原入库批次及存货，不靠手写名称匹配 | PH2-031、PH2-033、PH2-034 |
| UI20-007 | 成本调整单 | 调整数量、调整原因 | 保留用户确认字段；价格调整不增加实际收发数量，不新增领料数量更正 | PH2-034 |
| UI20-008 | 成本调整单 | 审核人 | 对应财务审核入账流程，与操作人、操作时间分别留存 | PH2-034、PH2-053 |
| UI20-009 | 调价记录 | 库存数量、调价原因 | 库存数量与调价数量分开，未领库存金额同步更新 | PH2-033、PH2-034 |

**成本调整单字段全集：**原入库单号、存货编码、存货名称、规格型号、单位、数量、单价、正式单价、差异金额、调整数量、调整原因、操作人、操作时间、审核人。

2026-11-06仓库入口补充（PH2-034/PH2-035）：本次用户确认仅PC，移动仓库另做。仓库banner“发起改价”锁定本仓来源；物料批次列表及批次详情“申请改价”精确读取并固定所选采购入库批次。仓库内“改价记录”展示本仓申请状态、前后单价、差额及入账生效时间；未入账不得当作生效改价，批次已生效价格流水保留原蓝新红及审批追溯。继续沿用成本调整创建/查询/审批权限及采购入库来源限制。物料列表按名称/编码关键字服务端筛选，支持搜索/重置、搜索回首页、切仓清空筛选。

2026-11-06用户确认（PH2-034）：关联领料按整张领料单分组，默认展开全部耗用批次。每批显示物料、原入库单号/来源、仓库、领用数量、调整前/后单价、本批原/新金额及差额；仅本次调价批次高亮并标注“本次调价”，原价蓝色、新价红色，其余批次灰显“未调整”。整单调整前/后金额及差额放独立合计，禁止将单批数量与整单金额混为同一行。每批保留精确乘积并显示两位金额，整单仍按原规则一次舍入。PC、uni H5及小程序同步。已入账批次价按历史版本回溯并核对原影响金额，历史依据不足时明示批次读取失败原因，保留真实入账合计，不用当前价填充历史。

**调价记录字段全集：**存货名称、规格型号、单位、数量、原单价、新单价、调整差额、库存数量、操作人、操作时间、调价原因。

**按钮与交互：**供应发起成本调整单→仓库核对库存批次→财务审核入账，月末和总账对账。红冲单关联原预估入库单，红字冲原预估成本，再新增蓝字正式入库单；追溯更新对应领用成本并自动生成成本调整单。原明细、领用数量及净库存数量不变；不新增采购退货或领料数量更正。

2026-10-29确认：整批调价，调整数量由所选原入库明细的完整批次数量确定，不允许部分调价；正式单价大于0、最多8位。仓库或财务拒绝后原申请只读留存，变更另建申请。同批次其他成本调整已生效时，显示最新价格并要求重新核对后再审批，不沿用过期核对结果。采购194发起/修改草稿/提交，库管191核对，财务188审核入账，管理员186全部；上述角色及经管193可查看完整调整及受影响领料，加入套餐111，普通项目权限不变。权限脚本落地单独记录，不能以页面按钮存在代替后端权限校验。

**金额验收：**100件原价10元、已领60件、剩余40件，正式价12元后已领成本600→720，剩余库存金额400→480；单价1.23456789×3或拆为3行各1件，先汇总3.70370367再取最终3.70，不能逐行取1.23后相加成3.69。D03自建及D04上述规则已确认；不以规则确认替代实现和业务验收。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-21"></a>

## 21. 外协订单与虚拟发出

沿外协订单/发出流程与项目关联；保留供应商、计划时间、明细等。

### 二期字段与处理规则

本页对照：[需求§9](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039)。

2026-09-23确认：外协仅维修；新建固定维修，同产品同单位；历史订单及关联单据只读追溯，隐藏修改/确认/冲销入口并由服务端拦截。对应PH2-039、PH2-040。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI21-001 | 订单表单/列表/详情 | 外协单号、项目、采购/计划来源、供应商、计划起止、备注 | 已有保留 | 现有订单字段 | 沿原校验 | 不改现有外协审批/对账流程 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) |
| UI21-002 | 订单明细 | 项目产品、单位、项目数量、送修数量、服务单价 | 已有调整 | 项目productName/productQty/productUnit及外协明细 | 名称可空，产品信息取关联项目，不选择物料、不要求人工配对或结算基础 | 2026-09-24用户确认；最终费用仅按修好数量计算 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) |
| UI21-003 | 发出表单 | 外协单号、发料单号、明细、发出数量、备注 | 已有保留 | orderId/issueNo/orderItemId/quantity/remark | 数量沿原限制 | 记录项目内虚拟数量 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) |
| UI21-004 | 发出表单/详情 | 真实出库仓库 | 移除依赖 | sourceWarehouse字段 | 不要求选真实仓 | 发出不扣真实仓库存 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) |
| UI21-005 | 发出详情 | 来源/目标库存流水 | 移除真实库存展示 | sourceStockLedgerId/targetStockLedgerId | 以外协虚拟来源追溯替代 | 不能继续写入真实库存 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) |

**按钮与交互：** 沿现有发出确认/查看权限；不因为数量虚拟就失去项目/订单关联或重复提交防护。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 外协单号 | queryParams.orderNo | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L48) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:57](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L57) |
| 筛选 | 供应商 ID | queryParams.vendorId | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L63) |
| 筛选 | 外协类型 | queryParams.orderType | [index.vue:72](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L72) |
| 筛选 | 状态 | queryParams.status | [index.vue:83](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L83) |
| 表列/明细列 | 外协单号 | orderNo | [index.vue:112](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L112) |
| 表列/明细列 | 项目 | projectName, projectId | [index.vue:113](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L113) |
| 表列/明细列 | 计划 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:116](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L116) |
| 表列/明细列 | 供应商编码 | vendorCodeSnapshot | [index.vue:119](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L119) |
| 表列/明细列 | 供应商名称 | vendorNameSnapshot | [index.vue:120](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L120) |
| 表列/明细列 | 类型 | orderType | [index.vue:126](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L126) |
| 表列/明细列 | 计划开始 | plannedStartDate | [index.vue:129](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L129) |
| 表列/明细列 | 计划结束 | plannedEndDate | [index.vue:130](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L130) |
| 表列/明细列 | 状态 | status | [index.vue:131](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L131) |
| 表列/明细列 | 操作 | id, status | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L136) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:253](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L253) |
| 表列/明细列 | 角色 | itemRole | [index.vue:254](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L254) |
| 表列/明细列 | 物料编码 | materialCodeSnapshot | [index.vue:257](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L257) |
| 表列/明细列 | 物料名称 | materialNameSnapshot | [index.vue:258](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L258) |
| 表列/明细列 | 规格 | specModelSnapshot | [index.vue:259](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L259) |
| 表列/明细列 | 单位 | unitSnapshot | [index.vue:260](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L260) |
| 表列/明细列 | 计划数量 | plannedQuantity | [index.vue:261](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L261) |
| 表列/明细列 | 含税单价 | taxIncludedUnitPrice | [index.vue:262](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L262) |
| 表列/明细列 | 税率 | taxRate | [index.vue:263](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L263) |
| 表单 | 外协单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:303](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L303) |
| 表单 | 操作原因 | actionReason | [index.vue:306](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L306) |
| 详情卡 | 外协单号 | {{ detail.orderNo }} | [index.vue:237](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L237) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:238](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L238) |
| 详情卡 | 计划 | {{ planName(detail) }} | [index.vue:239](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L239) |
| 详情卡 | 供应商编码 | {{ detail.vendorCodeSnapshot }} | [index.vue:240](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L240) |
| 详情卡 | 供应商名称 | {{ detail.vendorNameSnapshot }} | [index.vue:241](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L241) |
| 详情卡 | 计划开始 | {{ displayDate(detail.plannedStartDate) }} | [index.vue:242](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L242) |
| 详情卡 | 计划结束 | {{ displayDate(detail.plannedEndDate) }} | [index.vue:243](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L243) |
| 详情卡 | 取消原因 | {{ detail.cancelReason &#124;&#124; '-' }} | [index.vue:244](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L244) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:103](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L103) |
| 概览卡 | ORDER PROFILE | {{ detail?.orderNo &#124;&#124; '外协订单详情' }} | [index.vue:217](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L217) |
| 概览卡 | 订单状态 | {{ getStatusLabel(detail.status) }} | [index.vue:230](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L230) |
| 概览卡 | 外协类型 | {{ orderTypeLabel(detail.orderType) }} | [index.vue:231](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L231) |
| 概览卡 | 结算币种 | {{ detail.currency &#124;&#124; '-' }} | [index.vue:232](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue#L232) |

**PC：** [OrderForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 外协单号 | formData.orderNo | [OrderForm.vue:55](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L55) |
| 表单 | 项目 | projectId | [OrderForm.vue:60](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L60) |
| 表单 | 计划审批 | formData.planApprovalId | [OrderForm.vue:69](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L69) |
| 表单 | 供应商 | formData.vendorId | [OrderForm.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L79) |
| 表单 | 计划开始 | formData.plannedStartDate | [OrderForm.vue:101](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L101) |
| 表单 | 计划结束 | formData.plannedEndDate | [OrderForm.vue:112](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L112) |
| 表单 | 备注 | formData.remark | [OrderForm.vue:123](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L123) |
| 表列/明细列 | 角色 | itemRole | [OrderForm.vue:147](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L147) |
| 表列/明细列 | 物料 | row.materialId | [OrderForm.vue:154](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L154) |
| 表列/明细列 | 单位 | row.unit | [OrderForm.vue:177](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L177) |
| 表列/明细列 | 计划数量 | row.plannedQuantity | [OrderForm.vue:186](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L186) |
| 表列/明细列 | 结算基础 | row.settlementBasis | [OrderForm.vue:191](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L191) |
| 表列/明细列 | 含税单价 | row.taxIncludedUnitPrice | [OrderForm.vue:208](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L208) |
| 表列/明细列 | 税率(%) | row.taxRate | [OrderForm.vue:211](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L211) |
| 表列/明细列 | 配对投入 | row.returnOfItemId | [OrderForm.vue:214](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L214) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [OrderForm.vue:227](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/OrderForm.vue#L227) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 发料单号 | queryParams.issueNo | [index.vue:37](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L37) |
| 筛选 | 外协订单 | queryParams.orderId | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L45) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L48) |
| 筛选 | 状态 | queryParams.status | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L54) |
| 表列/明细列 | 发料单号 | issueNo | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L91) |
| 表列/明细列 | 外协单号 | orderNo | [index.vue:92](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L92) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L93) |
| 表列/明细列 | 状态 | status | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L94) |
| 表列/明细列 | 备注 | remark | [index.vue:99](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L99) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:100](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L100) |
| 表列/明细列 | 操作 | id, status | [index.vue:101](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L101) |
| 表单 | 发料单号 | formData.issueNo | [index.vue:190](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L190) |
| 表单 | 外协订单 | formData.orderId | [index.vue:199](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L199) |
| 表单 | 备注 | formData.remark | [index.vue:209](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L209) |
| 表列/明细列 | 订单明细 | row.orderItemId | [index.vue:227](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L227) |
| 表列/明细列 | 发料数量 | row.quantity | [index.vue:238](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L238) |
| 表列/明细列 | 出库仓库 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:243](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L243) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:244](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L244) |
| 详情 | 发料单号 | issueNo | [index.vue:290](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L290) |
| 详情 | 外协单号 | orderNo | [index.vue:291](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L291) |
| 详情 | 项目名称 | projectName, projectId | [index.vue:292](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L292) |
| 详情 | 状态 | status | [index.vue:293](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L293) |
| 详情 | 确认时间 | confirmedAt | [index.vue:294](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L294) |
| 详情 | 反冲时间 | reversedAt | [index.vue:297](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L297) |
| 详情 | 备注 | remark | [index.vue:300](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L300) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:309](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L309) |
| 表列/明细列 | 物料 | materialNameSnapshot, materialCodeSnapshot | [index.vue:310](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L310) |
| 表列/明细列 | 计划数量 | plannedQuantity | [index.vue:315](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L315) |
| 表列/明细列 | 取消数量 | cancelledQuantity | [index.vue:316](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L316) |
| 表列/明细列 | 净确认发料 | confirmedNetQuantity | [index.vue:317](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L317) |
| 表列/明细列 | 剩余可发 | remainingIssueQuantity | [index.vue:323](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L323) |
| 表列/明细列 | 本单数量 | quantity | [index.vue:329](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L329) |
| 表列/明细列 | 来源流水 | sourceStockLedgerId | [index.vue:330](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L330) |
| 表列/明细列 | 目标流水 | targetStockLedgerId | [index.vue:341](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L341) |
| 表单 | 发料单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:387](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L387) |
| 表单 | 操作原因 | actionReason | [index.vue:390](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L390) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:74](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L74) |
| 概览卡 | ISSUE PROFILE | {{ detail?.issueNo &#124;&#124; '外协发料详情' }} | [index.vue:273](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L273) |
| 概览卡 | 单据状态 | {{ statusLabel(detail.status) }} | [index.vue:283](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L283) |
| 概览卡 | 发料明细 | {{ detail.items?.length ?? 0 }} | [index.vue:284](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L284) |
| 概览卡 | 确认时间 | {{ displayTime(detail.confirmedAt) }} | [index.vue:285](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue#L285) |

**H5：** [OrderPage.vue](../mobile-h5/src/views/outsourcing/OrderPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [OrderPage.vue:42](../mobile-h5/src/views/outsourcing/OrderPage.vue#L42) |
| 详情卡 | 项目 | {{ row.projectName &#124;&#124; '—' }} | [OrderPage.vue:74](../mobile-h5/src/views/outsourcing/OrderPage.vue#L74) |
| 详情卡 | 供应商 | {{ row.vendorNameSnapshot }} | [OrderPage.vue:78](../mobile-h5/src/views/outsourcing/OrderPage.vue#L78) |
| 详情卡 | 外协类型 | {{ row.orderType === 'REPAIR' ? '返修' : '加工' }} | [OrderPage.vue:82](../mobile-h5/src/views/outsourcing/OrderPage.vue#L82) |

**H5：** [OrderForm.vue](../mobile-h5/src/views/outsourcing/OrderForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 外协单号 | form.orderNo | [OrderForm.vue:16](../mobile-h5/src/views/outsourcing/OrderForm.vue#L16) |
| 共享选择表单 | 项目 | form.projectId | [OrderForm.vue:22](../mobile-h5/src/views/outsourcing/OrderForm.vue#L22) |
| H5表单 | 计划开始 | form.plannedStartDate | [OrderForm.vue:53](../mobile-h5/src/views/outsourcing/OrderForm.vue#L53) |
| H5表单 | 计划结束 | form.plannedEndDate | [OrderForm.vue:54](../mobile-h5/src/views/outsourcing/OrderForm.vue#L54) |
| 共享选择表单 | 物料 | item.materialId | [OrderForm.vue:83](../mobile-h5/src/views/outsourcing/OrderForm.vue#L83) |
| H5表单 | 计划数量 | item.plannedQuantity | [OrderForm.vue:89](../mobile-h5/src/views/outsourcing/OrderForm.vue#L89) |
| H5表单 | 含税单价 | item.taxIncludedUnitPrice | [OrderForm.vue:106](../mobile-h5/src/views/outsourcing/OrderForm.vue#L106) |
| H5表单 | 税率% | item.taxRate | [OrderForm.vue:111](../mobile-h5/src/views/outsourcing/OrderForm.vue#L111) |
| H5表单 | 明细备注 | item.remark | [OrderForm.vue:112](../mobile-h5/src/views/outsourcing/OrderForm.vue#L112) |
| H5表单 | 备注 | form.remark | [OrderForm.vue:132](../mobile-h5/src/views/outsourcing/OrderForm.vue#L132) |

**H5：** [IssuePage.vue](../mobile-h5/src/views/outsourcing/IssuePage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [IssuePage.vue:34](../mobile-h5/src/views/outsourcing/IssuePage.vue#L34) |
| 详情卡 | 项目 | {{ row.projectName &#124;&#124; '—' }} | [IssuePage.vue:58](../mobile-h5/src/views/outsourcing/IssuePage.vue#L58) |
| 详情卡 | 外协订单 | {{ row.orderNo &#124;&#124; '—' }} | [IssuePage.vue:62](../mobile-h5/src/views/outsourcing/IssuePage.vue#L62) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(row.createTime) }} | [IssuePage.vue:66](../mobile-h5/src/views/outsourcing/IssuePage.vue#L66) |

**H5：** [IssueForm.vue](../mobile-h5/src/views/outsourcing/IssueForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 发料单号 | form.issueNo | [IssueForm.vue:12](../mobile-h5/src/views/outsourcing/IssueForm.vue#L12) |
| H5表单 | 数量 | item.quantity | [IssueForm.vue:45](../mobile-h5/src/views/outsourcing/IssueForm.vue#L45) |
| H5表单 | 备注 | form.remark | [IssueForm.vue:75](../mobile-h5/src/views/outsourcing/IssueForm.vue#L75) |


<a id="page-22"></a>

## 22. 外协返回与对账

保留收货、对账列表与详情；按修好/未修好返回记录。

### 二期字段与处理规则

本页对照：[需求§9](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI22-001 | 返回表单/详情 | 收货单号、外协订单、项目、备注 | 已有保留 | 现有返回记录字段 | 沿原校验 | 只挂项目虚拟收发 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-002 | 返回明细 | 修好返回数量 | 新增/调整表达 | 建议repairedQty；接口需映射 | 数量 | 作为服务费计费数量 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-003 | 返回明细 | 未修好返回数量 | 新增/调整表达 | 建议unrepairedQty；接口需映射 | 数量 | 已返回但没修好，不记遗失或损耗 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-004 | 返回详情 | 发出数量、修好、未修好、数量核对 | 新增展示 | 虚拟收发汇总 | 只读 | 最终发出=修好返回+未修好返回；5=3+2 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-005 | 返回表单/详情 | 入库仓库/退回仓库/真实库存流水 | 移除依赖 | 原实仓字段 | 不选择、不写真实仓 | 不增加仓库库存 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-006 | 对账明细 | 服务单价、修好数量、服务金额 | 已有调整 | 对账服务费用 | 按原对账权限 | 单价100，修好3计300 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-007 | 对账详情 | 损耗数量、损耗费用、损耗库存流水 | 移除该业务计算 | 原loss相关字段 | 不生成本期损耗 | 坏2件已返回不能当损耗 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |
| UI22-008 | 返回详情 | 材料耗用、投入成本、产出单位成本 | 已有但调整范围 | 原分配字段 | 不作为新真实领料成本入口 | 真实耗材另走领料；是否简化只读旧区按现有兼容边界核对 | [§9](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) |

**按钮与交互：** 沿当前对账记成本，不能发出/返回各再记一份服务费。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 收货单号 | queryParams.receiptNo | [index.vue:36](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L36) |
| 筛选 | 订单 ID | queryParams.orderId | [index.vue:44](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L44) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L53) |
| 筛选 | 状态 | queryParams.status | [index.vue:59](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L59) |
| 表列/明细列 | 收货单号 | receiptNo | [index.vue:96](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L96) |
| 表列/明细列 | 外协单号 | orderNo | [index.vue:97](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L97) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:98](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L98) |
| 表列/明细列 | 状态 | status | [index.vue:99](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L99) |
| 表列/明细列 | 备注 | remark | [index.vue:104](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L104) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L105) |
| 表列/明细列 | 操作 | id, status | [index.vue:106](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L106) |
| 表单 | 收货单号 | formData.receiptNo | [index.vue:194](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L194) |
| 表单 | 外协订单 | orderId | [index.vue:202](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L202) |
| 表单 | 备注 | formData.remark | [index.vue:213](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L213) |
| 详情 | 收货单号 | receiptNo | [index.vue:264](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L264) |
| 详情 | 外协单号 | orderNo | [index.vue:265](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L265) |
| 详情 | 关联计划单号 | planApprovalNo, planApprovalId | [index.vue:266](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L266) |
| 详情 | 项目名称 | projectName, projectId | [index.vue:267](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L267) |
| 详情 | 状态 | status | [index.vue:268](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L268) |
| 详情 | 确认时间 | confirmedAt | [index.vue:269](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L269) |
| 详情 | 反冲时间 | reversedAt | [index.vue:272](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L272) |
| 详情 | 备注 | remark | [index.vue:275](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L275) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:283](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L283) |
| 表列/明细列 | 物料 | materialNameSnapshot, materialCodeSnapshot, itemType | [index.vue:284](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L284) |
| 表列/明细列 | 类型 | itemType | [index.vue:289](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L289) |
| 表列/明细列 | 数量 | quantity | [index.vue:294](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L294) |
| 表列/明细列 | 来源 | itemType | [index.vue:295](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L295) |
| 表列/明细列 | 入库仓库 | itemType | [index.vue:296](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L296) |
| 表列/明细列 | 来源流水 | sourceStockLedgerId, targetStockLedgerId, outputReceiptItemId | [index.vue:297](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L297) |
| 表列/明细列 | 目标流水 | targetStockLedgerId, outputReceiptItemId | [index.vue:308](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L308) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:324](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L324) |
| 表列/明细列 | 收回物料 | outputReceiptItemId | [index.vue:325](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L325) |
| 表列/明细列 | 耗用材料 | sourceOrderItemId, sourceIssueItemId | [index.vue:328](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L328) |
| 表列/明细列 | 发料来源 | sourceIssueItemId | [index.vue:331](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L331) |
| 表列/明细列 | 耗用数量 | quantity | [index.vue:334](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L334) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:340](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L340) |
| 表列/明细列 | 产出明细 | outputReceiptItemId | [index.vue:341](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L341) |
| 表列/明细列 | 耗用分配（本单编号） | consumptionAllocationId | [index.vue:344](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L344) |
| 表列/明细列 | 投入数量 | allocatedInputQuantity | [index.vue:347](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L347) |
| 表列/明细列 | 投入成本 | allocatedInputCost | [index.vue:353](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L353) |
| 表列/明细列 | 服务费净额 | serviceNetAmount | [index.vue:354](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L354) |
| 表列/明细列 | 产出单位成本 | outputUnitCost | [index.vue:355](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L355) |
| 表单 | 收货单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:390](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L390) |
| 表单 | 操作原因 | actionReason | [index.vue:393](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L393) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L79) |
| 概览卡 | 外协收货详情 | {{ detail?.receiptNo &#124;&#124; '外协收货详情' }} | [index.vue:247](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L247) |
| 概览卡 | 单据状态 | {{ statusLabel(detail.status) }} | [index.vue:257](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L257) |
| 概览卡 | 收货明细 | {{ detail.items?.length ?? 0 }} | [index.vue:258](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L258) |
| 概览卡 | 投入映射 | {{ consumptionMappings.length }} | [index.vue:259](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue#L259) |

**PC：** [SimpleReceiptItems.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表列/明细列 | 物料 | orderItemId | [SimpleReceiptItems.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L16) |
| 表列/明细列 | 本次收回数量 | row.quantity | [SimpleReceiptItems.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L17) |
| 表列/明细列 | 入库仓库 | 由模板/子组件展示，未见静态prop绑定 | [SimpleReceiptItems.vue:18](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L18) |
| 表列/明细列 | 材料 | 由模板/子组件展示，未见静态prop绑定 | [SimpleReceiptItems.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L29) |
| 表列/明细列 | 本次实际耗用 | usage.quantity | [SimpleReceiptItems.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L30) |
| 表列/明细列 | 退回材料 | orderItemId | [SimpleReceiptItems.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L39) |
| 表列/明细列 | 本次退回数量 | row.quantity | [SimpleReceiptItems.vue:40](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L40) |
| 表列/明细列 | 退回仓库 | 由模板/子组件展示，未见静态prop绑定 | [SimpleReceiptItems.vue:41](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/SimpleReceiptItems.vue#L41) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 对账单号 | queryParams.reconciliationNo | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L45) |
| 筛选 | 订单 ID | queryParams.orderId | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L54) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L64) |
| 筛选 | 状态 | queryParams.status | [index.vue:70](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L70) |
| 表列/明细列 | 对账单号 | reconciliationNo | [index.vue:107](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L107) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:108](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L108) |
| 表列/明细列 | 外协单号 | orderNo | [index.vue:109](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L109) |
| 表列/明细列 | 服务含税 | serviceGrossAmount | [index.vue:110](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L110) |
| 表列/明细列 | 供应商扣款 | vendorLossDeduction | [index.vue:111](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L111) |
| 表列/明细列 | 调整金额 | adjustmentAmount | [index.vue:112](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L112) |
| 表列/明细列 | 应付金额 | payableAmount | [index.vue:113](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L113) |
| 表列/明细列 | 状态 | status | [index.vue:114](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L114) |
| 表列/明细列 | 操作 | id, status | [index.vue:121](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L121) |
| 表单 | 对账单号 | formData.reconciliationNo | [index.vue:218](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L218) |
| 表单 | 外协订单 | orderId | [index.vue:227](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L227) |
| 表单 | 调整金额 | formData.adjustmentAmount | [index.vue:237](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L237) |
| 表单 | 调整原因 | formData.adjustmentReason | [index.vue:242](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L242) |
| 表单 | 备注 | formData.remark | [index.vue:247](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L247) |
| 表列/明细列 | 订单明细 | row.orderItemId | [index.vue:261](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L261) |
| 表列/明细列 | 损耗数量 | row.quantity | [index.vue:270](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L270) |
| 表列/明细列 | 责任方 | row.responsibility | [index.vue:275](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L275) |
| 表列/明细列 | 损耗原因 | row.reason | [index.vue:283](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L283) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:288](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L288) |
| 详情 | 对账单号 | reconciliationNo | [index.vue:330](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L330) |
| 详情 | 项目名称 | projectName, projectId | [index.vue:333](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L333) |
| 详情 | 外协单号 | orderNo | [index.vue:334](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L334) |
| 详情 | 状态 | status | [index.vue:335](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L335) |
| 详情 | 服务含税 | serviceGrossAmount | [index.vue:338](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L338) |
| 详情 | 服务未税 | serviceNetAmount | [index.vue:339](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L339) |
| 详情 | 服务税额 | serviceTaxAmount | [index.vue:340](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L340) |
| 详情 | 公司损耗成本 | companyLossCost | [index.vue:341](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L341) |
| 详情 | 供应商损耗扣款 | vendorLossDeduction | [index.vue:344](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L344) |
| 详情 | 调整金额 | adjustmentAmount | [index.vue:347](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L347) |
| 详情 | 应付金额 | payableAmount | [index.vue:348](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L348) |
| 详情 | 备注 | remark | [index.vue:349](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L349) |
| 表列/明细列 | 订单明细（本单编号） | orderItemId | [index.vue:370](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L370) |
| 表列/明细列 | 净发料 | netIssuedQuantity | [index.vue:373](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L373) |
| 表列/明细列 | 净消耗 | netConsumedQuantity | [index.vue:374](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L374) |
| 表列/明细列 | 未用退回 | netUnusedReturnQuantity | [index.vue:375](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L375) |
| 表列/明细列 | 返修退回 | netRepairedReturnQuantity | [index.vue:381](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L381) |
| 表列/明细列 | 公司损耗 | companyLossQuantity | [index.vue:387](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L387) |
| 表列/明细列 | 供应商损耗 | vendorLossQuantity | [index.vue:388](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L388) |
| 表列/明细列 | 费用类型 | chargeType | [index.vue:402](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L402) |
| 表列/明细列 | 结算口径 | settlementBasis | [index.vue:403](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L403) |
| 表列/明细列 | 数量 | quantity | [index.vue:404](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L404) |
| 表列/明细列 | 含税单价 | taxIncludedUnitPrice | [index.vue:405](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L405) |
| 表列/明细列 | 税率 | taxRate | [index.vue:406](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L406) |
| 表列/明细列 | 含税金额 | grossAmount | [index.vue:407](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L407) |
| 表列/明细列 | 未税金额 | netAmount | [index.vue:408](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L408) |
| 表列/明细列 | 税额 | taxAmount | [index.vue:409](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L409) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:423](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L423) |
| 表列/明细列 | 关联损耗 | lossId | [index.vue:424](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L424) |
| 表列/明细列 | 发料来源（本单编号） | sourceIssueItemId | [index.vue:427](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L427) |
| 表列/明细列 | 来源库存台账 | sourceStockLedgerId | [index.vue:430](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L430) |
| 表列/明细列 | 数量 | quantity | [index.vue:437](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L437) |
| 表列/明细列 | 单位成本 | unitCost | [index.vue:438](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L438) |
| 表列/明细列 | 金额 | amount | [index.vue:439](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L439) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:448](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L448) |
| 表列/明细列 | 库存流水 | id | [index.vue:449](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L449) |
| 表列/明细列 | 方向 | direction | [index.vue:454](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L454) |
| 表列/明细列 | 变动数量 | changeQty | [index.vue:455](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L455) |
| 表列/明细列 | 单价 | unitPrice | [index.vue:456](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L456) |
| 表列/明细列 | 金额 | amount | [index.vue:457](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L457) |
| 表列/明细列 | 反向来源 | reverseSourceId | [index.vue:458](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L458) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:472](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L472) |
| 表列/明细列 | 成本类型 | costType | [index.vue:473](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L473) |
| 表列/明细列 | 金额 | amount | [index.vue:474](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L474) |
| 表列/明细列 | 记录类型 | reverseFlag | [index.vue:475](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L475) |
| 表列/明细列 | 反向来源 | reverseSourceId | [index.vue:478](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L478) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:489](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L489) |
| 表列/明细列 | 订单明细（本单编号） | orderItemId | [index.vue:490](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L490) |
| 表列/明细列 | 数量 | quantity | [index.vue:493](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L493) |
| 表列/明细列 | 责任方 | responsibility | [index.vue:494](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L494) |
| 表列/明细列 | 单位成本 | unitCost | [index.vue:495](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L495) |
| 表列/明细列 | 金额 | amount | [index.vue:496](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L496) |
| 表列/明细列 | 原因 | reason | [index.vue:497](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L497) |
| 表列/明细列 | 来源库存台账 | sourceStockLedgerId | [index.vue:498](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L498) |
| 表列/明细列 | 反向来源 | reverseSourceId | [index.vue:509](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L509) |
| 表列/明细列 | 订单明细（本单编号） | orderItemId | [index.vue:533](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L533) |
| 表列/明细列 | 取消前数量 | cancelledQuantityBefore | [index.vue:536](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L536) |
| 表列/明细列 | 取消增量 | cancelledQuantityDelta | [index.vue:542](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L542) |
| 表列/明细列 | 操作 | actionName | [index.vue:556](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L556) |
| 表列/明细列 | 操作人 | operatorUserName | [index.vue:557](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L557) |
| 表列/明细列 | 原因 | reason | [index.vue:558](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L558) |
| 表列/明细列 | 时间 | operateTime | [index.vue:559](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L559) |
| 表单 | 对账单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:607](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L607) |
| 表单 | 操作原因 | actionReason | [index.vue:610](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L610) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:90](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L90) |
| 概览卡 | RECONCILIATION DETAIL | {{ detail?.reconciliationNo &#124;&#124; '外协对账详情' }} | [index.vue:310](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L310) |
| 概览卡 | 当前状态 | {{ getStatusMeta(detail.status).label }} | [index.vue:323](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L323) |
| 概览卡 | 应付金额 | {{ formatDecimalDisplay(detail.payableAmount) }} | [index.vue:324](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L324) |
| 概览卡 | 服务含税 | {{ formatDecimalDisplay(detail.serviceGrossAmount) }} | [index.vue:325](../yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue#L325) |

**H5：** [ReceiptPage.vue](../mobile-h5/src/views/outsourcing/ReceiptPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [ReceiptPage.vue:34](../mobile-h5/src/views/outsourcing/ReceiptPage.vue#L34) |
| 详情卡 | 项目 | {{ row.projectName &#124;&#124; '—' }} | [ReceiptPage.vue:58](../mobile-h5/src/views/outsourcing/ReceiptPage.vue#L58) |
| 详情卡 | 外协订单 | {{ row.orderNo &#124;&#124; '—' }} | [ReceiptPage.vue:62](../mobile-h5/src/views/outsourcing/ReceiptPage.vue#L62) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(row.createTime) }} | [ReceiptPage.vue:66](../mobile-h5/src/views/outsourcing/ReceiptPage.vue#L66) |

**H5：** [ReceiptForm.vue](../mobile-h5/src/views/outsourcing/ReceiptForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 收货单号 | form.receiptNo | [ReceiptForm.vue:12](../mobile-h5/src/views/outsourcing/ReceiptForm.vue#L12) |
| H5表单 | 数量 | item.quantity | [ReceiptForm.vue:54](../mobile-h5/src/views/outsourcing/ReceiptForm.vue#L54) |
| H5表单 | 消耗数量 | mapping.quantity | [ReceiptForm.vue:72](../mobile-h5/src/views/outsourcing/ReceiptForm.vue#L72) |
| H5表单 | 备注 | form.remark | [ReceiptForm.vue:120](../mobile-h5/src/views/outsourcing/ReceiptForm.vue#L120) |

**H5：** [ReconciliationPage.vue](../mobile-h5/src/views/outsourcing/ReconciliationPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 共享选择表单 | 项目 | projectId | [ReconciliationPage.vue:34](../mobile-h5/src/views/outsourcing/ReconciliationPage.vue#L34) |
| 详情卡 | 项目 | {{ row.projectName &#124;&#124; '—' }} | [ReconciliationPage.vue:58](../mobile-h5/src/views/outsourcing/ReconciliationPage.vue#L58) |
| 详情卡 | 外协订单 | {{ row.orderNo &#124;&#124; '—' }} | [ReconciliationPage.vue:62](../mobile-h5/src/views/outsourcing/ReconciliationPage.vue#L62) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(row.createTime) }} | [ReconciliationPage.vue:66](../mobile-h5/src/views/outsourcing/ReconciliationPage.vue#L66) |

**H5：** [ReconciliationForm.vue](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 对账单号 | form.reconciliationNo | [ReconciliationForm.vue:11](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L11) |
| H5表单 | 损耗数量 | loss.quantity | [ReconciliationForm.vue:45](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L45) |
| H5表单 | 损耗原因 | loss.reason | [ReconciliationForm.vue:59](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L59) |
| H5表单 | 调整金额 | form.adjustmentAmount | [ReconciliationForm.vue:90](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L90) |
| H5表单 | 调整原因 | form.adjustmentReason | [ReconciliationForm.vue:95](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L95) |
| H5表单 | 备注 | form.remark | [ReconciliationForm.vue:101](../mobile-h5/src/views/outsourcing/ReconciliationForm.vue#L101) |


<a id="page-23"></a>

## 23. 财务：月度费用（新增）

财务菜单下新增费用列表、新增/修改表单、分摊详情、操作历史。不是费用申请审批页。

### 二期字段与处理规则

本页对照：[需求§10](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI23-001 | 表单/筛选/列表 | 费用月份 | 新增 | 建议expenseMonth | 月份选择；表单必填 | 同月同类型可多笔 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-002 | 表单/筛选/列表 | 费用类型 | 新增 | 建议expenseType | 必选：制造费用/五险一金 | 不混入公司手工类型 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-003 | 表单/列表/详情 | 费用总额 | 新增 | 建议totalAmount | 金额；必填；授权可改 | 修改后实时重算有效分摊，旧值保留历史 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-004 | 列表/详情 | 录入人、录入时间 | 新增展示建议 | 审计字段 | 只读 | 不需要审批轨迹 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-005 | 详情 | 项目、当月工费基数 | 新增 | 人工基数查询 | 只读 | 工费为0不分摊；实际成本和基数分开 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-006 | 详情 | 项目比例、分摊金额 | 新增 | 总额×项目基数/总基数 | 只读；金额2位 | 四舍五入；两种月费同公式 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-007 | 详情 | 尾差调整额/归属项目 | 新增 | 分摊计算结果 | 只读 | 最大工费基数；并列项目编号较小；多分扣回、少分补足 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-008 | 详情 | 有效分摊合计 | 新增 | 分摊结果合计 | 只读 | 必须等于本次总额 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-009 | 详情 | 公司成本转入金额 | 新增 | 无可分摊项目结果 | 只读 | 无符合项目则全部归公司，不重复入项目 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |
| UI23-010 | 历史 | 修改前后总额及分摊结果、操作人/时间 | 新增 | 操作记录 | 只读 | 旧金额不再参与有效合计 | [§10](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041)、[PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) |

**按钮与交互：** 有权限录入/确认后直接分摊，无审批；可改总额并立即刷新，不增作废或额外审批需求。2026-10-21用户确认：工费追加或返工工费更正后，受影响月份已确认月费自动重算；日期跨月时核对原、新两月。详情显示当前有效结果，历史保留重算前后基数、分摊结果及操作信息；旧结果不再累计到实际成本。

2026-10-21权限确认：月费后台按本公司全部符合条件项目计算；“月度费用查看”权限可查看完整项目分摊明细。普通项目页面的数据权限不扩展，菜单与操作仍须角色授权，不自动授予既有角色或套餐。

月度分摊明细按“月份＋类型”展示：已确认的多笔费用合计后，按项目当月实际工费比例统一分摊；尾差归工费最高项目，并列按原项目编号规则。单笔录入金额与当月有效费用总额分别标明，不能把月度合计误标为该笔金额，也不另行按录入笔数计算尾差。

2026-10-21用户确认：项目最终分摊金额不得为负。仅当扣回会超过尾差项目当前金额时，按工费从高到低、并列项目编号从小到大依次扣到最低0元，余差再扣下一项目。详情逐行展示实际调整额，特殊情况下不能把全部负尾差误标为仅由一个项目承担；普通尾差规则保持。

<span style="color: #d32f2f;">2026-10-20已确认制造工序实际开始起算、跨月不均摊、逐月实际人工费上报统计，旧300/400连续基数示例撤销；D01已确认：未开始累积初始工费、已开始追加计操作当月；D02已确认逐月实际上报、不均摊，不影响制造费用/五险一金已确认比例公式。</span>

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-24"></a>

## 24. 财务：公司成本（新增）

新增公司成本列表、手工登记表单、来源详情。手工登记与领料/月费派生成本共用查询，操作入口分开。

### 二期字段与处理规则

本页对照：[需求§11](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI24-001 | 表单/列表/详情 | 费用日期 | 新增 | 建议occurDate | 默认当天；允许自选 | 不套工费只能今天以后的限制 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-002 | 表单/列表/详情 | 费用类型 | 新增 | 建议costType | 手工填写 | 不是固定制造/五险二选一 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-003 | 表单/列表/详情 | 金额 | 新增 | 建议amount | 金额输入 | 直接计公司成本 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-004 | 表单/详情 | 用途 | 新增 | 建议purpose | 文本输入 | 原需求已列字段；必填细则未另定，不自行增加长文本字数要求 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-005 | 表单/详情 | 备注 | 新增 | remark | 文本 | 不增附件必填 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-006 | 列表/详情 | 来源类型、来源单据 | 新增 | 手工/公司领料/无项目月费 | 只读 | 公司一般两来源，月费无项目自动转入为特殊第三类 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-007 | 详情 | 录入人/时间、有效金额与派生修订 | 新增展示建议 | 审计和有效成本 | 只读 | 红冲/月费重算不是允许手工表单编辑 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |
| UI24-008 | 筛选 | 日期、类型、来源 | 新增展示建议 | 查询条件 | 选填 | 不增加业务录入字段 | [§11](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046)、[PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) |

**按钮与交互：** 手工提交直接生效，无审批/确认/修改/作废；公司领料必须审批；不进入任何项目或客户利润。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-25"></a>

## 25. 财务：运费（新增）

新增运费列表、填写表单、详情；多项目分配是表单内明细，不新增审批页。

### 二期字段与处理规则

本页对照：[需求§12](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI25-001 | 表单/列表/详情 | 发生日期 | 新增 | occurDate | 必选日期，YYYY-MM-DD | 2026-09-24用户确认按日期记录，不记录时分秒 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-002 | 表单/列表/详情 | 方向 | 新增 | 建议direction | 回厂/出厂选择 | 区分项目运费方向 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-003 | 表单/列表/详情 | 运费总额 | 新增 | 建议totalAmount | 金额；必填 | 等于项目分配合计 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-004 | 分配明细 | 项目 | 新增 | projectId | 必选；可多项目 | 仅可见项目，已完成项目仍允许 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-005 | 分配明细 | 分配金额 | 新增 | 建议allocatedAmount | 金额输入 | 手工分配，不自动均摊 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-006 | 表单 | 已分配合计、未分配差额 | 新增展示 | 明细合计计算 | 只读 | 差额不为0不能提交 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-007 | 表单/详情 | 凭据附件 | 新增 | attachmentUrls | 必传 | 沿现有上传组件，不在本次新增未定文件类型限制 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-008 | 列表/详情 | 项目及各项目承担额 | 新增 | 分配明细 | 只读 | 一单多项目能查看完整分配，不只显示第一个项目 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |
| UI25-009 | 详情 | 录入人、时间、成本来源 | 新增展示建议 | 审计与关联成本 | 只读 | 不额外创建审批轨迹 | [§12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) |

**按钮与交互：** 提交直接成本；无审批；提交后不允许修改；填写期间调整分配不提前生成成本。

### 当前代码已有字段（保留与改造基线）

当前项目域尚无对应专用完整页面，本节为新增页面拆分；不把通用费用申请页算作已有实现。

<a id="page-26"></a>

## 26. 发货/成品出库与技术资料

沿原成品出库列表、表单、详情及发货动作；这里不是新建运费表单。

### 二期字段与处理规则

本页对照：[需求§3、8](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI26-001 | 表单/列表/详情 | 出库单号、项目、客户、日期、车辆、数量 | 已有保留 | 既有出库字段 | 沿原校验 | 项目生成日期已回显，不再重复新增 | [§3、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030) |
| UI26-002 | 表单/详情 | 物料、产品名、规格、单位、数量、单价、明细备注 | 已有保留 | 既有items字段 | 沿档案回填及校验 | 发货金额不直接当新的人工或材料领料成本 | [§3、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030) |
| UI26-003 | 详情 | 最新技术准备附件 | 新增共用展示 | 项目技术准备 | 只读 | 仅同项目存在才显示；维修没有也能继续 | [§3、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030) |
| UI26-004 | 表单/详情 | 出库仓库 | 2026-10-22最新确认仓内单仓办理 | items[].warehouseId及当前仓上下文 | 仓库详情带入当前仓，所有明细固定本仓，详情显示实际仓库 | 前后端拒绝混仓；只扣本仓，不借其他仓库存、不回落默认仓。独立领料跨仓规则不用于成品发货 | [§3、8](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012)、[PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030) |

**按钮与交互：** 既有发货权限与签收流程保留，技术附件不复制版本。

2026-11-04用户确认（PH2-084）：PC成品出库详情重设计，突出单据/明细/确认信息，技术资料后置。验收入库、采购入库、成品出库及仓内领料出库增加“打印单据”，A4横向；保留单据状态、数量/价额原始精度，领料按仓及实际耗用批次列原始价额，附本仓有效金额，不用整单金额代替本仓。沿原查看权限，不增加库存/审批操作。

2026-10-22最新确认覆盖此前同单跨仓的办理方式：成品出库在当前仓库内开单，所有行属于本仓；独立领料申请才保留逐行多仓选择。PC与uni-app H5/微信小程序同步，既有成品发货、签收等流程不另行重设。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 出库单号 | queryParams.outboundNo | [index.vue:12](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L12) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:13](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L13) |
| 筛选 | 客户名称 | queryParams.customerName | [index.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L14) |
| 筛选 | 状态 | queryParams.status | [index.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L15) |
| 表列/明细列 | 出库单号 | outboundNo | [index.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L26) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:27](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L27) |
| 表列/明细列 | 客户名称 | customerName | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L28) |
| 表列/明细列 | 出库日期 | outboundDate | [index.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L29) |
| 表列/明细列 | 仓库 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L30) |
| 表列/明细列 | 出库数量 | totalQty | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L31) |
| 表列/明细列 | 状态 | status | [index.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L32) |
| 表列/明细列 | 操作 | id, status | [index.vue:33](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L33) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 产品 | productName | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 规格 | specModel | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 物料名称 | materialName | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 数量 | qty | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 单位 | unit | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 单价 | unitPrice | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 金额 | amount | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表列/明细列 | 备注 | remark | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L48) |
| 表单 | 出库单号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L63) |
| 表单 | 冲销原因 | reverseReason | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L63) |
| 详情卡 | 出库单号 | {{ detail.outboundNo }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 出库日期 | {{ displayDate(detail.outboundDate) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 客户名称 | {{ detail.customerName &#124;&#124; '-' }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 车辆号 | {{ detail.vehicleNo &#124;&#124; '-' }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 出库仓库 | 默认仓库 | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 详情卡 | 创建时间 | {{ displayDateTime(detail.createTime) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L46) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:21](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L21) |
| 概览卡 | 成品出库详情 | {{ detail?.outboundNo &#124;&#124; '正在加载' }} | [index.vue:41](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L41) |
| 概览卡 | 业务状态 | {{ getStatusMeta(detail.status).label }} | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L45) |
| 概览卡 | 出库明细 | {{ detail.items.length }} | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L45) |
| 概览卡 | 项目 | {{ detail.projectName &#124;&#124; (detail.projectId ? '名称不可用' : '—') }} | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue#L45) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**PC：** [ProductOutboundForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 出库单号 | formData.outboundNo | [ProductOutboundForm.vue:23](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L23) |
| 表单 | 项目 | formData.projectId | [ProductOutboundForm.vue:24](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L24) |
| 表单 | 客户名称 | formData.customerName | [ProductOutboundForm.vue:25](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L25) |
| 表单 | 出库日期 | formData.outboundDate | [ProductOutboundForm.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L26) |
| 表单 | 车辆号 | formData.vehicleNo | [ProductOutboundForm.vue:33](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L33) |
| 表单 | 出库仓库 | 由模板/子组件展示，未见静态prop绑定 | [ProductOutboundForm.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L34) |
| 表单 | 项目生成日期 | projectId | [ProductOutboundForm.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L35) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [ProductOutboundForm.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L46) |
| 表列/明细列 | 物料 * | row.materialId | [ProductOutboundForm.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L47) |
| 表列/明细列 | 产品名称 * | row.productName | [ProductOutboundForm.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L48) |
| 表列/明细列 | 规格型号 | row.specModel | [ProductOutboundForm.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L49) |
| 表列/明细列 | 单位 | row.unit | [ProductOutboundForm.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L50) |
| 表列/明细列 | 数量 * | row.qty | [ProductOutboundForm.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L51) |
| 表列/明细列 | 单价 | row.unitPrice | [ProductOutboundForm.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L52) |
| 表列/明细列 | 明细备注 | row.remark | [ProductOutboundForm.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L53) |
| 表列/明细列 | 操作 | 由模板/子组件展示，未见静态prop绑定 | [ProductOutboundForm.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L54) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [ProductOutboundForm.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L62) |
| 表单 | 备注 | formData.remark | [ProductOutboundForm.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L63) |
| 概览卡 | PRODUCT OUTBOUND | {{ formData.id ? '维护出库草稿' : '创建出库草稿' }} | [ProductOutboundForm.vue:6](../yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue#L6) |

2026-11-04用户确认（PH2-083）：PC成品出库客户名称改为客户档案下拉，支持搜索和清空；旧单原名称保留回显，仍保存现有名称字段，不自动变更项目客户归属。出库新增/编辑权限可读取客户编号名称简表，不开放客户详情/统计/维护。客户读取失败显式提示并可重试。



**H5：** [ProductOutboundPage.vue](../mobile-h5/src/views/ProductOutboundPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 出库单号筛选 | filterOutboundNo | [ProductOutboundPage.vue:37](../mobile-h5/src/views/ProductOutboundPage.vue#L37) |
| 共享选择表单 | 项目筛选 | filterProjectId | [ProductOutboundPage.vue:38](../mobile-h5/src/views/ProductOutboundPage.vue#L38) |
| H5表单 | 客户名称筛选 | filterCustomerName | [ProductOutboundPage.vue:49](../mobile-h5/src/views/ProductOutboundPage.vue#L49) |
| H5表单 | 出库单号 | draftForm.outboundNo | [ProductOutboundPage.vue:256](../mobile-h5/src/views/ProductOutboundPage.vue#L256) |
| 共享选择表单 | 项目 | draftForm.projectId | [ProductOutboundPage.vue:257](../mobile-h5/src/views/ProductOutboundPage.vue#L257) |
| H5表单 | 客户名称 | draftForm.customerName | [ProductOutboundPage.vue:258](../mobile-h5/src/views/ProductOutboundPage.vue#L258) |
| H5表单 | 出库日期 | draftForm.outboundDate | [ProductOutboundPage.vue:259](../mobile-h5/src/views/ProductOutboundPage.vue#L259) |
| H5表单 | 车辆号 | draftForm.vehicleNo | [ProductOutboundPage.vue:260](../mobile-h5/src/views/ProductOutboundPage.vue#L260) |
| H5表单 | 备注 | draftForm.remark | [ProductOutboundPage.vue:261](../mobile-h5/src/views/ProductOutboundPage.vue#L261) |
| H5表单 | 冲销原因 | reverseReason | [ProductOutboundPage.vue:304](../mobile-h5/src/views/ProductOutboundPage.vue#L304) |
| 详情卡 | 出库日期 | {{ displayDate(item.outboundDate) }} | [ProductOutboundPage.vue:90](../mobile-h5/src/views/ProductOutboundPage.vue#L90) |
| 详情卡 | 车辆 | {{ item.vehicleNo &#124;&#124; '-' }} | [ProductOutboundPage.vue:91](../mobile-h5/src/views/ProductOutboundPage.vue#L91) |
| 详情卡 | 项目名称 | {{ detail.projectName &#124;&#124; '名称不可用' }} | [ProductOutboundPage.vue:179](../mobile-h5/src/views/ProductOutboundPage.vue#L179) |
| 详情卡 | 仓库 | {{ detail.warehouseName &#124;&#124; detail.warehouseCode &#124;&#124; '-' }} | [ProductOutboundPage.vue:180](../mobile-h5/src/views/ProductOutboundPage.vue#L180) |
| 详情卡 | 车辆 | {{ detail.vehicleNo &#124;&#124; '-' }} | [ProductOutboundPage.vue:181](../mobile-h5/src/views/ProductOutboundPage.vue#L181) |
| 详情卡 | 备注 | {{ detail.remark &#124;&#124; '-' }} | [ProductOutboundPage.vue:182](../mobile-h5/src/views/ProductOutboundPage.vue#L182) |
| 详情卡 | 创建时间 | {{ displayDateTime(detail.createTime) }} | [ProductOutboundPage.vue:183](../mobile-h5/src/views/ProductOutboundPage.vue#L183) |
| 详情卡 | 节点 | 确认出库 | [ProductOutboundPage.vue:188](../mobile-h5/src/views/ProductOutboundPage.vue#L188) |
| 详情卡 | 单据状态 | {{ statusLabel(detail.status) }} | [ProductOutboundPage.vue:189](../mobile-h5/src/views/ProductOutboundPage.vue#L189) |
| 详情卡 | 确认人 | {{ detail.confirmUserName &#124;&#124; (detail.confirmUserId ? '名称不可用' : '未记录') }} | [ProductOutboundPage.vue:190](../mobile-h5/src/views/ProductOutboundPage.vue#L190) |
| 详情卡 | 确认时间 | {{ displayDateTime(detail.confirmTime) }} | [ProductOutboundPage.vue:191](../mobile-h5/src/views/ProductOutboundPage.vue#L191) |
| 详情卡 | 确认意见 | 未提供确认意见 | [ProductOutboundPage.vue:192](../mobile-h5/src/views/ProductOutboundPage.vue#L192) |


<a id="page-27"></a>

## 27. 成本流水与项目费用详情

保留成本流水筛选/列表及项目费用明细；新增成本来源可追溯到各新业务页。

### 二期字段与处理规则

本页对照：[需求§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI27-001 | 筛选/列表 | 项目、来源类型、来源单据、费用类型、日期 | 已有调整 | 现有查询与台账字段 | 沿现有控件 | 增加工序/维修/返工/月费/运费等来源映射 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI27-002 | 列表/详情 | 费用金额 | 已有调整 | amount | 只读 | 人工显示真实工费，不再用0金额加小时替代 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI27-003 | 列表/详情 | 工时 | 移除展示 | workHours | 不展示 | 报工与报表同步去工时 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI27-004 | 列表/详情 | 来源说明、发生日期、备注、创建时间 | 已有保留 | sourceDescription/occurDate/remark/createTime | 只读 | 来源清楚且可跳原单 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI27-005 | 详情 | 原有效金额、现有效金额、修订记录 | 新增展示建议 | 红冲/月费修订记录 | 只读 | 历史旧版本不重复算到总额 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI27-006 | 筛选/列表 | 公司成本 | 不混入项目流水 | 独立公司成本查询 | 独立菜单 | 不通过虚拟项目表示公司成本 | [§5、6、8、9、10、11、12](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001)、[PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019)、[PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023)、[PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044)、[PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048)、[PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |

**按钮与交互：** 不提供直接手改总成本入口。已完成项目的合法晚到费用仍刷新。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L48) |
| 筛选 | 来源类型 | queryParams.sourceType | [index.vue:63](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L63) |
| 筛选 | 来源单据 | queryParams.sourceId | [index.vue:74](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L74) |
| 筛选 | 费用类型 | queryParams.costType | [index.vue:91](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L91) |
| 筛选 | 发生日期 | queryParams.occurDate | [index.vue:104](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L104) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:203](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L203) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:204](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L204) |
| 表列/明细列 | 来源类型 | sourceType | [index.vue:209](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L209) |
| 表列/明细列 | 来源单据 | sourceNo | [index.vue:214](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L214) |
| 表列/明细列 | 费用类型 | costType | [index.vue:219](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L219) |
| 表列/明细列 | 费用金额 | amount | [index.vue:226](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L226) |
| 表列/明细列 | 工时 | workHours | [index.vue:233](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L233) |
| 表列/明细列 | 发生日期 | occurDate | [index.vue:240](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L240) |
| 表列/明细列 | 备注 | remark | [index.vue:241](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L241) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:244](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue#L244) |

**PC：** [ProjectExpenseDetails.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表列/明细列 | 发生日期 | occurDate | [ProjectExpenseDetails.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L16) |
| 表列/明细列 | 费用类型 | costType | [ProjectExpenseDetails.vue:19](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L19) |
| 表列/明细列 | 业务来源 | sourceType, sourceNo, sourceDescription, sourceId | [ProjectExpenseDetails.vue:22](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L22) |
| 表列/明细列 | 金额（元） | sourceType, costType, amount | [ProjectExpenseDetails.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L29) |
| 表列/明细列 | 工时（小时） | sourceType, costType, workHours | [ProjectExpenseDetails.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L32) |
| 概览卡 | 项目总成本 | {{ formatDecimalDisplay(totalCostAmount, '—') }} | [ProjectExpenseDetails.vue:6](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L6) |
| 概览卡 | 累计工时 | {{ formatDecimalDisplay(totalWorkHours, '—') }} | [ProjectExpenseDetails.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/base/ProjectExpenseDetails.vue#L7) |


<a id="page-28"></a>

## 28. 经营报表与驾驶舱

保留既有报表目录、查询条件、结果表、图表和导出；字段来自reportCatalog.mjs及接口动态结果。

2026-11-04 PH2-086：领料分析、费用分析、成本结构增加“统计月份”起止月份选择（自然月含首尾，可清空查看全部）；查询/汇总/导出使用相同条件，费用和成本按成本发生日，领料按实际出库时间，库存预警仍为当前库存。内置费用类型/来源名称和默认排序字段中文显示，保留自定义费用名称；导出费用类型及分组业务项目值同步中文。权限及既有成本有效性口径不变。


2026-10-30 PH2-051展示确认：项目、部门、人员分组保留，各组内按工序分别显示目标量、已报量和工序进度；不得把不同工序数量相加显示为成品数量。项目整体进度仍使用验收进度。查询、分组结果和导出均保留工序身份，历史报工人员/部门不因改派重归属。

### 二期字段与处理规则

本页对照：[需求§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI28-001 | 工时统计 | 工时 | 移除/替换展示 | work_hours | 改为产品数量和进度 | 不能按小时折算二期工费 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-002 | 工序生产统计 | 投入工时 | 移除/替换展示 | work_hours | 数量/进度 | 保留工序编码名称等维度，新增目标/已报量须接口支持 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-003 | 返工质量 | 返工成本 | 调整分类/标签 | rework_cost_amount | 只读 | 返工工费归人工，但保留返工来源分析 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-004 | 项目利润 | 合同额、回款、总成本、利润、利润率 | 已有保留/金额刷新 | 既有报表字段 | 只读 | 利润=已收-成本 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-005 | 客户统计 | 客户、项目数/订单数、成本、利润 | 新增/调整 | customerId+项目汇总 | 可按现有时间条件查询 | 改挂后历史归属随项目；客户名非主键 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-006 | 领料分析 | 数量、金额、物料、项目 | 已有调整 | FIFO有效领料事实 | 只读 | 历史调价后刷新，采购不算材料成本 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-007 | 费用分析/成本结构 | 来源、费用类型、金额 | 已有调整 | 有效台账 | 只读 | 包含月费/运费/人工，剔除采购和虚拟外协损耗 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-008 | 库存查看 | 仓库、物料、可用量 | 新增/调整 | 分仓余额 | 只读 | 不擅自新增分仓预警业务规则 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |
| UI28-009 | 月度经营 | 月份、项目/客户金额 | 已有调整 | 新费用有效结果 | 只读 | 2026-10-30确认成本按自然月，项目及客户按当前归属；订单、回款保留原截止周期 | [§1、5、10、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007)、[PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043)、[PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051)、[PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) |

**按钮与交互：** 查询、图表、导出统一字段口径。驾驶舱与项目详情金额一致，不能各自重算出不同利润。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/index.vue)

该组件以子组件/动态配置渲染，字段继续见所属业务页及下列动态定义，不据此视为“没有字段”。

**PC：** [ReportCriteriaPanel.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 截止日期 | cutoffDate | [ReportCriteriaPanel.vue:11](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue#L11) |
| 表单 | 筛选条件 | filter.fieldCode, filter.operator, filter.value | [ReportCriteriaPanel.vue:24](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue#L24) |
| 表单 | 分组字段 | groupBy | [ReportCriteriaPanel.vue:38](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue#L38) |
| 表单 | 排序规则 | sort.fieldCode, sort.order | [ReportCriteriaPanel.vue:39](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue#L39) |

**PC：** [ReportResultPanel.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportResultPanel.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 概览卡 | 结果总数 | {{ result?.total ?? 0 }} | [ReportResultPanel.vue:7](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportResultPanel.vue#L7) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 动态详情定义 | 经营概览 | loadSummary(), () =&gt; undefined | [index.vue:153](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L153) |
| 动态详情定义 | 项目状态 | ProjectDashboardApi.getProjectStatus(), (value: ProjectStatusResult) =&gt; (status.value = value) | [index.vue:154](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L154) |
| 动态详情定义 | 验收进度 | ProjectDashboardApi.getProjectRank(), (value: ProjectRankResult) =&gt; (rank.value = value) | [index.vue:155](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L155) |
| 动态详情定义 | 回款趋势 | ProjectDashboardApi.getReceiptTrend(), (value: ReceiptTrendResult) =&gt; (receipt.value = value) | [index.vue:156](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L156) |
| 动态详情定义 | 物料提醒 | ProjectDashboardApi.getWarningList(), (value: WarningResult) =&gt; (warning.value = value) | [index.vue:157](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L157) |
| 动态详情定义 | 延期提醒 | ProjectDashboardApi.getOverdueProjects(), (value: OverdueResult) =&gt; (overdue.value = value) | [index.vue:158](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L158) |
| 动态详情定义 | 成本构成 | ProjectDashboardApi.getCostStructure(), (value: CostStructureResult) =&gt; (cost.value = value) | [index.vue:159](../yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue#L159) |

**H5：** [DashboardPage.vue](../mobile-h5/src/views/DashboardPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 概览卡 | 验收进度 | {{ formatPercent(item.progressPercent) }} | [DashboardPage.vue:65](../mobile-h5/src/views/DashboardPage.vue#L65) |
| 概览卡 | 累计回款 | {{ formatMoney(receipt?.totalReceiptAmount) }} | [DashboardPage.vue:79](../mobile-h5/src/views/DashboardPage.vue#L79) |
| 概览卡 | 累计成本 | {{ formatMoney(cost?.totalCostAmount) }} | [DashboardPage.vue:80](../mobile-h5/src/views/DashboardPage.vue#L80) |


<a id="page-29"></a>

## 29. 关联页面中既有字段保留范围

合同、回款、签收、质保、原项目费用申请不是本次新增模块。下方列其代码中已有字段用于防止漏保留，不据此新建二期业务。

### 二期字段与处理规则

本页对照：[需求§2、13](superpowers/specs/2026-09-17-new-requirements-assessment.md)；任务 [PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053)。

| 字段规则ID | 区域 | 字段 | 分类 | 当前标识／来源／建议标识 | 控件、必填与编辑规则 | 联动与业务规则 | 需求依据 | 任务对照 |
|---|---|---|---|---|---|---|---|---|
| UI29-001 | 关联合同/回款/签收/质保 | 既有表单、列表和详情字段 | 已有保留 | 下方源码基线 | 沿原权限和业务校验 | 二期只适配项目/客户名称关联，未批准其他改造 | [§2、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053) |
| UI29-002 | 原费用申请 | 项目、费用类型、金额、发生日期、附件、审批等 | 已有保留 | 现有costApply字段 | 沿原审批 | 不替代无审批的月费/运费/公司手工表单 | [§2、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053) |
| UI29-003 | 相关详情 | 客户名称/项目名称 | 联动核对 | 当前项目/客户关联 | 只读或沿原入口 | 不能新增独立客户文字覆盖客户档案关系 | [§2、13](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003)、[PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053) |
| UI29-004 | 合同筛选/表单/列表/详情 | 客户 | 2026-11-03新增确认 | customerId/customerName | 筛选选填；新增/编辑选填且可清空，名称只读回显 | 按合同所选客户筛选；只允许同租户有效客户，不自动改变项目客户/金额；合同查看/新增/编辑允许读取编号名称简表 | 2026-11-03用户确认 | [PH2-082](PHASE2_DEVELOPMENT_TASKS.md#ph2-082) |

**按钮与交互：** 不扩充签收、质保、回款流程；保留现有合同归集。

2026-11-04用户确认（PH2-085）：PC客户签收表单的客户名称改为可搜索、可清空的客户简表下拉，保留旧名称回显和原customerName提交；签收新增/编辑允许读取客户编号名称简表，不扩客户详情/统计/维护。签收表单内部区块24px间距，字段行24px留白，原签收人/质保/附件规则保持。

### 当前代码已有字段（保留与改造基线）

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 合同编号 | queryParams.contractNo | [index.vue:61](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L61) |
| 筛选 | 合同状态 | queryParams.status | [index.vue:70](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L70) |
| 表列/明细列 | 合同编号 | contractNo | [index.vue:125](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L125) |
| 表列/明细列 | 关联订单数 | projectIds | [index.vue:128](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L128) |
| 表列/明细列 | 合同金额（元） | contractAmount | [index.vue:131](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L131) |
| 表列/明细列 | 附件 | attachmentUrls | [index.vue:134](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L134) |
| 表列/明细列 | 状态 | status | [index.vue:137](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L137) |
| 表列/明细列 | 备注 | remark | [index.vue:144](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L144) |
| 表列/明细列 | 更新时间 | updateTime | [index.vue:145](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L145) |
| 表单 | 合同编号 | formData.contractNo | [index.vue:216](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L216) |
| 表单 | 合同附件 | formData.attachmentUrls | [index.vue:224](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L224) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [index.vue:230](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L230) |
| 表单 | 备注 | formData.remark | [index.vue:237](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L237) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:348](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L348) |
| 表列/明细列 | 操作 | projectId | [index.vue:349](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L349) |
| 表单 | 目标合同 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:394](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L394) |
| 表单 | 项目/订单 | bindProjectId | [index.vue:395](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L395) |
| 表单 | 项目名称 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:422](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L422) |
| 表单 | 目标合同 ID | targetContractId | [index.vue:423](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L423) |
| 表单 | 变更原因 | reason | [index.vue:427](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L427) |
| 详情卡 | 合同编号 | {{ detailContract.contractNo }} | [index.vue:298](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L298) |
| 详情卡 | 合同金额（元） | {{ formatContractAmount(detailContract.contractAmount) }} | [index.vue:299](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L299) |
| 详情卡 | 创建时间 | {{ formatDateTime(detailContract.createTime) }} | [index.vue:300](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L300) |
| 详情卡 | 更新时间 | {{ formatDateTime(detailContract.updateTime) }} | [index.vue:301](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L301) |
| 详情卡 | 金额口径 | 当前可见范围内所属项目金额合计，随项目金额和关联变化更新。 | [index.vue:302](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L302) |
| 详情卡 | 备注 | {{ detailContract.remark &#124;&#124; '-' }} | [index.vue:303](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L303) |
| 概览卡 | 当前范围 | {{ total }} 份合同&lt;/strong&gt;         &lt;/div&gt;         &lt;el-button :disabled="loading" plain @click="getList"&gt;           &lt;Icon class="mr-5px" icon="ep:refresh" /&gt;刷新         &lt;/el-button&gt;         &lt;el-button           type="primary"           v-hasPermi="['project:contract:create']"           @click="openForm('create')"         &gt;           &lt;Icon class="mr-5px" icon="ep:plus" /&gt;新增合同         &lt;/el-button&gt;       &lt;/div&gt;       &lt;div class="contract-hero__trail" aria-hidden="true"&gt;&lt;i&gt;&lt;/i&gt;&lt;i&gt;&lt;/i&gt;&lt;i&gt;&lt;/i&gt;&lt;/div&gt;     &lt;/header&gt;      &lt;section class="contract-metrics" aria-label="合同概览"&gt;       &lt;article v-for="item in contractOverview" :key="item.label"&gt;         &lt;span class="contract-metrics__icon" :class="`contract-metrics__icon--${item.tone}`"&gt;           &lt;Icon :icon="item.icon" :size="21" /&gt;         &lt;/span&gt;         &lt;div&gt;           &lt;span&gt;{{ item.label }}&lt;/span&gt;           &lt;strong&gt;{{ item.value }} | [index.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L16) |
| 概览卡 | 共 | {{ total }} | [index.vue:96](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L96) |
| 概览卡 | CONTRACT RECORD | {{ formTitle }} | [index.vue:197](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L197) |
| 概览卡 | 当前状态 | {{ getContractStatusLabel(detailContract.status) }} | [index.vue:288](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L288) |
| 概览卡 | 关联订单数 | {{ detailProjectRows.length }} 单&lt;/strong&gt;&lt;small&gt;当前可见范围&lt;/small&gt;&lt;/article&gt;             &lt;article&gt;&lt;span&gt;合同附件&lt;/span&gt;&lt;strong&gt;{{ detailContract.attachmentUrls?.length ?? 0 }} | [index.vue:289](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L289) |
| 概览卡 | 最近更新 | {{ formatDateTime(detailContract.updateTime) }} | [index.vue:291](../yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue#L291) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 回款单号 | query.receiptNo | [index.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L15) |
| 筛选 | 项目 | query.projectId | [index.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L16) |
| 筛选 | 付款方 | query.payerName | [index.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L17) |
| 筛选 | 回款日期 | query.receiptDate | [index.vue:18](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L18) |
| 筛选 | 状态 | query.approvalStatus | [index.vue:19](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L19) |
| 表列/明细列 | 回款单号 | receiptNo | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L30) |
| 表列/明细列 | 项目 | projectName | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L31) |
| 表列/明细列 | 回款金额（元） | receiptAmount | [index.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L32) |
| 表列/明细列 | 回款日期 | receiptDate | [index.vue:33](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L33) |
| 表列/明细列 | 付款方 | payerName | [index.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L34) |
| 表列/明细列 | 状态 | approvalStatus | [index.vue:35](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L35) |
| 表列/明细列 | 操作 | id, approvalStatus | [index.vue:36](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/index.vue#L36) |

**PC：** [ReceiptRecordDialog.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 详情 | 回款单号 | receiptNo | [ReceiptRecordDialog.vue:9](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L9) |
| 详情 | 状态 | approvalStatus | [ReceiptRecordDialog.vue:10](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L10) |
| 详情 | 项目 | projectName | [ReceiptRecordDialog.vue:11](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L11) |
| 详情 | 回款金额（元） | receiptAmount | [ReceiptRecordDialog.vue:12](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L12) |
| 详情 | 回款日期 | receiptDate | [ReceiptRecordDialog.vue:13](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L13) |
| 详情 | 付款方 | payerName | [ReceiptRecordDialog.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L14) |
| 详情 | 记录编号 | id | [ReceiptRecordDialog.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L15) |
| 详情 | 项目编号 | projectId | [ReceiptRecordDialog.vue:16](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L16) |
| 详情 | 创建时间 | createTime | [ReceiptRecordDialog.vue:17](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L17) |
| 详情 | 历史流程编号 | processInstanceId | [ReceiptRecordDialog.vue:18](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L18) |
| 详情 | 备注 | remark | [ReceiptRecordDialog.vue:19](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L19) |
| 表单 | 回款单号 | form.receiptNo | [ReceiptRecordDialog.vue:25](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L25) |
| 表单 | 项目 | form.projectId | [ReceiptRecordDialog.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L26) |
| 表单 | 回款金额（元） | form.receiptAmount | [ReceiptRecordDialog.vue:27](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L27) |
| 表单 | 回款日期 | form.receiptDate | [ReceiptRecordDialog.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L28) |
| 表单 | 付款方 | form.payerName | [ReceiptRecordDialog.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L30) |
| 表单 | 备注 | form.remark | [ReceiptRecordDialog.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L31) |
| 表单 | 补充字段 | form.customData, customValid | [ReceiptRecordDialog.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/receiptRecord/ReceiptRecordDialog.vue#L32) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 签收单号 | queryParams.signoffNo | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L30) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L31) |
| 筛选 | 出库单 | queryParams.outboundId | [index.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L32) |
| 筛选 | 状态 | queryParams.status | [index.vue:33](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L33) |
| 表列/明细列 | 签收单号 | signoffNo | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L48) |
| 表列/明细列 | 项目名称 | projectName, projectId | [index.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L49) |
| 表列/明细列 | 出库单号 | outboundNo, outboundId | [index.vue:50](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L50) |
| 表列/明细列 | 客户名称 | customerName | [index.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L51) |
| 表列/明细列 | 签收人 | signoffUser | [index.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L52) |
| 表列/明细列 | 签收日期 | signoffDate | [index.vue:53](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L53) |
| 表列/明细列 | 状态 | status | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L54) |
| 表列/明细列 | 操作 | id, status | [index.vue:55](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L55) |
| 详情卡 | 签收单号 | {{ detail.signoffNo }} | [index.vue:84](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L84) |
| 详情卡 | 客户名称 | {{ detail.customerName &#124;&#124; '-' }} | [index.vue:85](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L85) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:86](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L86) |
| 详情卡 | 出库单号 | {{ formatBusinessName(detail.outboundNo, detail.outboundId) }} | [index.vue:86](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L86) |
| 详情卡 | 客户签收人 | {{ detail.signoffUser &#124;&#124; '-' }} | [index.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L87) |
| 详情卡 | 签收日期 | {{ formatDate(detail.signoffDate) }} | [index.vue:87](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L87) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:41](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L41) |
| 概览卡 | 客户签收详情 | {{ detail?.signoffNo &#124;&#124; '正在加载' }} | [index.vue:72](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L72) |
| 概览卡 | 签收状态 | {{ statusLabel(detail.status) }} | [index.vue:77](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L77) |
| 概览卡 | 签收日期 | {{ formatDate(detail.signoffDate) }} | [index.vue:78](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L78) |
| 概览卡 | 质保周期 | {{ formatDate(detail.warrantyStartDate) }} | [index.vue:79](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue#L79) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**PC：** [DeliverySignoffForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 签收单号 | formData.signoffNo | [DeliverySignoffForm.vue:47](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L47) |
| 表单 | 签收日期 | formData.signoffDate | [DeliverySignoffForm.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L52) |
| 表单 | 项目 | formData.projectId | [DeliverySignoffForm.vue:57](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L57) |
| 表单 | 出库单 | formData.outboundId | [DeliverySignoffForm.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L62) |
| 表单 | 客户名称 | formData.customerName | [DeliverySignoffForm.vue:100](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L100) |
| 表单 | 签收人 | formData.signoffUser | [DeliverySignoffForm.vue:105](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L105) |
| 表单 | 质保开始 | formData.warrantyStartDate | [DeliverySignoffForm.vue:110](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L110) |
| 表单 | 质保结束 | formData.warrantyEndDate | [DeliverySignoffForm.vue:115](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L115) |
| 表单 | 备注 | formData.remark | [DeliverySignoffForm.vue:145](../yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue#L145) |

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 项目 | queryParams.projectId | [index.vue:12](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L12) |
| 筛选 | 签收来源 | queryParams.signoffId | [index.vue:13](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L13) |
| 筛选 | 质保状态 | queryParams.warrantyStatus | [index.vue:14](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L14) |
| 筛选 | 售后状态 | queryParams.afterSaleStatus | [index.vue:15](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L15) |
| 表列/明细列 | 序号 | 由模板/子组件展示，未见静态prop绑定 | [index.vue:25](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L25) |
| 表列/明细列 | 项目名称 | projectName, projectId | [index.vue:26](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L26) |
| 表列/明细列 | 签收单号 | signoffNo, signoffId | [index.vue:27](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L27) |
| 表列/明细列 | 质保周期 | warrantyStartDate, warrantyEndDate | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L28) |
| 表列/明细列 | 质保状态 | warrantyStatus | [index.vue:29](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L29) |
| 表列/明细列 | 售后状态 | afterSaleStatus | [index.vue:30](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L30) |
| 表列/明细列 | 问题摘要 | problem | [index.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L31) |
| 表列/明细列 | 操作 | id | [index.vue:32](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L32) |
| 表单 | 签收来源 ID | formData.signoffId | [index.vue:57](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L57) |
| 表单 | 责任人 ID | actionForm.responsibleUserId | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L64) |
| 表单 | 问题/处理记录 | actionForm.content | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L64) |
| 表单 | 附件 | actionForm.attachmentRefs | [index.vue:64](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L64) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 详情卡 | 签收单号 | {{ formatBusinessName(detail.signoffNo, detail.signoffId) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 详情卡 | 版本 | V{{ detail.version }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 详情卡 | 质保开始 | {{ formatDate(detail.warrantyStartDate) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 详情卡 | 质保结束 | {{ formatDate(detail.warrantyEndDate) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 详情卡 | 责任人 | {{ formatBusinessName(detail.responsibleUserName, detail.responsibleUserId) }} | [index.vue:46](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L46) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:21](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L21) |
| 概览卡 | 至 | {{ formatDate(row.warrantyEndDate) }} | [index.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L28) |
| 概览卡 | 质保与售后详情 | {{ detail ? formatBusinessName(detail.signoffNo, detail.signoffId) : '正在加载' }} | [index.vue:40](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L40) |
| 概览卡 | 处理记录 | {{ detailHandlingRecords.length }} | [index.vue:44](../yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue#L44) |

此页另有动态标签/自定义字段循环，按当前配置展开；静态标签表不虚构其运行时字段值。

**PC：** [index.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 筛选 | 申请单号 | queryParams.applyNo | [index.vue:42](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L42) |
| 筛选 | 项目 | queryParams.projectId | [index.vue:45](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L45) |
| 筛选 | 申请人 | queryParams.applicantUserId | [index.vue:48](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L48) |
| 筛选 | 申请部门 | queryParams.applicantDeptId | [index.vue:51](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L51) |
| 筛选 | 费用类型 | queryParams.costType | [index.vue:54](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L54) |
| 筛选 | 审批状态 | queryParams.approvalStatus | [index.vue:57](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L57) |
| 筛选 | AI 风险 | queryParams.aiRiskLevel | [index.vue:62](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L62) |
| 表列/明细列 | 申请单号 | applyNo | [index.vue:93](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L93) |
| 表列/明细列 | 版本 | versionNo, latestFlag | [index.vue:94](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L94) |
| 表列/明细列 | 项目名称 | projectName | [index.vue:97](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L97) |
| 表列/明细列 | 费用类型 | costType | [index.vue:98](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L98) |
| 表列/明细列 | 金额（元） | amount | [index.vue:99](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L99) |
| 表列/明细列 | 发生日期 | occurDate | [index.vue:100](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L100) |
| 表列/明细列 | 审批状态 | approvalStatus | [index.vue:101](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L101) |
| 表列/明细列 | AI 风险 | aiRiskLevel | [index.vue:102](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L102) |
| 表列/明细列 | 操作 | id | [index.vue:103](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L103) |
| 表列/明细列 | 申请单号 | applyNo | [index.vue:225](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L225) |
| 表列/明细列 | 版本 | versionNo | [index.vue:225](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L225) |
| 表列/明细列 | 最新 | latestFlag | [index.vue:226](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L226) |
| 表列/明细列 | 审批状态 | approvalStatus | [index.vue:227](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L227) |
| 表列/明细列 | 金额 | amount | [index.vue:228](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L228) |
| 表列/明细列 | 创建时间 | createTime | [index.vue:229](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L229) |
| 详情卡 | 申请单号 | {{ detail.applyNo }} | [index.vue:135](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L135) |
| 详情卡 | 项目名称 | {{ formatBusinessName(detail.projectName, detail.projectId) }} | [index.vue:136](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L136) |
| 详情卡 | 计划审批单号 | {{ formatBusinessName(detail.planApprovalNo, detail.planApprovalId) }} | [index.vue:137](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L137) |
| 详情卡 | 费用类型 | {{ formatCostType(detail.costType) }} | [index.vue:137](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L137) |
| 详情卡 | 申请人 | {{ formatBusinessName(detail.applicantUserName, detail.applicantUserId) }} | [index.vue:138](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L138) |
| 详情卡 | 申请部门 | {{ formatBusinessName(detail.applicantDeptName, detail.applicantDeptId) }} | [index.vue:138](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L138) |
| 详情卡 | 发生日期 | {{ formatDisplayDate(detail.occurDate, detail.occurDate ? '日期异常' : '—') }} | [index.vue:139](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L139) |
| 详情卡 | 创建时间 | {{ formatDisplayDateTime(detail.createTime, detail.createTime ? '时间异常' : '—') }} | [index.vue:139](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L139) |
| 详情卡 | AI 风险 | {{ getRiskLabel(detail.aiRiskLevel) }} AI 评估 | [index.vue:140](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L140) |
| 概览卡 | 筛选结果 | {{ total }} | [index.vue:77](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L77) |
| 概览卡 | 费用申请详情 | {{ detail?.applyNo &#124;&#124; '正在加载' }} | [index.vue:123](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L123) |
| 概览卡 | 费用金额 | {{ formatAmount(detail.amount) }} | [index.vue:128](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L128) |
| 概览卡 | 审批状态 | {{ getStatusLabel(detail.approvalStatus) }} | [index.vue:129](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue#L129) |

**PC：** [CostApplyForm.vue](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 表单 | 申请单号 | formData.applyNo | [CostApplyForm.vue:28](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L28) |
| 表单 | 项目 | formData.projectId | [CostApplyForm.vue:31](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L31) |
| 表单 | 计划审批单 ID（可选） | formData.planApprovalId | [CostApplyForm.vue:34](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L34) |
| 表单 | 费用类型 | formData.costType | [CostApplyForm.vue:49](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L49) |
| 表单 | 费用金额 | formData.amount | [CostApplyForm.vue:52](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L52) |
| 表单 | 发生日期 | formData.occurDate | [CostApplyForm.vue:57](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L57) |
| 表单 | 费用说明 | formData.description | [CostApplyForm.vue:65](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L65) |
| 表单 | 自定义字段 | formData.customData, customFieldsValid | [CostApplyForm.vue:68](../yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue#L68) |

**H5：** [ContractListPage.vue](../mobile-h5/src/views/ContractListPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 合同编号 | form.contractNo | [ContractListPage.vue:34](../mobile-h5/src/views/ContractListPage.vue#L34) |
| H5表单 | 备注 | form.remark | [ContractListPage.vue:35](../mobile-h5/src/views/ContractListPage.vue#L35) |
| 附件 | 合同附件 | form.attachmentUrls | [ContractListPage.vue:40](../mobile-h5/src/views/ContractListPage.vue#L40) |
| H5表单 | 合同编号筛选 | filters.contractNo | [ContractListPage.vue:81](../mobile-h5/src/views/ContractListPage.vue#L81) |
| 附件 | 合同附件 | 由模板/子组件展示，未见静态prop绑定 | [ContractListPage.vue:126](../mobile-h5/src/views/ContractListPage.vue#L126) |
| 详情卡 | 关联订单 | {{ contract.projectIds?.length &#124;&#124; 0 }} 个 | [ContractListPage.vue:123](../mobile-h5/src/views/ContractListPage.vue#L123) |
| 详情卡 | 合同附件 | {{ contract.attachmentUrls?.length &#124;&#124; 0 }} 份 | [ContractListPage.vue:124](../mobile-h5/src/views/ContractListPage.vue#L124) |

**H5：** [ContractDetailPage.vue](../mobile-h5/src/views/ContractDetailPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| 附件 | 合同附件 | 由模板/子组件展示，未见静态prop绑定 | [ContractDetailPage.vue:56](../mobile-h5/src/views/ContractDetailPage.vue#L56) |
| H5表单 | 合同变更原因 | changeReason | [ContractDetailPage.vue:91](../mobile-h5/src/views/ContractDetailPage.vue#L91) |
| 共享选择表单 | 待归集项目/订单 | PH2-094：当前PC/uni-app为 bindProjectIds 数组，多选；旧H5历史为 bindProjectId | 当前移动实现：mobile-uni/src/pages/contracts/detail.vue；旧版本：[ContractDetailPage.vue:101](../mobile-h5/src/views/ContractDetailPage.vue#L101) |
| 详情卡 | 合同编号 | {{ contract.contractNo }} | [ContractDetailPage.vue:42](../mobile-h5/src/views/ContractDetailPage.vue#L42) |
| 详情卡 | 合同状态 | {{ statusText(contract.status) }} | [ContractDetailPage.vue:43](../mobile-h5/src/views/ContractDetailPage.vue#L43) |
| 详情卡 | 创建时间 | {{ displayContractTime(contract.createTime) }} | [ContractDetailPage.vue:44](../mobile-h5/src/views/ContractDetailPage.vue#L44) |
| 详情卡 | 更新时间 | {{ displayContractTime(contract.updateTime, '未提供') }} | [ContractDetailPage.vue:45](../mobile-h5/src/views/ContractDetailPage.vue#L45) |
| 详情卡 | 合同备注 | {{ contract.remark &#124;&#124; '未填写' }} | [ContractDetailPage.vue:46](../mobile-h5/src/views/ContractDetailPage.vue#L46) |

**H5：** [DeliverySignoffPage.vue](../mobile-h5/src/views/DeliverySignoffPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 签收单号 | form.signoffNo | [DeliverySignoffPage.vue:49](../mobile-h5/src/views/DeliverySignoffPage.vue#L49) |
| H5表单 | 签收人 | form.signoffUser | [DeliverySignoffPage.vue:50](../mobile-h5/src/views/DeliverySignoffPage.vue#L50) |
| H5表单 | 签收日期 | form.signoffDate | [DeliverySignoffPage.vue:51](../mobile-h5/src/views/DeliverySignoffPage.vue#L51) |
| H5表单 | 质保开始日期 | form.warrantyStartDate | [DeliverySignoffPage.vue:52](../mobile-h5/src/views/DeliverySignoffPage.vue#L52) |
| H5表单 | 质保结束日期 | form.warrantyEndDate | [DeliverySignoffPage.vue:53](../mobile-h5/src/views/DeliverySignoffPage.vue#L53) |
| 附件 | 附件 | form.attachmentUrls | [DeliverySignoffPage.vue:54](../mobile-h5/src/views/DeliverySignoffPage.vue#L54) |
| H5表单 | 备注 | form.remark | [DeliverySignoffPage.vue:66](../mobile-h5/src/views/DeliverySignoffPage.vue#L66) |
| 共享选择表单 | 项目 | filters.projectId | [DeliverySignoffPage.vue:119](../mobile-h5/src/views/DeliverySignoffPage.vue#L119) |
| H5表单 | 取消原因 | cancelReason | [DeliverySignoffPage.vue:195](../mobile-h5/src/views/DeliverySignoffPage.vue#L195) |
| 附件 | 附件 | attachmentUrls | [DeliverySignoffPage.vue:275](../mobile-h5/src/views/DeliverySignoffPage.vue#L275) |
| 详情卡 | 签收人 | {{ detail.signoffUser &#124;&#124; '-' }} | [DeliverySignoffPage.vue:254](../mobile-h5/src/views/DeliverySignoffPage.vue#L254) |
| 详情卡 | 状态 | {{ statusLabel(detail.status) }} | [DeliverySignoffPage.vue:255](../mobile-h5/src/views/DeliverySignoffPage.vue#L255) |
| 详情卡 | 出库单 | {{ detail.outboundNo &#124;&#124; '名称不可用' }} | [DeliverySignoffPage.vue:256](../mobile-h5/src/views/DeliverySignoffPage.vue#L256) |
| 详情卡 | 节点 | {{ record.actionName &#124;&#124; '节点未记录' }} | [DeliverySignoffPage.vue:265](../mobile-h5/src/views/DeliverySignoffPage.vue#L265) |
| 详情卡 | 当时状态 | {{ record.status ? statusLabel(record.status) : '未记录' }} | [DeliverySignoffPage.vue:266](../mobile-h5/src/views/DeliverySignoffPage.vue#L266) |
| 详情卡 | 操作人 | {{ record.operatorUserName &#124;&#124; '名称不可用' }} | [DeliverySignoffPage.vue:267](../mobile-h5/src/views/DeliverySignoffPage.vue#L267) |
| 详情卡 | 操作时间 | {{ displayDateTime(record.operateTime) }} | [DeliverySignoffPage.vue:268](../mobile-h5/src/views/DeliverySignoffPage.vue#L268) |
| 详情卡 | 意见 | {{ record.reason &#124;&#124; '未记录' }} | [DeliverySignoffPage.vue:269](../mobile-h5/src/views/DeliverySignoffPage.vue#L269) |
| 概览卡 | 出库单 | {{ sourceOutbound?.outboundNo &#124;&#124; detail?.outboundNo &#124;&#124; '名称不可用' }} | [DeliverySignoffPage.vue:38](../mobile-h5/src/views/DeliverySignoffPage.vue#L38) |
| 概览卡 | 客户 | {{ sourceOutbound?.customerName &#124;&#124; detail?.customerName &#124;&#124; '-' }} | [DeliverySignoffPage.vue:42](../mobile-h5/src/views/DeliverySignoffPage.vue#L42) |

**H5：** [CostApplyFormPage.vue](../mobile-h5/src/views/CostApplyFormPage.vue)

| 当前区域 | 已有字段标签 | 代码绑定／取值线索 | 源码位置 |
|---|---|---|---|
| H5表单 | 单据号 | form.applyNo | [CostApplyFormPage.vue:45](../mobile-h5/src/views/CostApplyFormPage.vue#L45) |
| 共享选择表单 | 项目 | form.projectId | [CostApplyFormPage.vue:55](../mobile-h5/src/views/CostApplyFormPage.vue#L55) |
| H5表单 | 费用类型 | form.costType | [CostApplyFormPage.vue:65](../mobile-h5/src/views/CostApplyFormPage.vue#L65) |
| H5表单 | 发生日期 | form.occurDate | [CostApplyFormPage.vue:75](../mobile-h5/src/views/CostApplyFormPage.vue#L75) |
| H5表单 | 金额（元） | form.amount | [CostApplyFormPage.vue:97](../mobile-h5/src/views/CostApplyFormPage.vue#L97) |
| H5表单 | 费用说明 | form.description | [CostApplyFormPage.vue:114](../mobile-h5/src/views/CostApplyFormPage.vue#L114) |
| 概览卡 | 本次申请金额 | {{ amountPreview }} | [CostApplyFormPage.vue:110](../mobile-h5/src/views/CostApplyFormPage.vue#L110) |


## 附录A：现有报表字段目录

这里列现有目录静态声明字段，二期去工时、客户关联和新成本分类的处理见第28组；不新增重复报表。

| 当前报表 | 当前声明字段（不含动态扩展） |
|---|---|
| 项目执行总览 | 项目编号、项目名称、项目状态、当前进度、计划完成日 |
| 逾期项目 | 项目编号、项目名称、项目状态、逾期天数、当前进度、计划完成日 |
| 工时统计 | 项目编号、项目名称、统计维度、部门、人员、工时、报工次数 |
| 工序生产统计 | 工序编码、工序名称、任务数、完工任务、报工次数、投入工时 |
| 返工质量分析 | 项目编号、项目名称、返工状态、返工次数、返工成本 |
| 项目利润分析 | 项目编号、项目名称、合同金额、已回款、成本金额、回款利润、回款利润率 |
| 领料分析 | 项目编号、项目名称、物料编码、物料名称、领料数量、领料金额、申请单数 |
| 费用分析 | 项目编号、项目名称、费用类型、费用金额、申请单数 |
| 成本结构 | 统计口径、成本类型、业务来源、成本金额、台账记录 |
| 库存预警 | 物料编码、物料名称、预警等级、预警原因、当前库存、可用库存、安全库存、库存缺口 |
| 回款趋势 | 回款日期、回款金额、回款笔数 |
| 客户回款分析 | 客户名称、回款日期、回款金额、回款笔数 |
| 月度经营快照 | 经营指标、指标值 |

来源：[reportCatalog.mjs](../yudao-ui/yudao-ui-admin-vue3/src/views/project/report/reportCatalog.mjs)。

## 附录B：PC/H5接口与路由核对入口

这些是当前存在的接口类型/路由入口，字段新增时需同步请求、响应及共享表单；不声称新业务接口已存在。H5同一业务有多个入口时必须同步，否则PC改了仍可能被旧H5输入绕过。

- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/base/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/base/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/technicalPrepare/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/technicalPrepare/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/processTemplate/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/processTemplate/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/processTask/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/processTask/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/dispatchHistory/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/dispatchHistory/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/workReport/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/workReport/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptanceApplication/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptanceApplication/index.ts`
- [acceptance.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptance.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptance.ts`
- [reworkRecord.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/reworkRecord.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/reworkRecord.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/planApproval/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/planApproval/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/materialRequisition/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/materialRequisition/index.ts`
- [inbound.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/material/inbound.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/material/inbound.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/material/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/material/index.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/costLedger/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/costLedger/index.ts`
- [order.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/order.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/order.ts`
- [issue.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/issue.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/issue.ts`
- [receipt.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/receipt.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/receipt.ts`
- [reconciliation.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/reconciliation.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/outsourcing/reconciliation.ts`
- [index.ts](../yudao-ui/yudao-ui-admin-vue3/src/api/project/report/index.ts)：`yudao-ui/yudao-ui-admin-vue3/src/api/project/report/index.ts`
- [mobileProjectBusiness.ts](../mobile-h5/src/api/mobileProjectBusiness.ts)：`mobile-h5/src/api/mobileProjectBusiness.ts`
- [mobileProcess.ts](../mobile-h5/src/api/mobileProcess.ts)：`mobile-h5/src/api/mobileProcess.ts`
- [mobileReport.ts](../mobile-h5/src/api/mobileReport.ts)：`mobile-h5/src/api/mobileReport.ts`
- [mobileAcceptance.ts](../mobile-h5/src/api/mobileAcceptance.ts)：`mobile-h5/src/api/mobileAcceptance.ts`
- [mobileRework.ts](../mobile-h5/src/api/mobileRework.ts)：`mobile-h5/src/api/mobileRework.ts`
- [mobilePlanApproval.ts](../mobile-h5/src/api/mobilePlanApproval.ts)：`mobile-h5/src/api/mobilePlanApproval.ts`
- [mobileWarehouse.ts](../mobile-h5/src/api/mobileWarehouse.ts)：`mobile-h5/src/api/mobileWarehouse.ts`
- [mobileMaterial.ts](../mobile-h5/src/api/mobileMaterial.ts)：`mobile-h5/src/api/mobileMaterial.ts`
- [mobileOutbound.ts](../mobile-h5/src/api/mobileOutbound.ts)：`mobile-h5/src/api/mobileOutbound.ts`
- [mobileOutsourcing.ts](../mobile-h5/src/api/mobileOutsourcing.ts)：`mobile-h5/src/api/mobileOutsourcing.ts`

已读接口的关键对应：ProjectBaseSaveReqVO仍是customerName，需要客户ID；ProjectProcessTaskVO已有计划日期但无目标数量/固定工费；ProjectPlanPurchaseItem.unitPrice现在必有值，需要区分申请未定价与采购节点正价格。

- [index.ts](../mobile-h5/src/router/index.ts)：`/`、`/login`、`/home`、`/features`、`/applications`、`/dashboard`、`/profile`、`/ai/insights`、`/processes`、`/processes/detail`、`/process-handover/reviews`、`/acceptance/batch`、`/acceptance/application/create`、`/acceptance/inbound`、`/contracts`、`/contracts/detail`、`/work-report/create`、`/work-reports`、`/applies`、`/apply/cost/create`、`/apply/material/create`、`/apply/outsourcing/create`、`/approval/tasks`、`/approval/detail`、`/reworks`。
- [projectBusinessRoutes.ts](../mobile-h5/src/router/projectBusinessRoutes.ts)：`/business/projects`、`/business/technical`、`/business/process-templates`、`/business/process-tasks`、`/business/dispatch`。
- [warehouseRoutes.ts](../mobile-h5/src/router/warehouseRoutes.ts)：`/warehouse/materials`、`/warehouse/inbounds`、`/warehouse/inbounds/new`、`/warehouse/inbounds/:id/edit`、`/warehouse/stock-ledger`。
- [applicationBusinessRoutes.ts](../mobile-h5/src/router/applicationBusinessRoutes.ts)：`/business/acceptance-applications`、`/business/acceptance-records`、`/business/acceptance-applications/process`。
- [fulfillmentRoutes.ts](../mobile-h5/src/router/fulfillmentRoutes.ts)：`/outbounds`、`/delivery-signoff`。
- [outsourcingRoutes.ts](../mobile-h5/src/router/outsourcingRoutes.ts)：`/outsourcing/vendors`、`/outsourcing/orders`、`/outsourcing/issues`、`/outsourcing/receipts`、`/outsourcing/reconciliations`。

## 附录C：统一交互、待确认与验收边界

### 统一规则

1. 日期控件分开：客户创建日期默认今天可手填；工费日期仅今天及以后；公司运营日期可自选；月费用月份；工序计划用具体日期。
2. 金额不混用：采购申请未知价不显示0；单价/数量尽量保持十进制字符串；仓库单价8位、计算多位先汇总，最终入账/对账四舍五入2位；既有采购输入两位及制造/五险分摊两位规则不变。
3. 表单阶段与只读：申请采购不填价、采购角色节点填价、后续只读；模板生成快照后数量/日期锁定；维修首批验收锁普通工费；公司手工与运费提交后不可改。
4. 行级关联：物料选择、仓库选择、项目/公司归属使用稳定ID，显示名称；切换上游清理不合法的下游值，不串项目/仓库。
5. 只读汇总：项目实际费用、人工分摊基数、库存数量、库存价值、运费分配额分别显示，避免同名“金额”造成误解。
6. 权限在页面和接口都校验；列表/详情受项目数据权限；客户财务不再拆独立授权；自动发起初验不扩大质检权限。
7. 上传、保存、审批、接口同步失败明确报错；重复点击不重复记工费/库存/初验/运费。空数据与加载失败不同；不以0金额掩盖错误。
8. 新增字段应同步列表/详情/导出实际需要的显示面，不机械地把全部详情字段塞进列表；本表“展示建议”可按现有布局实现。

### 保留红色待确认项

| 事项 | 影响页面 |
|---|---|
| D01已确认：实际开始起算、不跨月均摊；增派/改派未开始累积初始工费、已开始计操作当月 | 工序工费、增派/改派、月费、月报；规则确认不代表代码已完成 |
| D02已确认：返工逐月上报实际工费、不均摊 | 返工表单、实际工费明细、月费分摊；待代码实施 |
| D03已确认自建；D06最低11项字段、仅菜单权限、不做单仓授权及停用条件均已确认 | 仓库管理与所有选仓控件；API分支不实施，停用前服务端须校验库存与单据 |
| D04已确认原单关联、红蓝字/调整流程和字段、未领库存金额同步、单价8位/过程多位/先汇总四舍五入最终2位 | 入库、FIFO明细、调价表单/详情；旧采购节点2位输入规则不自动改变 |
| D05已确认：加工唯一、维修每批独立初验单 | 初验列表逐单展示、独立详情；已解除待确认 |
| <span style="color: #d32f2f;">报工旧辅助字段是否留作选填；核心只填数量已确定</span> | H5/PC报工表单；不可继续必填工作内容等 |
| 2026-10-22已确认：仅首次确认初始数量和单价并建立批次，之后禁止直接改库存 | 物料表单及初始库存确认；后续由出入库计算，页面与接口均防止直接改数 |
| 2026-10-22最新确认：仓内直接出入库为单仓单据，采购可按仓拆单且每条来源明细全量；领料独立逐行多仓、审批后按仓出库；入库数量冲销原单已有领用禁止，符合条件且审批通过才执行、拒绝不执行 | 仓库详情、采购/验收/成品出入库、独立领料及本仓领料出库展示、冲销申请/审批记录；价格红冲仍按独立成本调整流程处理 |
| <span style="color: #d32f2f;">uni-app方案与现有H5迁移已确认；主体、域名、发布及新增平台能力待明确</span> | PH2-057～073负责迁移与双端验收，不能把H5存在等同小程序已经完成 |

新增发现仅为本轮页面核对说明，不修改需求源文档、任务清单或代码，也不自动变成开发任务。

### 建议按页面手工核对

- 客户：名称重名失败、日期回显、项目改挂前后历史统计、详情财务同权限。
- 模板/报工：目标10，报3是30%，再7是100%仍需点完成；模板修改不覆盖任务；完成后不能更正。
- 维修/验收：新增即开始；工费100+200累计300；首批只验10件也锁普通工费；返工有独立工费日期。
- 采购/仓库：申请无价、节点正价；A仓20×1.5和30×3领30显示两批60；缺货拒绝；改第二批4后显示70且数量不变。
- 外协：发5好3坏2全返回，实仓不变，服务费按3计。
- 月费：10000按基数4000/8000得3333.33/6666.67；等基数尾差按规则调整，修改仅最新有效值。
- 公司/运费：公司采购不计、实际公司领用才计；运费100分40/60通过，40/50拒绝；手工公司费用和运费不能修改。

本轮仅静态源码与文档校验，没有运行页面或业务测试；以上均为待执行的页面验收，不是通过记录。

## 附录D：需求 → 任务 → 页面 → 字段规则覆盖矩阵

### D.1 按需求模块核对

所有已确认业务模块均有页面落点。一个字段规则ID可以覆盖同来源的一组字段；当前源码基线已逐条列出实际标签。新增业务字段和页面只读汇总均包含，不以“后端已有字段”代替前端呈现。

| 需求模块 | 页面落点 | 字段规则范围 |
|---|---|---|
| [§1 客户管理](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面01](#page-01)、[页面02](#page-02)、[页面28](#page-28) | UI01-001～UI01-009；UI02-001～UI02-011；UI28-001～UI28-009 |
| [§2 项目管理](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面02](#page-02)、[页面03](#page-03)、[页面29](#page-29) | UI02-001～UI02-011；UI03-001～UI03-006；UI29-001～UI29-003 |
| [§3 技术准备](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面04](#page-04)、[页面10](#page-10)、[页面26](#page-26) | UI04-001～UI04-007；UI10-001～UI10-005；UI26-001～UI26-004 |
| [§4 工序模板](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面05](#page-05)、[页面06](#page-06) | UI05-001～UI05-007；UI06-001～UI06-010 |
| [§5 报工与改派](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面02](#page-02)、[页面03](#page-03)、[页面06](#page-06)、[页面07](#page-07)、[页面08](#page-08)、[页面27](#page-27)、[页面28](#page-28) | UI02-001～UI02-011；UI03-001～UI03-006；UI06-001～UI06-010；UI07-001～UI07-004；UI08-001～UI08-008；UI27-001～UI27-006；UI28-001～UI28-009 |
| [§6 质量验收与返工](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面03](#page-03)、[页面06](#page-06)、[页面09](#page-09)、[页面10](#page-10)、[页面11](#page-11)、[页面27](#page-27) | UI03-001～UI03-006；UI06-001～UI06-010；UI09-001～UI09-007；UI10-001～UI10-005；UI11-001～UI11-007；UI27-001～UI27-006 |
| [§7 采购](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面12](#page-12)、[页面13](#page-13)、[页面17](#page-17) | UI12-001～UI12-009；UI13-001～UI13-007；UI17-001～UI17-007 |
| [§8 仓库](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面14](#page-14)、[页面15](#page-15)、[页面16](#page-16)、[页面17](#page-17)、[页面18](#page-18)、[页面19](#page-19)、[页面20](#page-20)、[页面26](#page-26)、[页面27](#page-27) | UI14-001～UI14-008；UI15-001～UI15-008；UI16-001～UI16-008；UI17-001～UI17-007；UI18-001～UI18-010；UI19-001～UI19-006；UI20-001～UI20-009；UI26-001～UI26-004；UI27-001～UI27-006 |
| [§9 外协](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面21](#page-21)、[页面22](#page-22)、[页面27](#page-27) | UI21-001～UI21-005；UI22-001～UI22-008；UI27-001～UI27-006 |
| [§10 财务月度费用](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面11](#page-11)、[页面23](#page-23)、[页面27](#page-27)、[页面28](#page-28) | UI11-001～UI11-007；UI23-001～UI23-010；UI27-001～UI27-006；UI28-001～UI28-009 |
| [§11 公司成本](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面18](#page-18)、[页面24](#page-24)、[页面27](#page-27) | UI18-001～UI18-010；UI24-001～UI24-008；UI27-001～UI27-006 |
| [§12 运费](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面25](#page-25)、[页面27](#page-27) | UI25-001～UI25-009；UI27-001～UI27-006 |
| [§13 审批/成本统一规则](superpowers/specs/2026-09-17-new-requirements-assessment.md) | [页面28](#page-28)、[页面29](#page-29) | UI28-001～UI28-009；UI29-001～UI29-003 |

### D.2 按56个二期任务逐项核对

“有落点”只说明字段文档已覆盖，不表示任务已开发或业务已通过；涉及D01～D06的计算/结构仍按红色事项确认。基础、脚本、权限、验收、发布包没有独立业务表单，必须验收其影响页面，不能为了凑页数虚构页面。

| 二期任务 | 对应页面 | 必须核对的字段/界面结果 | 覆盖类型 |
|---|---|---|---|
| [PH2-001](PHASE2_DEVELOPMENT_TASKS.md#ph2-001) 成本来源、有效金额与操作记录分开建模 | [页面02](#page-02)、[页面03](#page-03)、[页面06](#page-06)、[页面11](#page-11)、[页面18](#page-18)、[页面20](#page-20)、[页面23](#page-23)、[页面24](#page-24)、[页面25](#page-25)、[页面27](#page-27) | 实际人工金额、分摊基数、成本来源、有效金额和修订记录分别显示 | 字段/交互已映射 |
| [PH2-002](PHASE2_DEVELOPMENT_TASKS.md#ph2-002) 分模块数据库变更与菜单权限脚本 | 页面01～29（全部页面组） | 本文件所有新增字段的存取、菜单/按钮权限；无独立SQL页面 | 影响全页，无独立业务表单 |
| [PH2-003](PHASE2_DEVELOPMENT_TASKS.md#ph2-003) 修订后的成本与利润刷新入口 | [页面01](#page-01)、[页面02](#page-02)、[页面20](#page-20)、[页面23](#page-23)、[页面24](#page-24)、[页面25](#page-25)、[页面27](#page-27)、[页面28](#page-28)、[页面29](#page-29) | 项目/客户成本利润、历史金额更新、公司成本独立 | 字段/交互已映射 |
| [PH2-004](PHASE2_DEVELOPMENT_TASKS.md#ph2-004) 客户档案与唯一名称接口 | [页面01](#page-01) | 客户名称唯一、手填创建日期、客户ID内部关联 | 字段/交互已映射 |
| [PH2-005](PHASE2_DEVELOPMENT_TASKS.md#ph2-005) 客户列表、新增编辑及详情页面 | [页面01](#page-01) | 列表两档案字段、详情项目及成本利润 | 字段/交互已映射 |
| [PH2-006](PHASE2_DEVELOPMENT_TASKS.md#ph2-006) 项目关联客户及客户改挂 | [页面02](#page-02) | 项目必选客户、改挂、当前名称回显 | 字段/交互已映射 |
| [PH2-007](PHASE2_DEVELOPMENT_TASKS.md#ph2-007) 客户项目、成本、利润的统一聚合 | [页面01](#page-01)、[页面28](#page-28) | 项目数/订单数、成本、利润及客户趋势 | 字段/交互已映射 |
| [PH2-008](PHASE2_DEVELOPMENT_TASKS.md#ph2-008) 维修项目直接开始且不生成工序 | [页面02](#page-02) | 维修直接开始状态、无加工生成入口 | 字段/交互已映射 |
| [PH2-009](PHASE2_DEVELOPMENT_TASKS.md#ph2-009) 维修普通工费记录与累计接口 | [页面03](#page-03) | 维修金额、费用日期、记录人/时间与累计 | 字段/交互已映射 |
| [PH2-010](PHASE2_DEVELOPMENT_TASKS.md#ph2-010) 维修项目工费页面及锁定提示 | [页面03](#page-03) | 维修工费列表、新增表单、锁定提示 | 字段/交互已映射 |
| [PH2-011](PHASE2_DEVELOPMENT_TASKS.md#ph2-011) 技术准备项目回显与维修解耦 | [页面04](#page-04) | 技术准备五项项目回显及已有字段 | 字段/交互已映射 |
| [PH2-012](PHASE2_DEVELOPMENT_TASKS.md#ph2-012) 质检及发货读取最新技术附件 | [页面04](#page-04)、[页面10](#page-10)、[页面26](#page-26) | 质检和发货读取最新项目技术附件 | 字段/交互已映射 |
| [PH2-013](PHASE2_DEVELOPMENT_TASKS.md#ph2-013) 模板增加工费、数量及计划日期 | [页面05](#page-05) | 模板每行工费、目标数量、开始/结束日期，原字段保留 | 字段/交互已映射 |
| [PH2-014](PHASE2_DEVELOPMENT_TASKS.md#ph2-014) 生成工序时快照与项目数量冻结 | [页面06](#page-06) | 生成表单项目/模板、任务只读快照、项目数量锁定 | 字段/交互已映射 |
| [PH2-015](PHASE2_DEVELOPMENT_TASKS.md#ph2-015) 管理端工期、逾期标志及逾期天数 | [页面06](#page-06) | 已存在计划日期、新增逾期标志/天数，完成仍显示 | 字段/交互已映射 |
| [PH2-016](PHASE2_DEVELOPMENT_TASKS.md#ph2-016) 报工改为数量驱动进度 | [页面08](#page-08) | 产品数量必填、服务端进度、工时移除 | 字段/交互已映射 |
| [PH2-017](PHASE2_DEVELOPMENT_TASKS.md#ph2-017) H5报工与PC记录去工时化 | [页面08](#page-08) | PC/H5数量/进度输入展示同步 | 字段/交互已映射 |
| [PH2-018](PHASE2_DEVELOPMENT_TASKS.md#ph2-018) 改派追加工费、日期与新负责人归属 | [页面06](#page-06)、[页面07](#page-07) | 改派部门人员、追加工费、日期、历史费用归属 | 字段/交互已映射 |
| [PH2-019](PHASE2_DEVELOPMENT_TASKS.md#ph2-019) 工序实际工费只入账一次 | [页面06](#page-06)、[页面27](#page-27) | 初始/追加/实际总费区分，月份待定不伪造 | 字段/交互已映射 |
| [PH2-020](PHASE2_DEVELOPMENT_TASKS.md#ph2-020) 加工唯一初验与维修每批独立单据约束 | [页面09](#page-09)、[页面10](#page-10) | 加工唯一初验号、维修每批独立单号及结果、复验来源 | 字段/交互已映射 |
| [PH2-021](PHASE2_DEVELOPMENT_TASKS.md#ph2-021) 末道完成自动发起加工初验 | [页面06](#page-06)、[页面09](#page-09)、[页面10](#page-10) | 加工初验全量只读、末道来源、失败提示 | 字段/交互已映射 |
| [PH2-022](PHASE2_DEVELOPMENT_TASKS.md#ph2-022) 维修首次分批验收锁全部普通工费 | [页面03](#page-03)、[页面09](#page-09)、[页面10](#page-10) | 维修首批提交、全项目普通工费锁定 | 字段/交互已映射 |
| [PH2-023](PHASE2_DEVELOPMENT_TASKS.md#ph2-023) 返工费归人工、费用日期及授权更正 | [页面11](#page-11)、[页面27](#page-27) | 返工金额分类、工费日期及授权更正历史 | 字段/交互已映射 |
| [PH2-024](PHASE2_DEVELOPMENT_TASKS.md#ph2-024) 跨月返工表单与月度基数接入 | [页面11](#page-11) | 逐月实际工费、不均摊、上报即入成本；完成后只更正已有明细 | 字段/交互已映射 |
| [PH2-025](PHASE2_DEVELOPMENT_TASKS.md#ph2-025) 采购明细支持项目或公司标识 | [页面12](#page-12) | 项目/公司分组归属和物料明细 | 字段/交互已映射 |
| [PH2-026](PHASE2_DEVELOPMENT_TASKS.md#ph2-026) 申请阶段禁止填价 | [页面12](#page-12) | 申请阶段无价格与待定价状态 | 字段/交互已映射 |
| [PH2-027](PHASE2_DEVELOPMENT_TASKS.md#ph2-027) 采购节点及采购角色前置门禁 | [页面12](#page-12)、[页面13](#page-13) | 采购节点/人员缺失提示，非采购角色无定价按钮 | 字段/交互已映射 |
| [PH2-028](PHASE2_DEVELOPMENT_TASKS.md#ph2-028) 采购节点必填正单价并刷新后续金额 | [页面13](#page-13) | 每行正单价、行金额、总额、缺价行提示 | 字段/交互已映射 |
| [PH2-029](PHASE2_DEVELOPMENT_TASKS.md#ph2-029) 采购价格传到入库并保持采购不计成本 | [页面17](#page-17) | 来源采购、归属、单价回显、不计成本；按仓拆单、每条来源行一次全量入库 | 字段/交互已映射 |
| [PH2-030](PHASE2_DEVELOPMENT_TASKS.md#ph2-030) 真实仓库关联、仓内办单与领料逐行选仓 | [页面14](#page-14)、[页面15](#page-15)、[页面16](#page-16)、[页面17](#page-17)、[页面18](#page-18)、[页面26](#page-26) | 仓内直接入出库固定本仓，领料独立逐行多仓，明细保存真实仓库 | 字段/交互已映射 |
| [PH2-031](PHASE2_DEVELOPMENT_TASKS.md#ph2-031) 采购批次到领料分摊明细的追溯关系 | [页面15](#page-15)、[页面16](#page-16)、[页面17](#page-17)、[页面18](#page-18)、[页面19](#page-19) | 采购行→入库批次→领料批次消耗字段；首次库存另保留初始批次来源 | 字段/交互已映射 |
| [PH2-032](PHASE2_DEVELOPMENT_TASKS.md#ph2-032) 领料审批通过即扣库存、按仓出库并计入归属成本 | [页面14](#page-14)、[页面18](#page-18) | 审批后领料金额、选仓库存、公司/项目归属；本仓领料出库单与原申请、原行及流水追溯，不重复过账 | 字段/交互已映射 |
| [PH2-033](PHASE2_DEVELOPMENT_TASKS.md#ph2-033) 库存、入库明细及领料批次成本展示 | [页面15](#page-15)、[页面18](#page-18)、[页面19](#page-19) | 分仓库存、批次入库单价及领料计算明细 | 字段/交互已映射 |
| [PH2-034](PHASE2_DEVELOPMENT_TASKS.md#ph2-034) 红冲保留原单并追溯重算成本 | [页面19](#page-19)、[页面20](#page-20) | 红冲原价/有效价、历史受影响单据、成本差额 | 字段/交互已映射 |
| [PH2-035](PHASE2_DEVELOPMENT_TASKS.md#ph2-035) 自建：仓库档案、权限及真实仓余额 | [页面14](#page-14)、[页面15](#page-15)、[页面16](#page-16) | 自建仓库基础资料及最低11项字段、首次数量/单价确认、初始批次、后续库存只读、菜单权限及停用条件已确认 | 字段/交互已映射 |
| [PH2-036](PHASE2_DEVELOPMENT_TASKS.md#ph2-036) 自建：批次FIFO与并发库存扣减 | [页面15](#page-15)、[页面16](#page-16)、[页面18](#page-18)、[页面19](#page-19) | 选仓FIFO分配数量/价格、小计与缺货错误；入库数量冲销申请、审批结果及库存变化 | 字段/交互已映射 |
| [PH2-037](PHASE2_DEVELOPMENT_TASKS.md#ph2-037) API：接口接入、凭据与资料映射 | [页面14](#page-14)、[页面15](#page-15)、[页面20](#page-20) | API仓库物料单据映射，只管理人员看技术映射 | 字段/交互已映射 |
| [PH2-038](PHASE2_DEVELOPMENT_TASKS.md#ph2-038) API：本系统出入库、领料审批及红冲联动 | [页面16](#page-16)、[页面17](#page-17)、[页面18](#page-18)、[页面19](#page-19)、[页面20](#page-20) | 本系统出入库/调价动作、对方单据和结果失败提示 | 字段/交互已映射 |
| [PH2-039](PHASE2_DEVELOPMENT_TASKS.md#ph2-039) 外协发出与返回移除真实库存副作用 | [页面21](#page-21) | 虚拟发出量、取消真实仓库字段依赖 | 字段/交互已映射 |
| [PH2-040](PHASE2_DEVELOPMENT_TASKS.md#ph2-040) 按修好数量对账且不产生损耗成本 | [页面22](#page-22) | 修好/未修好返回量、服务费、移除损耗实仓区 | 字段/交互已映射 |
| [PH2-041](PHASE2_DEVELOPMENT_TASKS.md#ph2-041) 月度费用录入、确认及多笔管理 | [页面23](#page-23) | 月份/类型/总额、多笔记录与授权确认 | 字段/交互已映射 |
| [PH2-042](PHASE2_DEVELOPMENT_TASKS.md#ph2-042) 两类月费比例公式、舍入及尾差 | [页面23](#page-23) | 基数/比例/分摊金额/尾差项目及合计 | 字段/交互已映射 |
| [PH2-043](PHASE2_DEVELOPMENT_TASKS.md#ph2-043) 加工、维修、返工的月度人工基数查询 | [页面23](#page-23)、[页面28](#page-28) | 各月有效实际人工基数，D01/D02已确认 | 字段/交互已映射 |
| [PH2-044](PHASE2_DEVELOPMENT_TASKS.md#ph2-044) 月费入账、修改实时重算与历史追溯 | [页面23](#page-23)、[页面27](#page-27) | 最新有效分摊、旧记录、无项目转公司 | 字段/交互已映射 |
| [PH2-045](PHASE2_DEVELOPMENT_TASKS.md#ph2-045) 月费分摊详情及财务核对展示 | [页面23](#page-23) | 月费列表、表单、分摊详情、历史 | 字段/交互已映射 |
| [PH2-046](PHASE2_DEVELOPMENT_TASKS.md#ph2-046) 公司成本独立归属及来源接口 | [页面24](#page-24) | 公司来源类型及独立汇总 | 字段/交互已映射 |
| [PH2-047](PHASE2_DEVELOPMENT_TASKS.md#ph2-047) 公司运营费用不可变表单及列表 | [页面24](#page-24) | 日期/自填类型/金额/用途/备注，提交不可改 | 字段/交互已映射 |
| [PH2-048](PHASE2_DEVELOPMENT_TASKS.md#ph2-048) 公司领料与无分摊项目月费归集 | [页面18](#page-18)、[页面24](#page-24)、[页面27](#page-27) | 公司领料/无项目月费来源链接及有效金额 | 字段/交互已映射 |
| [PH2-049](PHASE2_DEVELOPMENT_TASKS.md#ph2-049) 多项目手工分配与直接成本接口 | [页面25](#page-25)、[页面27](#page-27) | 运费时间/方向/总额/项目金额/附件 | 字段/交互已映射 |
| [PH2-050](PHASE2_DEVELOPMENT_TASKS.md#ph2-050) 运费表单、项目分配及详情 | [页面25](#page-25) | 运费列表表单详情、分配差额、提交后只读 | 字段/交互已映射 |
| [PH2-051](PHASE2_DEVELOPMENT_TASKS.md#ph2-051) 工时及产能报表统一为数量与进度 | [页面02](#page-02)、[页面08](#page-08)、[页面28](#page-28) | 工时/产能表数量与进度，查询导出一致 | 字段/交互已映射 |
| [PH2-052](PHASE2_DEVELOPMENT_TASKS.md#ph2-052) 新成本分类进入项目、客户及财务查询 | [页面02](#page-02)、[页面27](#page-27)、[页面28](#page-28) | 新费用分类及客户/项目/公司查询来源 | 字段/交互已映射 |
| [PH2-053](PHASE2_DEVELOPMENT_TASKS.md#ph2-053) 角色权限、项目数据范围与审计贯穿核对 | 页面01～29（全部页面组） | 每页字段读写、按钮、后端拒绝、项目数据范围 | 影响全页，无独立业务表单 |
| [PH2-054](PHASE2_DEVELOPMENT_TASKS.md#ph2-054) 加工及维修完整业务手工验收包 | [页面02](#page-02)、[页面03](#page-03)、[页面04](#page-04)、[页面05](#page-05)、[页面06](#page-06)、[页面07](#page-07)、[页面08](#page-08)、[页面09](#page-09)、[页面10](#page-10)、[页面11](#page-11)、[页面26](#page-26) | 业务流程各页字段、状态与错误提示手验 | 跨页验收 |
| [PH2-055](PHASE2_DEVELOPMENT_TASKS.md#ph2-055) 财务、仓库与客户金额对账手工验收包 | [页面01](#page-01)、[页面12](#page-12)、[页面13](#page-13)、[页面14](#page-14)、[页面15](#page-15)、[页面16](#page-16)、[页面17](#page-17)、[页面18](#page-18)、[页面19](#page-19)、[页面20](#page-20)、[页面21](#page-21)、[页面22](#page-22)、[页面23](#page-23)、[页面24](#page-24)、[页面25](#page-25)、[页面27](#page-27)、[页面28](#page-28) | 金额/数量/精度/尾差/调价三方核对 | 跨页验收 |
| [PH2-056](PHASE2_DEVELOPMENT_TASKS.md#ph2-056) 二期增量发布说明与交付边界 | 页面01～29（全部页面组） | 所选仓库方案与本表字段发布核对，不新增发布业务页 | 影响全页，无独立业务表单 |

### D.3 开发与验收时防漏字段的逐页门槛

- 每个UI字段规则核对“表单输入或系统回显→请求字段→响应字段→列表/详情呈现”；表单新增不能只改Vue而缺请求类型，后端新增不能仅返回但页面不展示。
- 每个业务同时核对PC、H5现有入口、共享组件、详情卡、动态字段配置、报表/导出；字段名称变更不能只改一个入口。
- 每个需要录入的字段核对初始值、编辑回显、必填、清空、只读阶段、错误反馈；每个只读金额核对来源、精度、合计和最新有效版本。
- 未确定的新字段保持红色和阻塞说明，不能以隐藏字段或固定默认值冒充已覆盖；也不把未确认的建议字段强制变成必填。
- 当前静态覆盖矩阵不替代运行验收。实施后逐项标记实际证据，任一已确认字段未存取或未呈现即不应验收通过。


## 附录E：uni-app迁移、字段覆盖与视觉交互

用户已确认直接采用uni-app迁移现有H5。原UI01～UI29业务规则继续有效，不能因换框架删减字段、放松权限或恢复二期取消入口。规划H5与微信小程序两端验收；二期PC新增管理功能全部增加对应移动入口；字段、权限及可执行动作一致。

[移动端迁移规划](superpowers/plans/2026-09-22-uniapp-migration.md)列出当前78个Vue页面/组件文件的绑定索引及业务分组，该索引为静态辅助，不替代本表的列表/详情展示字段、自定义字段和动态模式核对。

| 新任务 | 本字段清单对应范围 |
|---|---|
| PH2-057 | 全部移动字段；四类视觉样板及交互状态，不删字段换取简洁 |
| PH2-058 | 通用登录、请求、上传/预览、选择器、自定义字段、中文错误与权限 |
| PH2-059 | 页面29既有工作台/登录/合同/个人功能 |
| PH2-060 | 页面02～07项目、技术准备、模板与管理工序 |
| PH2-061 | 页面06～08工序、改派、数量报工及交接 |
| PH2-062 | 页面12/13/18及29申请/采购/审批/领料 |
| PH2-063 | 页面09～11初验、质检和返工；维修每批独立初验单 |
| PH2-064 | 页面14～20所选仓库方案完整管理功能及二期字段 |
| PH2-065 | 页面21/22外协虚拟收发及对账 |
| PH2-066 | 页面26成品出库/发货/签收/最新技术附件 |
| PH2-067 | 页面27～29现有移动驾驶舱、报表、AI展示 |
| PH2-068 | 全部迁移字段及交互双端逐项验收 |

每页填写“旧字段/操作、UI规则编号、业务任务、新页面/请求字段、H5证据、小程序证据”。没有直接v-model的只读详情、状态、按钮同样核对；共享申请组件按cost/material/plan分别验证。被需求移除或暂挂项应注明原因，不能静默遗漏。

视觉验收必须使用同数据新旧对照，动效验收包含实际录屏；具体组件、间距、字阶、动画时长为设计样板提案，需用户评审，不能把本轮文档当作视觉已通过。

### PC新增功能同步小程序的补充映射

| 任务 | 字段对照 |
|---|---|
| PH2-069 | UI01客户档案、项目及财务详情 |
| PH2-070 | UI02/03维修项目普通工费及锁定 |
| PH2-071 | UI23月度费用、分摊及操作记录 |
| PH2-072 | UI24公司成本表单、列表、详情与来源 |
| PH2-073 | UI25运费、多项目分配及附件 |

PH2-064覆盖UI14～20所选仓库方案完整管理入口。PH2-068安排在PH2-073之后，核对PC全部二期功能到小程序的字段/操作/权限矩阵；不能以旧H5没有页面为由遗漏。



2026-11-04 PH2-087：采购节点定价PC及uni-app H5/小程序单价统一最多8位正数；行金额展示四舍五入2位，整单按原始精度相加后四舍五入2位，不能累加已舍入的行金额。超8位拒绝而非截断。采购入库保留八位来源单价及高精度计算金额。


### 2026-11-09｜PH2-052 费用报表项目筛选

项目费用分析、项目支出分类增加可搜索项目选择；PC与uni H5/小程序共用业务口径。projectId独立于汇总结果字段传递，在原权限内成本事实汇总前过滤；分类/来源/合计及导出保持一致。清空为全部可见项目，切换报表清空选择；PC仍支持月份区间。公司成本独立统计，不随项目筛选计入项目。


### 2026-11-09｜PH2-052 驾驶舱公司成本

PC驾驶舱核心指标下方独立显示公司成本合计、有效记录、全部支出分类和公司成本账本入口；保留顶部八张指标卡及原图表布局。宽屏横向、窄屏换行，uni compact同步两列分类。沿用公司成本查看权限，未授权不展示；公司金额不并入项目成本或项目利润。


### 2026-11-09 移动列表详情独立页面（PH2-079）

- H5/小程序验收、外协（供应商、订单、发出、返回、对账）、项目档案、技术准备、工序模板、管理工序、调度记录的详情独立打开；返回保留列表筛选、分页。客户所属项目、成本台账来源也直达新详情。
- 验收详情包含验收类型、申请/验收日期及原详情字段/附件；提交历史草稿、处理验收按原权限和状态展示在详情。外协详情保留列表上下文中的应付/服务费、创建时间。
- 编辑表单、操作确认、报表切换保持原行为；本次只调整详情导航，不改变业务计算、接口和数据库。


### 2026-11-09 二级页组件与排版（PH2-079）

用户确认统一使用 uni-ui，同时支持 H5 和微信小程序，禁止拆成两套页面。公共选择面板采用库弹层、搜索及列表，日期采用库日历，箭头统一图标；保留原编号值（含Long ID）、空选项、禁用/只读、日期范围与清空事件。月份保持 YYYY-MM 格式。二级页采用中性浅灰画布、白色摘要卡、无衬线标题及分行字段；公司成本筛选独立类名，日期两列、来源一整行、操作两列。报表日期与高级条件间留出间距，语言固定简体中文。本次不改变接口、权限或金额口径。


### 2026-11-09 单号层级与验收当前进度（PH2-079、PH2-093）

- 移动申请/审批单号为主标题，项目、归属、类型为辅助；验收/外协单号同样突出，长单号可换行。最新用户要求覆盖旧弱化长编号规则。
- 验收申请PC/uni列表、详情保留status/result，状态明确标“原申请状态”（移动列表“原状态”）。新增currentProgress.inboundStatus/qualifiedQty/inboundQty/reworkStatus，本轮合格品显示已入库/合格数量及状态，关联返工显示当前返工记录状态。复验的来源返工不当作本轮新返工。
- 统计为本轮口径，非整项目或整条跨轮汇总；草稿入库不计，已确认红冲扣减。历史检验结果不改变；缺数据/字段显示暂不可用，不能默认已完成。H5/微信共用组件。

### 2026-11-20 项目利润与回款关闭（PH2-098）

- PC、H5 和微信小程序的常规项目、客户与驾驶舱查询以项目金额减有效项目总成本计算利润。毛利率按项目金额计算，项目金额为零时显示「—」，驾驶舱整体毛利率按利润合计除以项目金额合计。
- 常规经营界面移除回款入口、字段、趋势和导出。月度经营保留原订单截止口径与自然月成本，历史回款和审计数据保留。AI 的回款趋势分析停用，其余 AI 沿原流程。

### 2026-11-20 外协对账最终总额与收货追溯（PH2-099）

- PC、H5 和微信小程序新建对账时先选项目，再选本项目订单。按现有权限展示订单和收货基础信息、修好及未修好返回数量。确认后详情读取本次结算时冻结的收货快照，冲销后仍可追溯。
- 新单录入最终含税应付总额，允许明确填写零元，调整原因不必填。备注沿原规则。确认按最终总额计入项目成本，冲销按原入账金额回转。已有草稿继续使用差额及其调整原因，历史确认单保持原账。
