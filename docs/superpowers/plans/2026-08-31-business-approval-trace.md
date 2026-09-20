# MAT-045 业务审批轨迹 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. 任务状态只维护在 `docs/MANUAL_ACCEPTANCE_TASKS.md`。

**Goal:** PC/H5 所有既有业务审核入口展示真实节点、状态、处理人、时间和意见。

**Architecture:** 在项目审批领域新增只读 BPM 查询，按业务单据现有详情权限取关联实例，复用 BPM 节点组装，不修改原生 BPM。业务确认用现有响应/日志中的真实记录，分别标明关联审批和本单确认；页面只负责渲染，不推导审批业务规则。

**Tech Stack:** Java/Spring、Flowable 既有服务、Vue3/Element Plus/Vant、现有日期工具。

## 约束和批次

用户已批准设计并要求直接实施。保留工作树原有改动，不另建隔离工作树以免脱离正在手验的 Vite 源码；不得提交其他人的改动。仓库要求独立写集并行优先于技能的串行建议。每批最多12源文件，失败修订最多2轮。回归用例先写；用户保留手验，本轮不自行执行业务写入测试，未运行用例必须注明。静态命令在宿主执行。

## A. BPM 后端契约（新文件，不与名称响应改造冲突）

Files（以下 Java 路径前缀为 `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/`）：
- Create: `controller/admin/approval/ProjectApprovalTraceController.java`
- Create: `controller/admin/approval/vo/ProjectApprovalTraceRespVO.java`
- Create: `service/approval/ProjectApprovalTraceService.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApprovalTraceServiceTest.java`

- [ ] 先编写真实服务单测：空实例不调用 BPM；费用/领料我的申请走本人查询；普通详情走原校验；历史记录只用该记录实例；外协取关联计划并验证同项目；BPM异常向外抛。
- [ ] 固定只读接口，参数仅 `id`，不接收 processInstanceId、processVariables 或 my 标记：

```text
GET /project/approval/trace/cost-apply                 project:cost-apply:query
GET /project/approval/trace/material-requisition       project:material-requisition:query
GET /project/approval/trace/plan-approval               project:plan-approval:query
GET /project/approval/trace/outsourcing-order           project:outsourcing-order:query
GET /project/approval/trace/my-cost-apply               已登录 + getMyCostApply
GET /project/approval/trace/my-material-requisition     已登录 + getMyMaterialRequisition
```

- [ ] 响应仅返回展示字段，不返回完整 BPM 详情中的变量、操作任务和AI：

```java
@Data
public class ProjectApprovalTraceRespVO {
    private boolean started;
    private String sourceType;
    private String sourceNo;
    private Integer status;
    private List<BpmApprovalDetailRespVO.ActivityNode> activityNodes;
}
```

- [ ] 费用复用 `validateCostApply/getMyCostApply`，领料复用 `validateMaterialRequisition/getMyMaterialRequisition`，计划复用 `validatePlanApproval`；外协复用 `getOrder` 验证存在后，按其 `planApprovalId` 查原可见计划并核对项目相同。不新增数据权限忽略。
- [ ] 空实例 `started=false, activityNodes=[]`；已发起的记录构建仅含服务端实例ID的 `BpmApprovalDetailReqVO`，调用 `getApprovalDetail(userId, reqVO)`，仅复制状态和节点。异常不转为空结果。
- [ ] 规格审核检查全部6路权限和用户/租户边界；质量审核检查无写操作、无反射、无逐节点用户查询、无新巨型服务。

## B. PC 审批展示（与 PC 名称改造共用一个页面责任方）

Files:
- Create: `yudao-ui/yudao-ui-admin-vue3/src/api/project/approvalTrace/index.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectApprovalTracePanel.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue`

- [ ] API只把明确业务类型映射到上述PC接口，query传真实原始字符串ID。
- [ ] 面板契约如下，节点来自服务器；使用递增请求序号防止旧请求覆盖，清空ID时清除旧状态。加载失败单独显示重试，不伪装未发起。

```vue
<ProjectApprovalTracePanel business-type="cost-apply" :business-id="detailData.id" />
```

- [ ] 节点显示中文状态，任务显示 assigneeUser/ownerUser 的真实昵称、各自状态与reason，未生成任务显示 candidateUsers；status=-1 明确“预计”，无候选人显示“处理人待确定”。保留多当前节点，时间调用 formatDisplayDateTime，不显示技术ID。
- [ ] 外协标题/来源单号说明“关联计划审批”。历史版本面板ID随所选记录变化，不复用最新实例。
- [ ] 业务自身确认记录接入既有外协发料/收货/对账、工序交接、技术准备、验收入出库、签收详情；记录各自状态、真实处理人、时间、意见。现有日志补充历史；不能把创建人当审核人。具体路径和字段依据只读入口清单登记到唯一任务表。

## C. H5 审批展示

Files:
- Create: `mobile-h5/src/api/approvalTrace.ts`
- Create: `mobile-h5/src/components/ApprovalTracePanel.vue`
- Modify: `mobile-h5/src/views/ApplyListPage.vue`
- Modify: `mobile-h5/src/views/ApprovalDetailPage.vue`
- Test: `mobile-h5/tests/approvalTracePanel.test.ts`

- [ ] 先写组件回归断言：真实节点名/人名/状态/意见、多任务、候选、预计、无实例空态、失败重试和A→B竞态。
- [ ] 我的申请费用/领料使用专属 my-* 接口，普通业务查询与审批中心的既有操作权限不变。
- [ ] 既有审批详情继续保留按钮和附件；轨迹展示补足候选和预计，不改变其 approve/reject 行为。
- [ ] H5 其它既有审核/确认页面按真实字段显示，缺历史人员/时间显性提示，不生成不存在的移动业务模块。

## D. 核验与运行

- [ ] 使用本机 Vue SFC 编译器检查所有新增/修改模板和脚本，分别请求 PC5173/H55175 Vite模块 HTTP200，错误不得吞掉。
- [ ] 后端由协调会话统一跳过测试编译打包，核对新增只读路由；不并行多份Maven写同一target目录。
- [ ] 单服务更新后端并核对48080健康；不改nginx/MySQL/Redis/pgvector。前端保持Vite热更新。
- [ ] 用户手验：LL226666进度；费用/计划/外协关联计划；业务确认记录；已通过/驳回/撤回/并行/历史版本；无权单据不暴露轨迹。只读核验不代替这些结果。
