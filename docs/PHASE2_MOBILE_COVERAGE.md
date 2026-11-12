# PH2-068 移动端覆盖矩阵（2026-10-30）

本轮只维护mobile-uni的H5和微信小程序。依据字段清单UI01～29及对应PC/旧H5源码索引；旧mobile-h5仅作历史参照，不部署、不改写。064/066排除。以下为源码字段/入口映射；静态有落点不等于每个字段已完成实际写入或真机验收。

## 页面组、模式及接口落点

| UI组 | 页面/动态模式 | 新源码（mobile-uni/src/pages/） | 请求API（src/api/） | 任务 | 重点字段及动作 |
|---|---|---|---|---|---|
| UI01 | 客户：列表/新增/编辑/详情 | customers | customers.ts | PH2-069 | 客户名称、创建日期、项目/财务聚合、重名失败 |
| UI02 | 项目：list/form/detail | projects | projectProcess.ts | PH2-060、074 | 客户ID、维修/制作、数量锁、回厂选填/清空、财务合计 |
| UI03 | 维修工费：列表/表单/详情 | repair-labor | projectProcess.ts | PH2-070 | 正金额、今天及以后、累计、首批锁费、记录及只读 |
| UI04 | 技术准备：列表/新建/编辑/确认/详情 | technical | projectProcess.ts | PH2-060 | 维修解耦、图纸/附件、技术/安全要求、自定义字段 |
| UI05 | 模板：list/form/detail | process-templates | projectProcess.ts | PH2-060 | 每行数量、工费、具体计划日期、部门人员、顺序及权重 |
| UI06 | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 | process-tasks,my-processes | projectProcess.ts,production.ts | PH2-060、061 | 工序快照、初始/追加工费、实际数量/进度、日期锁/逾期 |
| UI07 | 调度历史：list/detail | dispatch-history | projectProcess.ts | PH2-060 | 原/新部门人员、追加费、费用日期/月、前后快照、只读 |
| UI08 | 报工：列表/数量表单 | work-reports | production.ts | PH2-061 | 数量而非工时/手输进度、选填补充区、完成后不可更正 |
| UI09 | 验收申请：application/form | acceptances | quality.ts | PH2-063 | 加工唯一初验、维修独立批次、容量/来源、复验关联、附件 |
| UI10 | 验收记录：record/process | acceptances | quality.ts | PH2-063 | 合格/不合格数量、问题整改、整单返修、最新技术附件 |
| UI11 | 返工：列表/完成/逐月工费/更正/复验 | reworks | quality.ts | PH2-063 | 上报即入账、日期/月份、完成后仅更正、作废只读 |
| UI12 | 申请中心：cost/material/plan/purchase分别展开 | applications | applications.ts | PH2-062 | 采购行项目/公司、物料/数量、申请禁价、计划与采购独立 |
| UI13 | 审批：todo/done/detail/采购定价 | approvals | applications.ts | PH2-062 | UUID任务标识、实际办理权、正价、采购明细、通过/拒绝 |
| UI14 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI15 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI16 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI17 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI18 | 独立领料：material form/detail及出库事实 | applications | applications.ts,warehouse.ts,materialRequisitionOutbound.ts | PH2-062 | 项目/公司、逐行仓料、实际库存、取消计划、已出库只读、来源/价格历史 |
| UI19 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI20 | PH2-064本轮排除 | 本轮排除 | — | PH2-064 | 完整仓库管理不迁移；独立领料行及出库/价格历史按UI18保留 |
| UI21 | 外协：vendor/order/issue分别展开 | outsourcing | outsourcing.ts | PH2-065 | 项目产品、供应商、订单/虚拟发出数量、附件/自定义字段 |
| UI22 | 外协：receipt/reconciliation分别展开 | outsourcing | outsourcing.ts | PH2-065 | 修好/未修返回、损耗不重复计费、服务单价/修好数量/金额 |
| UI23 | 月费：list/form/detail/history | monthly-expense | monthlyExpense.ts | PH2-071 | 月份/类型、多笔合计、确认/修改、基数/比例/尾差、前后历史 |
| UI24 | 公司成本：list/form/detail/source | company-cost | companyCost.ts | PH2-072 | 日期/类型/金额/来源/附件、手工不可变、派生来源与有效金额 |
| UI25 | 运费：list/form/detail | freight | freight.ts | PH2-073 | 日期/项目/总额/逐项目分配/附件、合计校验、提交后只读 |
| UI26 | PH2-066本轮排除 | 本轮排除 | — | PH2-066 | 发货/成品出库/签收不作为本轮移动前置，已有PC和源码保留 |
| UI27 | 成本：台账/项目入口/来源详情 | cost-ledger,projects | costLedger.ts | PH2-068、052 | 项目/来源/费用类型/日期筛选、真实金额、来源单/说明、无工时、权限 |
| UI28 | 经营：dashboard/reports/ai-insights | dashboard,reports,ai-insights | dashboard.ts,report.ts,aiDashboard.ts | PH2-067、051、052 | 数量进度、自然月/有效成本、目录/筛选/分组/导出、图表、AI依据 |
| UI29 | 既有：登录/工作台/合同/个人 | login,home,contracts,profile | auth.ts,contracts.ts | PH2-059 | 客户项目名称关联、合同原字段、附件、个人信息；PC旧回款/质保保持PC范围 |

## 字段规则逐项索引

每条字段规则继续以[原字段清单](PHASE2_FRONTEND_PAGE_FIELDS.md)为准；此处给每条规则绑定上述页面组，不把建议字段当已确认强制字段。输入→请求→响应→呈现的核对边界及既有业务证据见对应任务，未执行场景留用户按手验包记录。

| 规则 | 区域 | 字段 | 原标识/来源 | 页面组模式 |
|---|---|---|---|---|
| UI01-001 | 表单/列表/详情 | 客户名称 | 建议customerName | 客户：列表/新增/编辑/详情 |
| UI01-002 | 表单/列表/详情 | 客户创建日期 | 建议customerDate | 客户：列表/新增/编辑/详情 |
| UI01-003 | 筛选 | 客户名称 | 客户档案查询 | 客户：列表/新增/编辑/详情 |
| UI01-004 | 详情汇总 | 订单数/项目数 | 项目计数 | 客户：列表/新增/编辑/详情 |
| UI01-005 | 详情汇总 | 项目成本合计 | 项目有效成本汇总 | 客户：列表/新增/编辑/详情 |
| UI01-006 | 详情汇总 | 项目利润合计 | 项目利润汇总 | 客户：列表/新增/编辑/详情 |
| UI01-007 | 详情项目表 | 项目编号、名称、类型、状态 | 既有项目字段 | 客户：列表/新增/编辑/详情 |
| UI01-008 | 详情项目表 | 产品名称、数量、单位 | productName/productQty/productUnit | 客户：列表/新增/编辑/详情 |
| UI01-009 | 详情项目表 | 项目成本、已收金额、利润 | totalCostAmount/receivedAmount/profitAmount | 客户：列表/新增/编辑/详情 |
| UI02-001 | 筛选/表单 | 客户名称 | 现customerName；新增customerId关联 | 项目：list/form/detail |
| UI02-002 | 列表/详情 | 客户名称 | 当前客户档案名称 | 项目：list/form/detail |
| UI02-003 | 表单 | 项目名称、项目类型、产品数量 | projectName/projectType/productQty | 项目：list/form/detail |
| UI02-004 | 表单 | 产品数量 | productQty | 项目：list/form/detail |
| UI02-005 | 表单 | 产品名称、规格型号、单位、项目金额 | productName/specModel/productUnit/contractAmount | 项目：list/form/detail |
| UI02-006 | 表单 | 开工日期、计划完工、自定义字段、备注 | startDate/planFinishDate/customData/remark | 项目：list/form/detail |
| UI02-012 | 新建/编辑/详情 | 回厂日期 | returnToFactoryDate | 项目：list/form/detail |
| UI02-007 | 列表/详情 | 项目状态 | status | 项目：list/form/detail |
| UI02-008 | 详情 | 累计工时 | totalWorkHours | 项目：list/form/detail |
| UI02-009 | 详情费用 | 工时列 | workHours | 项目：list/form/detail |
| UI02-010 | 详情 | 实际工费合计 | 工序/追加/维修/返工有效人工成本 | 项目：list/form/detail |
| UI02-011 | 维修详情 | 普通工费记录、普通工费锁定提示 | 维修工费记录/首批验收状态 | 项目：list/form/detail |
| UI03-001 | 表单/详情 | 项目编号、项目名称 | 当前维修项目 | 维修工费：列表/表单/详情 |
| UI03-002 | 表单/列表 | 工费金额 | 建议amount | 维修工费：列表/表单/详情 |
| UI03-003 | 表单/列表 | 工费日期 | 建议feeDate | 维修工费：列表/表单/详情 |
| UI03-004 | 列表/详情 | 记录人、记录时间 | 系统审计字段 | 维修工费：列表/表单/详情 |
| UI03-005 | 详情 | 普通工费累计 | 有效记录合计 | 维修工费：列表/表单/详情 |
| UI03-006 | 详情 | 录入锁定状态 | 首次验收提交事实 | 维修工费：列表/表单/详情 |
| UI04-001 | 表单 | 项目选择 | projectId | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-002 | 表单/详情 | 项目编号、名称、类型、客户、数量 | 项目查询返回字段 | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-003 | 表单/详情 | 技术准备单号、技术负责人 | prepareNo/technicalOwnerUserId | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-004 | 表单/详情 | 图纸文件、图纸说明 | 附件及drawingDescription | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-005 | 表单/详情 | 工艺要求、技术要求、安全要求 | processRequirement/technicalRequirement/safetyRequirement | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-006 | 表单/详情 | 自定义字段、备注 | customData/remark | 技术准备：列表/新建/编辑/确认/详情 |
| UI04-007 | 详情/质检/发货 | 最新技术资料 | 同项目技术准备记录 | 技术准备：列表/新建/编辑/确认/详情 |
| UI05-001 | 模板表单/列表 | 模板编码、名称、启用状态、备注 | templateCode/templateName/enabled/remark | 模板：list/form/detail |
| UI05-002 | 工序明细 | 编码、名称；排序自动生成；进度权重不展示 | processCode/processName；sortNo按行序提交；weightPercent仅保留接口兼容值 | 模板：list/form/detail |
| UI05-003 | 工序明细 | 默认部门、默认负责人、备注 | defaultOwnerDeptId/defaultOwnerUserId/remark | 模板：list/form/detail |
| UI05-004 | 工序明细 | 工序初始工费 | 建议initialLaborAmount | 模板：list/form/detail |
| UI05-005 | 工序明细 | 目标产出数量 | 建议targetQty | 模板：list/form/detail |
| UI05-006 | 工序明细 | 计划开始日期 | 建议planStartDate | 模板：list/form/detail |
| UI05-007 | 工序明细 | 计划结束日期 | 建议planFinishDate | 模板：list/form/detail |
| UI06-001 | 生成表单 | 项目、工序模板 | projectId/templateId | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-002 | 列表/详情 | 计划开始日期、计划完成日期 | planStartDate/planFinishDate | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-003 | 列表/详情 | 是否逾期 | 建议overdue | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-004 | 列表/详情 | 逾期天数 | 建议overdueDays | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-005 | 列表/详情 | 目标数量、已报数量、剩余数量 | 任务快照及有效报工合计 | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-006 | 列表/详情 | 初始工费、累计追加工费、工序总工费 | 人工费用来源汇总 | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-007 | 改派表单 | 部门、负责人、原因 | ownerDeptId/ownerUserId/reason | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-008 | 改派表单 | 本次追加工费 | 建议additionalLaborAmount | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-009 | 改派表单 | 工费日期 | 建议feeDate | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI06-010 | 详情 | 来源模板、实际开始/结束、负责人、部门 | 既有任务字段 | 管理工序/我的工序：列表/详情/生成/派工/开始/完成 |
| UI07-001 | 列表/详情 | 原/新负责人、原/新部门、动作、原因、操作人、操作时间 | 现有派工历史字段 | 调度历史：list/detail |
| UI07-002 | 列表/详情 | 本次追加工费 | 改派费用事实 | 调度历史：list/detail |
| UI07-003 | 列表/详情 | 工费日期 | 费用日期 | 调度历史：list/detail |
| UI07-004 | 详情 | 追加后的工序总工费 | 当次费用快照/可追溯结果 | 调度历史：list/detail |
| UI08-001 | 表单 | 产品数量/本次完成数量 | completedQty | 报工：列表/数量表单 |
| UI08-002 | 表单 | 工时 | workHours | 报工：列表/数量表单 |
| UI08-003 | 表单 | 完成进度/进度 | progressPercent | 报工：列表/数量表单 |
| UI08-004 | 表单上下文 | 项目、工序、目标、累计已报、剩余 | 任务及报工汇总 | 报工：列表/数量表单 |
| UI08-005 | 表单上下文 | 报工人、部门、报工时间 | 当前账号及业务发生时间 | 报工：列表/数量表单 |
| UI08-006 | 列表/详情 | 本次数量、当前进度 | completedQty/progressPercent | 报工：列表/数量表单 |
| UI08-007 | 列表/详情 | 工时、投入工时 | workHours | 报工：列表/数量表单 |
| UI08-008 | 既有辅助输入 | 工作内容、问题说明、下一步计划、照片、自定义字段 | reportContent/problemDesc/nextPlan/attachmentUrls/customData | 报工：列表/数量表单 |
| UI09-001 | 列表/详情 | 验收单号、轮次、类型、项目、申请人/时间、状态/结果 | 既有申请字段 | 验收申请：application/form |
| UI09-002 | 加工初验 | 验收数量 | batchQty | 验收申请：application/form |
| UI09-003 | 加工初验 | 来源工序 | processTaskId及名称 | 验收申请：application/form |
| UI09-004 | 维修申请 | 本次数量 | batchQty | 验收申请：application/form |
| UI09-005 | 详情 | 累计已申请、剩余可申请数量 | 验收容量查询 | 验收申请：application/form |
| UI09-006 | 复验表单/详情 | 来源验收记录、返工记录 | sourceAcceptanceId/reworkId | 验收申请：application/form |
| UI09-007 | 表单/详情 | 附件、备注、自定义字段 | 既有字段 | 验收申请：application/form |
| UI10-001 | 处理表单/列表 | 本批数量、合格、不合格数量 | batchQty/qualifiedQty/unqualifiedQty | 验收记录：record/process |
| UI10-002 | 处理表单 | 问题/返工原因、返工要求、整单返修 | problemDesc/reworkReason/reworkRequirement/fullRework | 验收记录：record/process |
| UI10-003 | 处理表单/详情 | 验收日期、附件、自定义字段、备注 | acceptanceDate/attachmentUrls/customData/remark | 验收记录：record/process |
| UI10-004 | 详情 | 项目技术附件 | 项目技术准备最新记录 | 验收记录：record/process |
| UI10-005 | 所有质量验收界面 | 仓库选择 | 无 | 验收记录：record/process |
| UI11-001 | 列表/详情 | 返工单号、项目、来源验收、轮次、数量、状态 | 既有返工字段 | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-002 | 表单/详情 | 返工工费合计 | costAmount | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-003 | 表单/列表/详情 | 返工工费日期 | 明细feeDate；父feeDate仅旧单笔 | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-004 | 表单/详情 | 返工附件、完成备注 | attachmentUrls/remark | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-005 | 详情 | 开始时间、完成时间、复验单号 | startTime/finishTime/verifyAcceptanceNo | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-006 | 授权更正表单 | 工费金额、工费日期 | 有效费用及审计 | 返工：列表/完成/逐月工费/更正/复验 |
| UI11-007 | 跨月返工 | 月度实际工费明细、费用月份 | D02：逐月上报实际工费、不均摊 | 返工：列表/完成/逐月工费/更正/复验 |
| UI12-001 | 申请表单 | 计划名称、类型、供应商、预算、内容、原因、附件、备注 | 现有计划字段 | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-002 | 采购分组 | 归属类型 | 建议ownerType | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-003 | 采购分组 | 项目 | purchaseItems[].projectId | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-004 | 采购明细 | 物料、单位、采购数量 | materialId/unit/qty | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-005 | 采购明细/详情 | 产品/物料名称 | materialName | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-006 | 采购明细/详情 | 规格型号 | 物料档案specModel；现采购行需补响应 | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-007 | 采购申请明细 | 单价 | unitPrice | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-008 | 申请列表/详情 | 申请金额/采购总金额 | amount | 申请中心：cost/material/plan/purchase分别展开 |
| UI12-009 | 采购详情 | 项目/公司归属、采购单价、行金额 | 采购明细及有效价格 | 申请中心：cost/material/plan/purchase分别展开 |
| UI13-001 | 列表/详情 | 申请单号、业务类型、项目、申请人/部门、节点 | 审批申请与任务字段 | 审批：todo/done/detail/采购定价 |
| UI13-002 | 采购节点表单 | 每条物料采购单价 | purchaseItems[].unitPrice | 审批：todo/done/detail/采购定价 |
| UI13-003 | 采购节点表单 | 行金额 | qty×unitPrice | 审批：todo/done/detail/采购定价 |
| UI13-004 | 采购节点详情 | 产品名称、规格型号、数量、单位、项目/公司归属 | 采购明细及物料档案 | 审批：todo/done/detail/采购定价 |
| UI13-005 | 采购节点表单/后续详情 | 总金额 | amount | 审批：todo/done/detail/采购定价 |
| UI13-006 | 审批表单 | 审批意见 | reason | 审批：todo/done/detail/采购定价 |
| UI13-007 | 操作校验 | 未定价明细提示 | 价格完整性校验结果 | 审批：todo/done/detail/采购定价 |
| UI14-001 | 菜单/列表/选择/详情 | 仓库标识、仓库名称 | 真实仓库档案 | PH2-064本轮排除 |
| UI14-002 | 列表/详情 | 可用/停用状态 | 仓库可用状态 | PH2-064本轮排除 |
| UI14-003 | 详情/库存明细 | 存货名称、规格型号、单位、库存数量 | 物料资料及仓库+物料余额 | PH2-064本轮排除 |
| UI14-004 | API映射详情 | 本地标识、对方仓库标识 | 接口映射 | PH2-064本轮排除 |
| UI14-005 | 详情/出入库明细 | 入库时间、出库时间 | 实际入库、领料/出库单据与流水 | PH2-064本轮排除 |
| UI14-006 | 详情/出入库及批次明细 | 数量、单价 | 单据明细、入库批次和领用批次成本 | PH2-064本轮排除 |
| UI14-007 | 详情/操作记录 | 操作人、操作时间 | 对应单据/流水的操作记录 | PH2-064本轮排除 |
| UI14-008 | 详情/出入库及批次明细 | 入库单号 | 来源入库单与批次关联 | PH2-064本轮排除 |
| UI15-001 | 表单/列表/详情 | 物料编码、名称、规格、单位、档案状态 | materialCode/materialName/specModel/unit/status | PH2-064本轮排除 |
| UI15-002 | 表单/列表/详情 | 安全库存、最大库存、预警等级 | safeStock/maxStock/warningLevel | PH2-064本轮排除 |
| UI15-003 | 筛选/库存明细 | 仓库 | 仓库选择 | PH2-064本轮排除 |
| UI15-004 | 库存列表/详情 | 当前库存、可用库存 | currentStock/availableStock | PH2-064本轮排除 |
| UI15-005 | 详情 | 入库批次明细 | 批次列表 | PH2-064本轮排除 |
| UI15-006 | 表单/详情 | 参考单价 | referencePrice | PH2-064本轮排除 |
| UI15-007 | 物料表单/库存详情 | 当前库存、可用库存 | 现PC物料表单字段及库存事实 | PH2-064本轮排除 |
| UI15-008 | 首次建立库存 | 初始数量、初始单价、初始批次来源及确认记录 | 初始库存确认及批次事实 | PH2-064本轮排除 |
| UI16-001 | 列表 | 入库单号、类型、采购计划、项目、送货单位、日期、状态、创建时间 | 现统一列表字段 | PH2-064本轮排除 |
| UI16-002 | 验收入库主表 | 单号、项目、日期、送货单位、备注 | inboundNo/projectId/inboundDate/deliveryUnit/remark | PH2-064本轮排除 |
| UI16-003 | 验收入库明细 | 验收来源、剩余可入库 | acceptanceRecordId/剩余容量 | PH2-064本轮排除 |
| UI16-004 | 验收入库明细 | 物料、成品名称、规格、单位、数量、单价、备注 | materialId/productName/specModel/unit/qty/unitPrice/remark | PH2-064本轮排除 |
| UI16-005 | 表单/明细 | 仓库 | items[].warehouseId及当前仓上下文 | PH2-064本轮排除 |
| UI16-006 | 列表/详情 | 仓库 | 各行真实仓库 | PH2-064本轮排除 |
| UI16-007 | 详情明细 | 原入库单价、当前有效价、批次关联 | 批次与价修订事实 | PH2-064本轮排除 |
| UI16-008 | 入库数量冲销申请/详情 | 原入库单、冲销原因、审批状态和审批结果 | 原单关联、冲销申请及审批记录 | PH2-064本轮排除 |
| UI17-001 | 主表 | 入库单号、采购审批、日期、备注 | inboundNo/planApprovalId/inboundDate/remark | PH2-064本轮排除 |
| UI17-002 | 主表/明细 | 项目 | projectId/ownerType | PH2-064本轮排除 |
| UI17-003 | 明细 | 物料、单位、审批数量、本次入库数量 | materialName/unit/qty/receiveQty及来源采购明细 | PH2-064本轮排除 |
| UI17-004 | 明细/详情 | 规格型号 | 来源物料specModel | PH2-064本轮排除 |
| UI17-005 | 明细 | 单价 | unitPrice | PH2-064本轮排除 |
| UI17-006 | 表单/明细 | 仓库 | items[].warehouseId及当前仓上下文 | PH2-064本轮排除 |
| UI17-007 | 详情 | 来源采购行、批次、原价/有效价 | 明细关联 | PH2-064本轮排除 |
| UI18-001 | 主表 | 成本归属类型 | 建议ownerType | 独立领料：material form/detail及出库事实 |
| UI18-002 | 主表 | 项目 | projectId | 独立领料：material form/detail及出库事实 |
| UI18-003 | 主表 | 单号、领料原因、自定义字段；取消计划来源 | requisitionNo/reason/customData；planApprovalId退出新申请契约 | 独立领料：material form/detail及出库事实 |
| UI18-004 | 明细表单 | 物料、数量、备注 | materialId/qty/remark | 独立领料：material form/detail及出库事实 |
| UI18-005 | 明细表单 | 仓库 | 建议warehouseId | 独立领料：material form/detail及出库事实 |
| UI18-006 | 明细表单/详情 | 单价 | unitPrice或批次明细 | 独立领料：material form/detail及出库事实 |
| UI18-007 | 明细表单 | 所选仓可用库存 | 仓库库存接口 | 独立领料：material form/detail及出库事实 |
| UI18-008 | 详情分摊行 | 入库批次、仓库、领用数量、有效单价、小计 | 实际批次消耗关系 | 独立领料：material form/detail及出库事实 |
| UI18-009 | 详情/列表 | 领料有效金额 | 批次小计合计 | 独立领料：material form/detail及出库事实 |
| UI18-010 | 详情 | 调价记录、原金额/新金额 | 价格修订记录 | 独立领料：material form/detail及出库事实 |
| UI19-001 | 筛选/列表/详情 | 仓库 | 仓库标识与名称 | PH2-064本轮排除 |
| UI19-002 | 列表/详情 | 物料、来源单据、业务类型、变动量、前后数量、时间、操作人 | 现库存流水字段 | PH2-064本轮排除 |
| UI19-003 | 列表/详情 | 单价、金额 | unitPrice/amount | PH2-064本轮排除 |
| UI19-004 | 详情 | 采购明细、入库明细/批次 | 原始来源ID及业务单号 | PH2-064本轮排除 |
| UI19-005 | 批次详情 | 入库量、已领量、剩余量 | 批次数量事实 | PH2-064本轮排除 |
| UI19-006 | 批次详情 | 原价格、有效价、红冲记录 | 价格版本事实 | PH2-064本轮排除 |
| UI20-001 | 表单上下文 | 原采购单/行、入库单/批次、仓库、物料 | 原业务关联 | PH2-064本轮排除 |
| UI20-002 | 表单 | 正式单价/新单价 | 建议effectiveUnitPrice | PH2-064本轮排除 |
| UI20-003 | 记录列表 | 原价、最终价、调价差额 | 价格版本记录 | PH2-064本轮排除 |
| UI20-004 | 记录详情 | 受影响领料、数量、原成本、新成本 | 批次消耗追溯 | PH2-064本轮排除 |
| UI20-005 | 记录详情 | 操作人、时间、处理结果 | 审计与接口结果 | PH2-064本轮排除 |
| UI20-006 | 成本调整单/调价记录 | 存货编码（成本调整单）、存货名称、规格型号、单位、数量 | PH2-031、PH2-033、PH2-034 | PH2-064本轮排除 |
| UI20-007 | 成本调整单 | 调整数量、调整原因 | PH2-034 | PH2-064本轮排除 |
| UI20-008 | 成本调整单 | 审核人 | PH2-034、PH2-053 | PH2-064本轮排除 |
| UI20-009 | 调价记录 | 库存数量、调价原因 | PH2-033、PH2-034 | PH2-064本轮排除 |
| UI21-001 | 订单表单/列表/详情 | 外协单号、项目、采购/计划来源、供应商、计划起止、备注 | 现有订单字段 | 外协：vendor/order/issue分别展开 |
| UI21-002 | 订单明细 | 项目产品、单位、项目数量、送修数量、服务单价 | 项目productName/productQty/productUnit及外协明细 | 外协：vendor/order/issue分别展开 |
| UI21-003 | 发出表单 | 外协单号、发料单号、明细、发出数量、备注 | orderId/issueNo/orderItemId/quantity/remark | 外协：vendor/order/issue分别展开 |
| UI21-004 | 发出表单/详情 | 真实出库仓库 | sourceWarehouse字段 | 外协：vendor/order/issue分别展开 |
| UI21-005 | 发出详情 | 来源/目标库存流水 | sourceStockLedgerId/targetStockLedgerId | 外协：vendor/order/issue分别展开 |
| UI22-001 | 返回表单/详情 | 收货单号、外协订单、项目、备注 | 现有返回记录字段 | 外协：receipt/reconciliation分别展开 |
| UI22-002 | 返回明细 | 修好返回数量 | 建议repairedQty；接口需映射 | 外协：receipt/reconciliation分别展开 |
| UI22-003 | 返回明细 | 未修好返回数量 | 建议unrepairedQty；接口需映射 | 外协：receipt/reconciliation分别展开 |
| UI22-004 | 返回详情 | 发出数量、修好、未修好、数量核对 | 虚拟收发汇总 | 外协：receipt/reconciliation分别展开 |
| UI22-005 | 返回表单/详情 | 入库仓库/退回仓库/真实库存流水 | 原实仓字段 | 外协：receipt/reconciliation分别展开 |
| UI22-006 | 对账明细 | 服务单价、修好数量、服务金额 | 对账服务费用 | 外协：receipt/reconciliation分别展开 |
| UI22-007 | 对账详情 | 损耗数量、损耗费用、损耗库存流水 | 原loss相关字段 | 外协：receipt/reconciliation分别展开 |
| UI22-008 | 返回详情 | 材料耗用、投入成本、产出单位成本 | 原分配字段 | 外协：receipt/reconciliation分别展开 |
| UI23-001 | 表单/筛选/列表 | 费用月份 | 建议expenseMonth | 月费：list/form/detail/history |
| UI23-002 | 表单/筛选/列表 | 费用类型 | 建议expenseType | 月费：list/form/detail/history |
| UI23-003 | 表单/列表/详情 | 费用总额 | 建议totalAmount | 月费：list/form/detail/history |
| UI23-004 | 列表/详情 | 录入人、录入时间 | 审计字段 | 月费：list/form/detail/history |
| UI23-005 | 详情 | 项目、当月工费基数 | 人工基数查询 | 月费：list/form/detail/history |
| UI23-006 | 详情 | 项目比例、分摊金额 | 总额×项目基数/总基数 | 月费：list/form/detail/history |
| UI23-007 | 详情 | 尾差调整额/归属项目 | 分摊计算结果 | 月费：list/form/detail/history |
| UI23-008 | 详情 | 有效分摊合计 | 分摊结果合计 | 月费：list/form/detail/history |
| UI23-009 | 详情 | 公司成本转入金额 | 无可分摊项目结果 | 月费：list/form/detail/history |
| UI23-010 | 历史 | 修改前后总额及分摊结果、操作人/时间 | 操作记录 | 月费：list/form/detail/history |
| UI24-001 | 表单/列表/详情 | 费用日期 | 建议occurDate | 公司成本：list/form/detail/source |
| UI24-002 | 表单/列表/详情 | 费用类型 | 建议costType | 公司成本：list/form/detail/source |
| UI24-003 | 表单/列表/详情 | 金额 | 建议amount | 公司成本：list/form/detail/source |
| UI24-004 | 表单/详情 | 用途 | 建议purpose | 公司成本：list/form/detail/source |
| UI24-005 | 表单/详情 | 备注 | remark | 公司成本：list/form/detail/source |
| UI24-006 | 列表/详情 | 来源类型、来源单据 | 手工/公司领料/无项目月费 | 公司成本：list/form/detail/source |
| UI24-007 | 详情 | 录入人/时间、有效金额与派生修订 | 审计和有效成本 | 公司成本：list/form/detail/source |
| UI24-008 | 筛选 | 日期、类型、来源 | 查询条件 | 公司成本：list/form/detail/source |
| UI25-001 | 表单/列表/详情 | 发生日期 | occurDate | 运费：list/form/detail |
| UI25-002 | 表单/列表/详情 | 方向 | 建议direction | 运费：list/form/detail |
| UI25-003 | 表单/列表/详情 | 运费总额 | 建议totalAmount | 运费：list/form/detail |
| UI25-004 | 分配明细 | 项目 | projectId | 运费：list/form/detail |
| UI25-005 | 分配明细 | 分配金额 | 建议allocatedAmount | 运费：list/form/detail |
| UI25-006 | 表单 | 已分配合计、未分配差额 | 明细合计计算 | 运费：list/form/detail |
| UI25-007 | 表单/详情 | 凭据附件 | attachmentUrls | 运费：list/form/detail |
| UI25-008 | 列表/详情 | 项目及各项目承担额 | 分配明细 | 运费：list/form/detail |
| UI25-009 | 详情 | 录入人、时间、成本来源 | 审计与关联成本 | 运费：list/form/detail |
| UI26-001 | 表单/列表/详情 | 出库单号、项目、客户、日期、车辆、数量 | 既有出库字段 | PH2-066本轮排除 |
| UI26-002 | 表单/详情 | 物料、产品名、规格、单位、数量、单价、明细备注 | 既有items字段 | PH2-066本轮排除 |
| UI26-003 | 详情 | 最新技术准备附件 | 项目技术准备 | PH2-066本轮排除 |
| UI26-004 | 表单/详情 | 出库仓库 | items[].warehouseId及当前仓上下文 | PH2-066本轮排除 |
| UI27-001 | 筛选/列表 | 项目、来源类型、来源单据、费用类型、日期 | 现有查询与台账字段 | 成本：台账/项目入口/来源详情 |
| UI27-002 | 列表/详情 | 费用金额 | amount | 成本：台账/项目入口/来源详情 |
| UI27-003 | 列表/详情 | 工时 | workHours | 成本：台账/项目入口/来源详情 |
| UI27-004 | 列表/详情 | 来源说明、发生日期、备注、创建时间 | sourceDescription/occurDate/remark/createTime | 成本：台账/项目入口/来源详情 |
| UI27-005 | 详情 | 原有效金额、现有效金额、修订记录 | 红冲/月费修订记录 | 成本：台账/项目入口/来源详情 |
| UI27-006 | 筛选/列表 | 公司成本 | 独立公司成本查询 | 成本：台账/项目入口/来源详情 |
| UI28-001 | 工时统计 | 工时 | work_hours | 经营：dashboard/reports/ai-insights |
| UI28-002 | 工序生产统计 | 投入工时 | work_hours | 经营：dashboard/reports/ai-insights |
| UI28-003 | 返工质量 | 返工成本 | rework_cost_amount | 经营：dashboard/reports/ai-insights |
| UI28-004 | 项目利润 | 合同额、回款、总成本、利润、利润率 | 既有报表字段 | 经营：dashboard/reports/ai-insights |
| UI28-005 | 客户统计 | 客户、项目数/订单数、成本、利润 | customerId+项目汇总 | 经营：dashboard/reports/ai-insights |
| UI28-006 | 领料分析 | 数量、金额、物料、项目 | FIFO有效领料事实 | 经营：dashboard/reports/ai-insights |
| UI28-007 | 费用分析/成本结构 | 来源、费用类型、金额 | 有效台账 | 经营：dashboard/reports/ai-insights |
| UI28-008 | 库存查看 | 仓库、物料、可用量 | 分仓余额 | 经营：dashboard/reports/ai-insights |
| UI28-009 | 月度经营 | 月份、项目/客户金额 | 新费用有效结果 | 经营：dashboard/reports/ai-insights |
| UI29-001 | 关联合同/回款/签收/质保 | 既有表单、列表和详情字段 | 下方源码基线 | 既有：登录/工作台/合同/个人 |
| UI29-002 | 原费用申请 | 项目、费用类型、金额、发生日期、附件、审批等 | 现有costApply字段 | 既有：登录/工作台/合同/个人 |
| UI29-003 | 相关详情 | 客户名称/项目名称 | 当前项目/客户关联 | 既有：登录/工作台/合同/个人 |

## 入口与公共能力

- 注册路由47个，目录业务路由30条（含同页面不同动态模式）；每个已声明route均指向已注册且实际存在的Vue文件。不是按Vue文件数量推算迁移完成。
- 权限由服务菜单、原权限及服务端数据范围共同决定；新成本入口使用既有cost-ledger:query，未自动授权。维修/返工只读继续沿已确认项目可见范围。
- 日期复用BusinessDatePicker，项目选项复用BusinessPicker；附件复用AttachmentEditor和平台files；动态补充字段复用CustomFieldsEditor及fromCustomEntries/toCustomEntries。原表单必填/只读、上传busy、防重复提交及中文业务错误继续由各页面处理。
- 项目详情新增成本明细入口；费用、工序、维修、返工、月费、运费及领料可按既有权限打开真实来源。仓库完整操作及发货不因来源入口扩回064/066。

## 已有与本次运行证据

- PH2-068实际uni请求层：有权限目录可见成本入口，12条成本、项目/日期筛选正常，11条现有样本来源查询成功（包括外协对账）。公司单仓领料/调价原价600、现价720及40件/480的真实跨模块结果见PH2-W01运行记录；未再次写共享数据。
- PH2-052实际uni/PC查询构造及HTTP读取：自然月项目/客户金额与台账相符，真实Excel分区及金额核对通过；未把订单/回款截止周期误改为自然月。
- 数量报表应按工序展示目标/已报/进度，保留无有效目标的中文说明，不显示旧工时。原051后端21项与真实请求证据保持；当前非空有效数量样本仍由用户手验。
- 原任务各阶段后端单测及联调证据保留，本表不伪称重新运行全部旧测试。新增成本接口继续由后端已有查询权限和数据规则处理；本次未改后端代码，复用当日PH2-053已通过的35项后端测试（含实际Spring成本权限拦截测试），没有冒称本轮重新执行。

## 平台及用户手验前置

- manifest.json中mp-weixin.appid为空，urlCheck=false是开发配置；主体、AppID、HTTPS API/上传/下载/预览域名、微信后台合法域名及生产环境地址仍需实际资料。未填虚假AppID，未关闭正式校验替代交付。
- H5本地地址5175、PC5173直连后端48080；小程序真机不能将127.0.0.1当作服务器地址。生产地址和微信后台配置由实际部署确定，本轮不发布。
- 旧mobile-h5已弃用，源码/历史证据保留；后续只更新mobile-uni的H5/小程序。没有擅自停服务、发布或删除旧源码。
- 视觉最终确认、设备动效/键盘/安全区/弱网/切后台/重复点击及微信真机仍由用户手验；不填写虚构录屏、截图或通过结论。

## 本次修订及一轮review

补齐UI27成本台账菜单、项目详情入口、项目/来源/费用类型/日期筛选、金额/来源/发生日期/创建时间及备注；金额不按工时折算。来源链接使用真实业务单据关联，维修按项目关联；工序、返工、费用、领料、月费、运费及外协分别复用原查询。

一轮review指出创建时间、外协精确来源、只读隔离及权限/离页响应失效4项，均在本轮补修；未再次开启review。来源模式不显示写操作，正常业务入口保留原能力。4个来源页面共用useReadOnlySource，只处理来源上下文，权限/账号变更、隐藏或卸载时清空并拒绝迟到数据。

受影响联调使用真实Vue状态/权限存储及后端12条响应，生命周期事件由驱动器触发：撤权后迟到响应、重新授权后的旧响应、隐藏与卸载后捕获均失效，清空回调4次；这是请求/状态边界验证，不冒充真机或浏览器页面验收。普通员工目录不显示成本入口，实际接口返回403。uni类型检查通过；051/052真实报表查询/导出通过，数量样本的既有目标缺失明确返回中文提示，未篡改历史数据造成功进度。
