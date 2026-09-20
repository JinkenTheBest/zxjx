# 报工工时数量进入成本台账设计

## 目标

报工产生或修改时，在项目成本台账中保留可追溯的人工工时数量，但不计算人工成本金额，不影响成本金额、利润或 AI 金额分析，也不改变库存。

## 数据模型

- `project_work_report.completed_qty DECIMAL(18,4) NULL`：报工完成数量。
- `project_cost_ledger.work_hours DECIMAL(18,4) NULL`：人工工时数量。
- 人工报工台账行固定使用：
  - `source_type = work_report`
  - `source_id = workReportId`
  - `cost_type = labor`
  - `amount = 0.00`
  - `work_hours = workReport.workHours`
  - `idempotency_key = work_report:<workReportId>`
- 其他成本类型的 `work_hours` 必须为空，避免把材料、费用或外协金额误解释为工时。

## 领域边界

- 报工服务只调用成本台账领域服务，不直接查询或更新 `ProjectCostLedgerMapper`。
- 成本台账领域服务负责新增、幂等回读和报工编辑后的工时同步。
- 报工、工序进度、项目进度、操作日志和工时台账处于同一事务；任一失败全部回滚。
- 不调用库存服务，不产生库存流水。

## 确定性规则

- `workHours` 必须为大于 0 的十进制数，保持现有精度校验。
- `completedQty` 使用 `DECIMAL(18,4)`，不得为负数。
- 同一 `requestId` 重放不得产生第二条工时台账。
- 同一报工编辑只更新既有工时台账的 `work_hours` 和发生日期，不新增重复行。
- 人工工时台账的 `amount` 必须始终为 `0.00`；任何非零值都应显性拒绝。
- 成本金额汇总、利润和 AI 成本金额分析继续只汇总 `amount`，因此人工工时数量不进入金额计算。

## 接口与手验

- 报工新增/编辑/详情返回 `completedQty`。
- 成本台账查询返回 `workHours`，人工行可看到工时数量和金额 `0.00`。
- 手验必须证明：报工新增、重放、编辑、失败回滚、Long ID、BigDecimal 精度、金额汇总不变、库存流水为零。

## 明确不做

- 不新增人员、部门或统一人工费率。
- 不把工时换算成人工成本金额。
- 不改库存，不新增自然语言或 AI 推算逻辑。
