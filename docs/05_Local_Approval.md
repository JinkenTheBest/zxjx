# 05 系统内审批流与申请单版本设计

## 5.1 审批范围

第一版只审批两类单据：

```text
MATERIAL_APPLY  领料申请
EXPENSE_APPLY   费用申请
```

审批在系统内完成，不调用钉钉。

## 5.2 申请单状态

```text
DRAFT        草稿，未发起 BPM
PROCESSING   审批中，BPM 流程进行中
REJECTED     已驳回，当前版本流程结束
CANCELED     已取消/撤回，当前版本流程结束
SUPERSEDED   已被新版本替代
CONFIRMED    已确认，BPM 最终节点已通过
```

状态流转：

```text
DRAFT -> PROCESSING -> CONFIRMED
             ↓
          REJECTED

PROCESSING -> CANCELED -> SUPERSEDED，前提是创建并提交新版本
```

说明：

1. 采购确认、财务确认是 BPM 流程内的审批节点，不是流程外确认接口。
2. 对领料申请，采购节点通过后，且流程无后续节点时，单据进入 `CONFIRMED`。
3. 对费用申请，财务节点通过后，且流程无后续节点时，单据进入 `CONFIRMED`。
4. 同一个申请单版本只能发起一次 BPM 流程。

## 5.3 版本机制

申请单使用版本链：

```text
root_apply_id    版本链根 ID
parent_apply_id  上一版本 ID
version_no       1、2、3
latest_flag      是否最新版本
```

示例：

```text
A001 V1：PROCESSING
  ↓ 申请人申请变更
A001 V1：CANCELED / SUPERSEDED, latest_flag=0
A001 V2：PROCESSING, latest_flag=1
```

规则：

1. 草稿可以原地修改。
2. 提交后进入 BPM 的版本不能原地修改，也不能再次提交。
3. 审批中如需变更，必须先撤回/取消当前 BPM 流程。
4. 撤回/取消后，旧版本退出审批流程并标记非最新，再复制生成新版本。
5. 新版本必须重新发起 BPM 流程。
6. 已确认单据第一版不允许变更。

## 5.4 审批配置

审批流程表：

```text
approval_flow
  flow_code
  flow_name
  biz_type
  status
```

审批节点表：

```text
approval_flow_step
  flow_id
  step_no
  step_name
  approver_type
  approver_role_id
  approver_user_id
  approval_mode
  amount_min
  amount_max
  reject_to
  required_flag
```

审批人类型：

| 类型 | 含义 |
|---|---|
| DEPT_MANAGER | 申请人所在部门负责人 |
| PROJECT_OWNER | 项目负责人 |
| PROCESS_OWNER | 工序负责人 |
| FIXED_ROLE | 指定角色用户 |
| FIXED_USER | 指定用户 |

审批模式：

| 模式 | 含义 |
|---|---|
| ANY | 多个审批人任意一人通过即可 |
| ALL | 多个审批人全部通过 |

## 5.5 领料审批建议

```text
发起人提交领料申请
  ↓
车间主管审批
  ↓
生产部确认
  ↓
采购确认
  ↓
完成
```

对应配置：

| step_no | step_name | approver_type |
|---|---|---|
| 1 | 车间主管审批 | DEPT_MANAGER |
| 2 | 生产部确认 | FIXED_ROLE: PROD_ADMIN |
| 3 | 采购确认 | FIXED_ROLE: PURCHASE |

## 5.6 费用审批建议

```text
发起人提交费用申请
  ↓
车间主管审批
  ↓
生产部确认
  ↓
财务确认
  ↓
完成
```

对应配置：

| step_no | step_name | approver_type |
|---|---|---|
| 1 | 车间主管审批 | DEPT_MANAGER |
| 2 | 生产部确认 | FIXED_ROLE: PROD_ADMIN |
| 3 | 财务确认 | FIXED_ROLE: FINANCE |

## 5.7 审批实例生成逻辑

提交申请时：

```text
1. 校验申请单状态是 DRAFT 或 REJECTED。
2. 校验申请明细不为空。
3. 计算 total_amount。
4. 根据 apply_type 找到启用的 approval_flow。
5. 生成 approval_instance。
6. 找到第一个有效审批节点。
7. 按审批人规则生成 approval_task。
8. 将 apply.status 更新为 PROCESSING。
9. 如果该版本已经发起过 BPM，禁止再次提交。
```

## 5.8 审批通过逻辑

审批人点击通过时：

```text
1. 校验当前用户是 approval_task.approver_user_id。
2. 校验 task.status = PENDING。
3. 更新当前 task 为 APPROVED。
4. 判断当前 step 是否完成：
   - ANY：任意一个 APPROVED 即完成，同时取消其它 PENDING。
   - ALL：全部 APPROVED 才完成。
5. 如果还有下一步，生成下一步任务。
6. 如果没有下一步，instance.status = APPROVED，apply.status = CONFIRMED。
```

## 5.9 审批驳回逻辑

审批人点击驳回时：

```text
1. 校验当前用户是待办审批人。
2. 更新当前 task = REJECTED。
3. 取消同实例其它 PENDING 任务。
4. instance.status = REJECTED。
5. apply.status = REJECTED。
6. 当前版本不能再次提交；如需修改，复制生成新版本后重新发起 BPM。
```

第一版驳回统一回到申请人，由申请人复制为新版本后修改并重新提交；不做“驳回到上一节点”。

## 5.10 采购/财务确认

采购/财务确认属于 BPM 流程内节点。

领料申请：采购人员在 BPM 待办中审批通过采购确认节点。

费用申请：财务人员在 BPM 待办中审批通过财务确认节点。

节点处理必须校验：

```text
apply.status = PROCESSING
当前用户有 PURCHASE 或 FINANCE 角色
apply_type 与角色匹配
当前用户是该 BPM 待办处理人
```

禁止新增 `/confirm` 之类流程外确认接口。

## 5.11 并发控制

为避免重复审批：

- `approval_task` 更新时必须带状态条件：`WHERE id=? AND status='PENDING'`。
- 更新影响行数为 0 时返回状态冲突。
- 审批动作必须放在事务中。
- 申请单提交、变更、审批都建议记录操作日志。
