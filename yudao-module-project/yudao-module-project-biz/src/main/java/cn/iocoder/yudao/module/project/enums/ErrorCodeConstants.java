package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

public interface ErrorCodeConstants {

    // ========== 客户档案 1-050-110-000 ==========
    ErrorCode CUSTOMER_NOT_EXISTS = new ErrorCode(1_050_110_000, "{}失败：客户不存在");
    ErrorCode CUSTOMER_NAME_DUPLICATE = new ErrorCode(1_050_110_001, "{}失败：客户名称已存在");
    ErrorCode CUSTOMER_SAVE_FAILED = new ErrorCode(1_050_110_002, "{}失败：客户档案写入结果异常");
    ErrorCode CUSTOMER_QUERY_FAILED = new ErrorCode(1_050_110_003, "{}失败：客户档案读取异常，请联系管理员");
    ErrorCode CUSTOMER_PARAMETER_INVALID = new ErrorCode(1_050_110_004, "{}失败：{}");

    ErrorCode PROCESS_CONFIG_DISABLED = new ErrorCode(1_050_000_400, "该业务对象未启用审批流程");
    ErrorCode PROCESS_CONFIG_KEY_EMPTY = new ErrorCode(1_050_000_401, "审批流程标识未配置");

    // ========== 项目配置中心 1-050-000-000 ==========
    ErrorCode OBJECT_DEF_NOT_EXISTS = new ErrorCode(1_050_000_000, "业务对象定义不存在");
    ErrorCode OBJECT_DEF_CODE_DUPLICATE = new ErrorCode(1_050_000_001, "业务对象编码已存在");
    ErrorCode FIELD_DEF_NOT_EXISTS = new ErrorCode(1_050_000_100, "字段定义不存在");
    ErrorCode FIELD_DEF_CODE_DUPLICATE = new ErrorCode(1_050_000_101, "字段编码已存在");
    ErrorCode FORM_DEF_NOT_EXISTS = new ErrorCode(1_050_000_200, "表单定义不存在");
    ErrorCode LIST_VIEW_NOT_EXISTS = new ErrorCode(1_050_000_300, "列表视图不存在");
    ErrorCode FORM_DEF_CODE_DUPLICATE = new ErrorCode(1_050_000_201, "Form code already exists");
    ErrorCode FORM_FIELD_DEF_NOT_EXISTS = new ErrorCode(1_050_000_202, "Form field definition does not exist");
    ErrorCode FORM_GROUP_DEF_NOT_EXISTS = new ErrorCode(1_050_000_203, "Form group definition does not exist");
    ErrorCode LIST_VIEW_CODE_DUPLICATE = new ErrorCode(1_050_000_301, "List view code already exists");
    ErrorCode LIST_COLUMN_DEF_NOT_EXISTS = new ErrorCode(1_050_000_302, "List column definition does not exist");
    ErrorCode REPORT_CODE_UNSUPPORTED = new ErrorCode(1_050_000_500, "Report code is unsupported");
    ErrorCode REPORT_QUERY_DEF_NOT_EXISTS = new ErrorCode(1_050_000_501, "Report query definition does not exist");
    ErrorCode REPORT_QUERY_CONDITION_INVALID = new ErrorCode(1_050_000_502, "Report query condition is invalid");
    ErrorCode REPORT_QUERY_COLUMN_EMPTY = new ErrorCode(1_050_000_503, "Report query columns cannot be empty");
    ErrorCode REPORT_QUERY_FIELD_UNSUPPORTED = new ErrorCode(1_050_000_504, "Report query field is unsupported");
    ErrorCode FIELD_PERMISSION_NOT_EXISTS = new ErrorCode(1_050_000_600, "Field permission does not exist");
    ErrorCode FIELD_PERMISSION_DUPLICATE = new ErrorCode(1_050_000_601, "Field permission already exists");
    ErrorCode FIELD_PERMISSION_TARGET_INVALID = new ErrorCode(1_050_000_602, "Field permission target is invalid");

    // ========== 项目经营 1-050-100-000 ==========
    ErrorCode PROJECT_NOT_EXISTS = new ErrorCode(1_050_100_000, "项目不存在");
    ErrorCode PROJECT_CODE_DUPLICATE = new ErrorCode(1_050_100_001, "项目编号已存在");
    ErrorCode PROCESS_TEMPLATE_NOT_EXISTS = new ErrorCode(1_050_100_100, "工序模板不存在");
    ErrorCode PROCESS_TEMPLATE_CODE_DUPLICATE = new ErrorCode(1_050_100_101, "工序模板编码已存在");
    ErrorCode PROCESS_TEMPLATE_ITEM_EMPTY = new ErrorCode(1_050_100_102, "工序模板明细不能为空");
    ErrorCode PROCESS_TEMPLATE_WEIGHT_INVALID = new ErrorCode(1_050_100_103, "Process template weight must be between 0 and 100");
    ErrorCode PROCESS_TASK_NOT_EXISTS = new ErrorCode(1_050_100_200, "项目工序不存在");
    ErrorCode PROCESS_TASK_ALREADY_EXISTS = new ErrorCode(1_050_100_201, "项目已生成该模板工序");
    ErrorCode PROCESS_TASK_STATUS_INVALID = new ErrorCode(1_050_100_202, "项目工序状态不正确");
    ErrorCode PROJECT_PRODUCT_QUANTITY_INVALID = new ErrorCode(1_050_100_203, "产品数量必须大于零");
    ErrorCode PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN =
            new ErrorCode(1_050_100_204, "项目保存失败：产品数量在创建后不可修改");
    ErrorCode PROJECT_CONTRACT_AMOUNT_INVALID = new ErrorCode(1_050_100_205, "合同金额不能小于 0，最多 16 位整数和 2 位小数");
    ErrorCode PROJECT_TYPE_INVALID = new ErrorCode(1_050_100_206, "项目类型不正确");
    ErrorCode PROJECT_DATE_ORDER_INVALID = new ErrorCode(1_050_100_207, "项目保存失败：计划完工日期不能早于开工日期");
    ErrorCode PROJECT_TYPE_CHANGE_FORBIDDEN = new ErrorCode(1_050_100_208, "项目保存失败：项目类型在创建后不可修改");
    ErrorCode PROCESS_HANDOVER_REVIEW_NOT_EXISTS = new ErrorCode(1_050_100_210, "工序交接审核记录不存在");
    ErrorCode PROCESS_HANDOVER_NEXT_OWNER_MISSING = new ErrorCode(1_050_100_211, "下一工序负责人缺失");
    ErrorCode PROCESS_HANDOVER_TASK_NOT_ADJACENT = new ErrorCode(1_050_100_212, "交接任务不是相邻工序");
    ErrorCode PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED = new ErrorCode(1_050_100_213, "当前用户无权审核该工序交接");
    ErrorCode PROCESS_HANDOVER_STATUS_INVALID = new ErrorCode(1_050_100_214, "工序交接审核状态不正确");
    ErrorCode PROCESS_HANDOVER_REJECT_REASON_REQUIRED = new ErrorCode(1_050_100_215, "工序交接驳回原因不能为空");
    ErrorCode PROCESS_HANDOVER_DUPLICATE = new ErrorCode(1_050_100_216, "工序交接审核记录已存在");
    ErrorCode PROCESS_TASK_OPERATOR_UNAUTHORIZED = new ErrorCode(1_050_100_217, "当前用户无权操作该项目工序");
    ErrorCode PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED =
            new ErrorCode(1_050_100_218, "末道工序不支持上传交接附件");
    ErrorCode PROCESS_TASK_TOPOLOGY_FROZEN =
            new ErrorCode(1_050_100_219, "项目已开工，禁止追加工序模板");
    ErrorCode PROCESS_TASK_PROGRESS_INCOMPLETE =
            new ErrorCode(1_050_100_220, "工序进度达到100%后才能完成");
    ErrorCode PROGRESS_RECORD_PERCENT_INVALID = new ErrorCode(1_050_100_400, "Progress percent must be between 0 and 100");

    // ========== 费用与领料 1-050-200-000 ==========
    ErrorCode COST_APPLY_NOT_EXISTS = new ErrorCode(1_050_200_000, "费用申请不存在");
    ErrorCode COST_APPLY_NO_DUPLICATE = new ErrorCode(1_050_200_001, "费用申请单号已存在");
    ErrorCode COST_APPLY_STATUS_INVALID = new ErrorCode(1_050_200_002, "费用申请状态不正确");
    ErrorCode COST_LEDGER_SOURCE_STATUS_INVALID = new ErrorCode(1_050_200_003, "Cost ledger source status is invalid");
    ErrorCode COST_FACT_INVALID = new ErrorCode(1_050_200_900, "成本入账失败：{}");
    ErrorCode COST_REVISION_INVALID = new ErrorCode(1_050_200_901, "成本修订失败：{}");
    ErrorCode COST_REVISION_CONFLICT = new ErrorCode(1_050_200_902, "成本修订失败：来源操作或原有效金额已发生变化，请重新核对");
    ErrorCode COST_REFRESH_FAILED = new ErrorCode(1_050_200_903, "项目成本刷新失败：{}");
    ErrorCode APPLICATION_PROCESS_NOT_EXISTS = new ErrorCode(1_050_200_004, "Project application process does not exist");
    ErrorCode APPLICATION_OWNER_ONLY = new ErrorCode(1_050_200_005, "只能操作本人创建的申请");
    ErrorCode APPLICATION_DRAFT_DELETE_ONLY = new ErrorCode(1_050_200_006, "只有最新草稿可以删除");
    ErrorCode APPLICATION_WITHDRAW_NODE_PROCESSED = new ErrorCode(1_050_200_007, "已有审批节点处理，不能撤回");
    ErrorCode APPLICATION_APPROVAL_PROGRESS_QUERY_FAILED =
            new ErrorCode(1_050_200_008, "审批进度查询失败，暂不能撤回");
    ErrorCode APPLICATION_APPROVAL_CONFLICT =
            new ErrorCode(1_050_200_009, "审批办理发生并发冲突，请核对最新状态后再操作");
    ErrorCode WORK_REPORT_NOT_EXISTS = new ErrorCode(1_050_100_300, "数量报工失败：报工记录不存在或无权访问");
    ErrorCode WORK_REPORT_PROCESS_STATUS_INVALID = new ErrorCode(1_050_100_301, "数量报工失败：工序不在进行中，不能新增或更正报工");
    ErrorCode WORK_REPORT_PROCESS_NOT_ASSIGNED = new ErrorCode(1_050_100_302, "数量报工失败：工序未分配给当前人员");
    ErrorCode WORK_REPORT_IDEMPOTENCY_CONFLICT = new ErrorCode(1_050_100_303, "数量报工失败：重复请求内容不一致，请刷新后重试");
    ErrorCode WORK_REPORT_STATUS_INVALID = new ErrorCode(1_050_100_304, "数量报工失败：记录已失效，不能更正");
    ErrorCode WORK_REPORT_QUANTITY_INVALID = new ErrorCode(1_050_100_305, "数量报工失败：{}");
    ErrorCode MATERIAL_REQUISITION_NOT_EXISTS = new ErrorCode(1_050_200_100, "领料申请不存在");
    ErrorCode MATERIAL_REQUISITION_NO_DUPLICATE = new ErrorCode(1_050_200_101, "领料申请保存失败：申请单号已被使用，请更换单号");
    ErrorCode MATERIAL_REQUISITION_STATUS_INVALID = new ErrorCode(1_050_200_102, "Material requisition status is invalid");
    ErrorCode MATERIAL_REQUISITION_ITEM_EMPTY = new ErrorCode(1_050_200_103, "Material requisition items cannot be empty");
    ErrorCode MATERIAL_NOT_EXISTS = new ErrorCode(1_050_200_200, "物料不存在");
    ErrorCode MATERIAL_CODE_DUPLICATE = new ErrorCode(1_050_200_201, "物料编码已存在");
    ErrorCode MATERIAL_STOCK_NOT_ENOUGH = new ErrorCode(1_050_200_202, "物料库存不足，当前库存或可用库存不足以完成本次出库");
    ErrorCode PRODUCT_INBOUND_NOT_EXISTS = new ErrorCode(1_050_200_300, "成品入库单不存在");
    ErrorCode PRODUCT_INBOUND_NO_DUPLICATE = new ErrorCode(1_050_200_301, "成品入库单号已存在");
    ErrorCode PRODUCT_INBOUND_STATUS_INVALID = new ErrorCode(1_050_200_302, "成品入库单状态不正确");
    ErrorCode PRODUCT_INBOUND_ITEM_EMPTY = new ErrorCode(1_050_200_303, "成品入库明细不能为空");
    ErrorCode PRODUCT_INBOUND_QUANTITY_INVALID = new ErrorCode(1_050_200_304, "成品入库数量必须大于零");
    ErrorCode PRODUCT_INBOUND_ACCEPTANCE_INVALID = new ErrorCode(1_050_200_305, "成品入库验收批次不正确");
    ErrorCode PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH =
            new ErrorCode(1_050_200_306, "验收批次可入库数量不足");
    ErrorCode PRODUCT_OUTBOUND_NOT_EXISTS = new ErrorCode(1_050_200_400, "成品出库单不存在");
    ErrorCode PRODUCT_OUTBOUND_NO_DUPLICATE = new ErrorCode(1_050_200_401, "成品出库单号已存在");
    ErrorCode PRODUCT_OUTBOUND_STATUS_INVALID = new ErrorCode(1_050_200_402, "成品出库单状态不正确");
    ErrorCode PRODUCT_OUTBOUND_ITEM_EMPTY = new ErrorCode(1_050_200_403, "成品出库明细不能为空");

    // ========== Receipt 1-050-300-000 ==========
    ErrorCode RECEIPT_RECORD_NOT_EXISTS = new ErrorCode(1_050_300_000, "Receipt record does not exist");
    ErrorCode RECEIPT_RECORD_NO_DUPLICATE = new ErrorCode(1_050_300_001, "Receipt number already exists");
    ErrorCode RECEIPT_RECORD_STATUS_INVALID = new ErrorCode(1_050_300_002, "Receipt record status is invalid");

    // ========== 主流程状态与单据 1-050-400-000 ==========
    ErrorCode PROJECT_STATUS_TRANSITION_INVALID = new ErrorCode(1_050_400_000, "项目状态流转不允许");
    ErrorCode PROJECT_STATUS_PRECONDITION_FAILED = new ErrorCode(1_050_400_001, "项目状态流转前置条件不满足");
    ErrorCode PROJECT_DELETE_REFERENCES_EXIST = new ErrorCode(1_050_400_002, "项目存在业务引用，不能删除");
    ErrorCode TECHNICAL_PREPARE_NOT_EXISTS = new ErrorCode(1_050_400_100, "技术准备记录不存在");
    ErrorCode TECHNICAL_PREPARE_NO_DUPLICATE = new ErrorCode(1_050_400_101, "技术准备单号已存在");
    ErrorCode TECHNICAL_PREPARE_STATUS_INVALID = new ErrorCode(1_050_400_102, "技术准备状态不正确");
    ErrorCode TECHNICAL_PREPARE_INCOMPLETE = new ErrorCode(1_050_400_103, "技术准备未完成");
    ErrorCode DISPATCH_HISTORY_NOT_EXISTS = new ErrorCode(1_050_400_200, "派工历史不存在");
    ErrorCode DISPATCH_ACTION_INVALID = new ErrorCode(1_050_400_201, "派工动作不正确");
    ErrorCode ACCEPTANCE_RECORD_NOT_EXISTS = new ErrorCode(1_050_400_300, "验收记录不存在");
    ErrorCode ACCEPTANCE_RECORD_NO_DUPLICATE = new ErrorCode(1_050_400_301, "验收单号已存在");
    ErrorCode ACCEPTANCE_STATUS_INVALID = new ErrorCode(1_050_400_302, "验收状态不正确");
    ErrorCode ACCEPTANCE_RESULT_INVALID = new ErrorCode(1_050_400_303, "验收结果不正确");
    ErrorCode ACCEPTANCE_BATCH_QUANTITY_INVALID = new ErrorCode(1_050_400_304, "验收批次数量必须大于零");
    ErrorCode ACCEPTANCE_BATCH_QUANTITY_OVERFLOW = new ErrorCode(1_050_400_305, "验收批次数量超过可验收数量");
    ErrorCode ACCEPTANCE_REINSPECTION_SOURCE_INVALID = new ErrorCode(1_050_400_306, "复验来源验收记录不正确");
    ErrorCode ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH = new ErrorCode(1_050_400_307, "项目可验收数量不足");
    ErrorCode ACCEPTANCE_SOURCE_PROJECT_MISMATCH = new ErrorCode(1_050_400_308, "来源验收记录与当前项目不一致");
    ErrorCode ACCEPTANCE_FINAL_PROCESS_NOT_READY = new ErrorCode(1_050_400_309, "末道工序尚未完成，不能发起验收");
    ErrorCode ACCEPTANCE_APPLICATION_NOT_EXISTS = new ErrorCode(1_050_400_310, "验收申请不存在");
    ErrorCode ACCEPTANCE_APPLICATION_NOT_ELIGIBLE = new ErrorCode(1_050_400_311, "暂不能申请验收：项目须处于待验收阶段、末道工序已完工且仍有可申请数量；复验还需有效返工来源");
    ErrorCode ACCEPTANCE_APPLICATION_STATUS_INVALID = new ErrorCode(1_050_400_312, "验收申请状态不正确");
    ErrorCode ACCEPTANCE_REINSPECTION_QUANTITY_INVALID = new ErrorCode(1_050_400_319, "复验批次数量必须与返工数量一致");
    ErrorCode ACCEPTANCE_APPLICATION_QUANTITY_INVALID = new ErrorCode(1_050_400_313, "验收申请数量不正确");
    ErrorCode ACCEPTANCE_APPLICATION_REASON_REQUIRED = new ErrorCode(1_050_400_314, "不合格问题和返修要求不能为空");
    ErrorCode ACCEPTANCE_APPLICATION_TEXT_INVALID = new ErrorCode(1_050_400_315, "验收申请文本长度不正确");
    ErrorCode REWORK_RECORD_NOT_EXISTS = new ErrorCode(1_050_400_400, "返修记录不存在");
    ErrorCode REWORK_RECORD_NO_DUPLICATE = new ErrorCode(1_050_400_401, "返修单号已存在");
    ErrorCode REWORK_STATUS_INVALID = new ErrorCode(1_050_400_402, "返修状态不正确");
    ErrorCode REWORK_ROUND_INVALID = new ErrorCode(1_050_400_403, "返修轮次不正确");
    ErrorCode STOCK_BALANCE_NOT_EXISTS = new ErrorCode(1_050_400_500, "库存余额不存在");
    ErrorCode STOCK_BALANCE_DUPLICATE = new ErrorCode(1_050_400_501, "库存余额记录已存在");
    ErrorCode STOCK_LEDGER_IDEMPOTENCY_DUPLICATE = new ErrorCode(1_050_400_502, "库存流水幂等键已存在");
    ErrorCode DELIVERY_SIGNOFF_NOT_EXISTS = new ErrorCode(1_050_400_600, "客户签收记录不存在");
    ErrorCode DELIVERY_SIGNOFF_NO_DUPLICATE = new ErrorCode(1_050_400_601, "客户签收单号已存在");
    ErrorCode DELIVERY_SIGNOFF_STATUS_INVALID = new ErrorCode(1_050_400_602, "客户签收状态不正确");
    ErrorCode WARRANTY_NOT_EXISTS = new ErrorCode(1_050_400_603, "质保记录不存在");
    ErrorCode WARRANTY_SIGNOFF_NOT_EXISTS = new ErrorCode(1_050_400_604, "质保来源签收记录不存在");
    ErrorCode WARRANTY_STATUS_INVALID = new ErrorCode(1_050_400_605, "质保状态不允许该操作");
    ErrorCode WARRANTY_PERSISTENCE_FAILED = new ErrorCode(1_050_400_606, "质保记录写入结果不符合预期");
    ErrorCode PLAN_APPROVAL_NOT_EXISTS = new ErrorCode(1_050_400_700, "计划审批单不存在");
    ErrorCode PLAN_APPROVAL_NO_DUPLICATE = new ErrorCode(1_050_400_701, "计划名称已存在");
    ErrorCode PLAN_APPROVAL_STATUS_INVALID = new ErrorCode(1_050_400_702, "计划审批状态不正确");
    ErrorCode PLAN_APPROVAL_PROCESS_MISSING = new ErrorCode(1_050_400_703, "计划审批流程未配置");
    ErrorCode PLAN_APPROVAL_REASON_REQUIRED = new ErrorCode(1_050_400_704, "计划审批操作原因不能为空");
    ErrorCode PLAN_APPROVAL_REASON_TOO_LONG = new ErrorCode(1_050_400_705, "计划审批操作原因不能超过 500 个字符");
    ErrorCode PLAN_APPROVAL_NODE_ALREADY_PROCESSED = new ErrorCode(1_050_400_706, "计划审批已经过审批节点，不能撤回或取消");
    ErrorCode PLAN_APPROVAL_TYPE_INVALID = new ErrorCode(1_050_400_707, "计划审批创建失败：普通计划仅支持新增外协计划");
    ErrorCode ATTACHMENT_RECORD_NOT_EXISTS = new ErrorCode(1_050_400_800, "附件记录不存在");
    ErrorCode ATTACHMENT_OBJECT_INVALID = new ErrorCode(1_050_400_801, "附件关联对象不正确");
    ErrorCode ATTACHMENT_BIZ_RECORD_NOT_EXISTS = new ErrorCode(1_050_400_802, "附件关联业务记录不存在");
    ErrorCode ATTACHMENT_REASON_REQUIRED = new ErrorCode(1_050_400_803, "附件删除原因不能为空");
    ErrorCode ATTACHMENT_FILE_INVALID = new ErrorCode(1_050_400_804, "附件文件不存在或元数据不匹配");
    ErrorCode OPERATION_LOG_NOT_EXISTS = new ErrorCode(1_050_400_900, "操作日志不存在");
    ErrorCode OPERATION_ACTION_INVALID = new ErrorCode(1_050_400_901, "操作动作不正确");
    ErrorCode PRINT_TEMPLATE_NOT_EXISTS = new ErrorCode(1_050_401_000, "打印模板不存在");
    ErrorCode PRINT_TEMPLATE_CODE_DUPLICATE = new ErrorCode(1_050_401_001, "打印模板编码已存在");
    ErrorCode PRINT_TEMPLATE_STATUS_INVALID = new ErrorCode(1_050_401_002, "打印模板状态不正确");
    ErrorCode PRINT_TEMPLATE_FIELD_INVALID = new ErrorCode(1_050_401_003, "打印模板字段不合法");
    ErrorCode PRINT_OBJECT_NOT_SUPPORTED = new ErrorCode(1_050_401_004, "打印对象不支持");
    ErrorCode PRINT_RECORD_NOT_EXISTS = new ErrorCode(1_050_401_005, "打印业务记录不存在");
    ErrorCode CONTRACT_NOT_EXISTS = new ErrorCode(1_050_401_100, "合同不存在");
    ErrorCode CONTRACT_NO_DUPLICATE = new ErrorCode(1_050_401_101, "合同编号已存在");
    ErrorCode CONTRACT_STATUS_INVALID = new ErrorCode(1_050_401_102, "合同状态不正确");
    ErrorCode CONTRACT_ORDER_ALREADY_BOUND = new ErrorCode(1_050_401_103, "订单已绑定其他合同");
    ErrorCode CONTRACT_CHANGE_REASON_REQUIRED = new ErrorCode(1_050_401_104, "合同变更原因不能为空");
    ErrorCode CONTRACT_NO_INVALID = new ErrorCode(1_050_401_105, "合同编号不能为空或长度超过 64 个字符");
    ErrorCode CONTRACT_FINANCIAL_FIELD_FORBIDDEN =
            new ErrorCode(1_050_401_106, "合同不允许配置或写入财务字段");

    // ========== 质量追溯 1-050-401-200 ==========
    ErrorCode QUALITY_TRACE_CONDITION_INVALID = new ErrorCode(1_050_401_200, "质量追溯条件不能为空");
    ErrorCode QUALITY_TRACE_RELATION_INVALID = new ErrorCode(1_050_401_201, "质量追溯事实关联不正确");
    ErrorCode QUALITY_TRACE_RESULT_TOO_LARGE = new ErrorCode(1_050_401_202, "质量追溯事实数量超过单次查询上限");

    // ========== 项目外协 1-050-402-000 ==========
    ErrorCode OUTSOURCING_VENDOR_NOT_EXISTS = new ErrorCode(1_050_402_000, "外协供应商不存在");
    ErrorCode OUTSOURCING_VENDOR_CODE_DUPLICATE = new ErrorCode(1_050_402_001, "外协供应商编码已存在");
    ErrorCode OUTSOURCING_VENDOR_STATUS_INVALID = new ErrorCode(1_050_402_002, "外协供应商状态不正确");
    ErrorCode OUTSOURCING_VENDOR_DISABLED = new ErrorCode(1_050_402_003, "外协供应商已停用");
    ErrorCode OUTSOURCING_VENDOR_REFERENCED = new ErrorCode(1_050_402_004, "外协供应商已被订单引用");
    ErrorCode OUTSOURCING_ORDER_NOT_EXISTS = new ErrorCode(1_050_402_005, "外协订单不存在");
    ErrorCode OUTSOURCING_ORDER_NO_DUPLICATE = new ErrorCode(1_050_402_006, "外协订单编号已存在");
    ErrorCode OUTSOURCING_ORDER_STATUS_INVALID = new ErrorCode(1_050_402_007, "外协订单状态不正确");
    ErrorCode OUTSOURCING_ORDER_ITEM_NOT_EXISTS = new ErrorCode(1_050_402_008, "外协订单明细不存在");
    ErrorCode OUTSOURCING_ORDER_ITEM_INVALID = new ErrorCode(1_050_402_009, "外协订单明细不符合业务规则");
    ErrorCode OUTSOURCING_ISSUE_NOT_EXISTS = new ErrorCode(1_050_402_010, "外协发料单不存在");
    ErrorCode OUTSOURCING_ISSUE_NO_DUPLICATE = new ErrorCode(1_050_402_011, "外协发料单编号已存在");
    ErrorCode OUTSOURCING_ISSUE_STATUS_INVALID = new ErrorCode(1_050_402_012, "外协发料单状态不正确");
    ErrorCode OUTSOURCING_RECEIPT_NOT_EXISTS = new ErrorCode(1_050_402_013, "外协收货单不存在");
    ErrorCode OUTSOURCING_RECEIPT_NO_DUPLICATE = new ErrorCode(1_050_402_014, "外协收货单编号已存在");
    ErrorCode OUTSOURCING_RECEIPT_STATUS_INVALID = new ErrorCode(1_050_402_015, "外协收货单状态不正确");
    ErrorCode OUTSOURCING_RECONCILIATION_NOT_EXISTS = new ErrorCode(1_050_402_016, "外协对账单不存在");
    ErrorCode OUTSOURCING_RECONCILIATION_NO_DUPLICATE = new ErrorCode(1_050_402_017, "外协对账单编号已存在");
    ErrorCode OUTSOURCING_RECONCILIATION_STATUS_INVALID = new ErrorCode(1_050_402_018, "外协对账单状态不正确");
    ErrorCode OUTSOURCING_QUANTITY_INVALID = new ErrorCode(1_050_402_019, "外协数量必须大于零且精度正确");
    ErrorCode OUTSOURCING_QUANTITY_EXCEEDED = new ErrorCode(1_050_402_020, "外协数量超过可处理数量");
    ErrorCode OUTSOURCING_QUANTITY_NOT_BALANCED = new ErrorCode(1_050_402_021, "外协数量关系不平衡");
    ErrorCode OUTSOURCING_STOCK_NOT_ENOUGH = new ErrorCode(1_050_402_022, "外协库存不足");
    ErrorCode OUTSOURCING_IDEMPOTENCY_CONFLICT = new ErrorCode(1_050_402_023, "外协幂等键对应的请求内容不一致");
    ErrorCode OUTSOURCING_IDEMPOTENCY_IN_PROGRESS = new ErrorCode(1_050_402_024, "外协请求正在处理中");
    ErrorCode OUTSOURCING_PLAN_INVALID = new ErrorCode(1_050_402_025, "外协计划类型或项目不正确");
    ErrorCode OUTSOURCING_PLAN_NOT_APPROVED = new ErrorCode(1_050_402_026, "外协计划尚未审批通过");
    ErrorCode OUTSOURCING_WAREHOUSE_INVALID = new ErrorCode(1_050_402_027, "外协仓库不正确");
    ErrorCode OUTSOURCING_SETTLEMENT_INVALID = new ErrorCode(1_050_402_028, "外协结算依据或结算数量不正确");
    ErrorCode OUTSOURCING_SETTLEMENT_NOT_BALANCED = new ErrorCode(1_050_402_029, "外协结算金额不平衡");
    ErrorCode OUTSOURCING_REVERSAL_ORDER_INVALID = new ErrorCode(1_050_402_030, "外协反冲顺序不正确");
    ErrorCode OUTSOURCING_REVERSE_SOURCE_NOT_EXISTS = new ErrorCode(1_050_402_031, "外协反冲来源流水不存在");
    ErrorCode OUTSOURCING_REVERSAL_STOCK_NOT_ENOUGH = new ErrorCode(1_050_402_032, "外协反冲库存不足");
    ErrorCode OUTSOURCING_PERSISTENCE_FAILED = new ErrorCode(1_050_402_033, "外协数据写入结果不符合预期");

    // ========== 项目仓库 1-050-403-000 ==========
    ErrorCode WAREHOUSE_NOT_EXISTS = new ErrorCode(1_050_403_000, "{}失败：仓库不存在或不属于当前租户");
    ErrorCode WAREHOUSE_DISABLED = new ErrorCode(1_050_403_001, "{}失败：仓库已停用，不能办理本次业务");
    ErrorCode WAREHOUSE_PARAMETER_INVALID = new ErrorCode(1_050_403_002, "{}失败：{}");
    ErrorCode WAREHOUSE_SAVE_FAILED = new ErrorCode(1_050_403_003, "{}失败：仓库档案保存失败，请联系管理员");
    ErrorCode WAREHOUSE_QUERY_FAILED = new ErrorCode(1_050_403_004, "{}失败：仓库档案读取失败，请联系管理员");

    // ========== AI 1-050-900-000 ==========
    ErrorCode AI_TASK_NOT_EXISTS = new ErrorCode(1_050_900_000, "AI 分析任务不存在");
    ErrorCode AI_TASK_STATUS_INVALID = new ErrorCode(1_050_900_001, "AI 分析任务状态不正确");
    ErrorCode AI_RESULT_NOT_EXISTS = new ErrorCode(1_050_900_002, "AI 分析结果不存在");
    ErrorCode AI_FEEDBACK_TYPE_INVALID = new ErrorCode(1_050_900_003, "AI 反馈类型不正确");

    ErrorCode AI_VECTOR_EMBEDDING_INVALID = new ErrorCode(1_050_900_004, "AI vector embedding is invalid");
    ErrorCode AI_VECTOR_SEARCH_LIMIT_INVALID = new ErrorCode(1_050_900_005, "AI vector search limit is invalid");
    ErrorCode AI_RULE_NOT_EXISTS = new ErrorCode(1_050_900_006, "AI rule does not exist");
    ErrorCode AI_RULE_CODE_DUPLICATE = new ErrorCode(1_050_900_007, "AI rule code already exists");
    ErrorCode AI_RULE_CONFIG_INVALID = new ErrorCode(1_050_900_008, "AI rule config is invalid");
    ErrorCode AI_RULE_VERSION_CONFLICT = new ErrorCode(1_050_900_009, "AI rule version conflict");
    ErrorCode AI_QWEN_CREDENTIAL_EMBEDDING_TEST_FAILED = new ErrorCode(1_050_900_012, "Qwen 向量服务验证失败：{}");
    ErrorCode AI_QWEN_CREDENTIAL_CHAT_TEST_FAILED = new ErrorCode(1_050_900_013, "Qwen 对话服务验证失败：{}");
    ErrorCode AI_QWEN_CREDENTIAL_INVALID = new ErrorCode(1_050_900_016, "Qwen 凭据或 API Host 格式不正确");
    ErrorCode AI_QWEN_CREDENTIAL_PERSISTENCE_FAILED = new ErrorCode(1_050_900_017, "Qwen 凭据保存失败");

}
