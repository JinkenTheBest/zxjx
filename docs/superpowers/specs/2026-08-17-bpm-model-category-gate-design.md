# BPM 模型分类门禁与部署恢复设计

**状态：** 已获产品确认
**适用任务：** `BE-P2-001-R2-F-CATEGORY-GATE`
**权威基线：** `4fed0de984b1a7d8d1d59678714837ea926d192b`

## 1. 背景与目标

计划审批首节点状态机、Controller 和 PC 交互已经集成并部署，但 A 租户首次正式准备 BPM 模型时，请求未携带 `category`：模型创建成功，部署随后在写入 `bpm_process_definition_info.category` 时触发 MySQL `NOT NULL` 约束并返回通用 `code=500`。B 租户尚未执行。

本包只解决这一条部署前置链：

- 为 A、B 两个租户各创建或复用一个正式 BPM 分类。
- 通过正式模型更新接口给 A 的既有残留模型补上分类，保留其余模型字段和 BPMN 不变。
- B 创建模型时从一开始携带分类。
- 后端模型保存契约把分类设为必填，缺失、空串或纯空白在入口返回参数错误，不再进入 Flowable/数据库后才变成 500。
- 修复、独立审核和热部署完成后，每租户只允许一次部署调用；部署成功后再恢复计划审批 HTTP/UI E3。

本包不修改“首个真实审批节点完成后永久禁止撤回/取消”的既有规则，不修改流程节点、角色映射或计划审批业务状态机。

## 2. 分类契约

两个租户使用相同的分类业务属性，但各自在自己的租户数据边界内通过正式 API 创建：

| 字段 | 固定值 |
|---|---|
| `name` | `项目审批` |
| `code` | `project_approval` |
| `description` | `项目审批流程` |
| `status` | `0`（启用） |
| `sort` | `0` |

分类由 `code` 唯一识别。执行前必须完整查询当前租户分类：

- 没有 `project_approval`：正式调用 `/bpm/category/create` 一次，并回读校验全部固定字段。
- 恰有一条且全部固定字段一致：复用，不重复创建或更新。
- 同 code 多条、同名异 code、字段不一致、停用或响应无法证明完整性：立即失败，不自动改写已有分类。

分类创建和查询必须使用当前租户的 fresh tenant-admin 会话。禁止复用其它租户会话、修改 tenant header、直写数据库或把分类做成共享全局记录。

## 3. 后端保存契约

`BpmModelSaveReqVO.category` 同时用于模型创建和更新，调整为：

- OpenAPI `requiredMode = REQUIRED`。
- Bean Validation 使用非空白约束，`null`、`""` 和纯空白全部返回现有统一参数错误语义。
- 参数校验必须发生在 Controller 调用 `BpmModelService` 之前；拒绝路径不得创建、更新或部署 Flowable 模型。

本包不在 `BpmModelServiceImpl` 反向注入 `BpmCategoryService`。当前 `BpmCategoryServiceImpl` 已依赖 `BpmModelService` 做删除守卫，反向依赖会形成循环。分类存在性和启用状态由正式分类 API 与部署工装在写模型前确定性校验；产品 PC 页面继续使用启用分类下拉框。任意非空但不存在的分类 code 是否需要成为通用模型领域约束，属于独立后续设计，不在本次故障恢复中扩大。

数据库结构保持 `bpm_process_definition_info.category VARCHAR(64) NOT NULL`，不增加默认值、不改为可空，也不通过数据库兼容迁移掩盖非法模型。

## 4. A/B 模型恢复流程

### 4.1 共用前置

每个租户按 A 后 B 串行执行：

1. fresh tenant-admin 登录并核对本人、租户、启用状态和所需权限。
2. 查询并创建或复用固定分类，回读确认。
3. 完整查询目标 key=`project_plan_approval` 的模型和流程定义。
4. 权威 BPMN 使用已冻结副本，三类候选角色 token 替换后做规范化精确比较。

所需权限至少包括分类查询/创建、模型查询/创建/更新/部署、流程定义查询。缺少任一实际调用所需权限即失败，不临时扩大账号权限。

### 4.2 A 租户残留模型

A 当前存在一个未部署模型 `834d22de-97f8-11f1-9245-ea54f68c280d`，分类为空，目标流程定义不存在。恢复步骤固定为：

1. 通过 `/bpm/model/get` 重新读取模型，确认 id、key、name、类型、可见性、管理员、发起范围、表单元信息、BPMN 及其它保存字段均可完整取得。
2. 以本次 GET 数据构造完整更新载荷，只把 `category` 从空值改为 `project_approval`。
3. 正式调用 `/bpm/model/update` 一次。
4. 再次 GET，断言除 category 外所有业务字段不变，BPMN 规范化后与更新前及权威副本一致。

不得删除并重建 A 模型，不得调用 deprecated `/bpm/model/update-bpmn`，不得只发送 id/category 的不完整更新载荷。

### 4.3 B 租户新模型

B 当前目标模型和定义均不存在。确认双缺失后，使用完整权威载荷调用 `/bpm/model/create` 一次，创建时直接携带 `category=project_approval`。创建后必须回读并校验模型字段、角色替换、分类和 BPMN；出现同 key 模型、定义或无法证明的响应时停止，不创建第二个模型。

## 5. 部署与失败处理

只有以下条件同时满足，才进入部署：

- 后端必填校验已通过测试、独立审核并热部署到当前本地 server。
- A/B 分类回读完全匹配固定契约。
- A 模型更新或 B 模型创建后的字段与 BPMN 校验通过。
- 当前租户目标流程定义仍不存在。

部署顺序为 A 后 B，每租户在修复后只调用 `/bpm/model/deploy` 一次。禁止同一执行中自动重试。

每一步都原子写入脱敏 checkpoint，状态至少区分 `not-run`、`reused`、`created`、`updated`、`deployed`、`failed`。任一租户失败时：

- 立即停止，不继续后续租户。
- 不删除分类或模型，不回退到空 category，不恢复角色，不停用 A/B。
- 保留已发生的正式写入和精确 HTTP/CommonResult 证据，等待协调只读复核。
- 主失败与 logout 失败分别记录，logout 失败不得覆盖主失败。

成功后必须查询模型和流程定义并证明：definition key/name/modelId/category 正确，最高版本唯一且启用，模型 XML 与已部署 definition XML 均与权威替换后 BPMN 规范化一致。

## 6. 测试与验收

### 6.1 后端自动化

- `BpmModelSaveReqVO` 对 create/update 的 `category=null`、空串、纯空白均产生参数错误。
- 无效请求不得调用 `BpmModelService.createModel/updateModel`。
- 合法 `project_approval` 请求保持原 Controller 委托语义。
- 运行 BPM 模型 Controller/Service 相关回归与 `yudao-module-bpm` clean compile。

### 6.2 部署工装离线门禁

- 分类空列表进入 create；完全匹配进入 reuse；重复或字段不一致 fail-loud。
- A 只允许完整 GET 快照上单字段 category 变化；其它字段或 BPMN 漂移失败。
- B 只在 model/definition 双缺失时 create。
- 每租户 deploy 调用上限为 1；部分失败保持可判定 checkpoint，B 未运行必须显式记录。
- 输出不得包含 username、password、token、header 或 cookie。

### 6.3 真实运行门禁

- 本机 `127.0.0.1:8080` 与 `48080` 健康；server revision/digest 与新后端提交一致；MySQL/Redis/pgvector 身份不变。
- A/B 使用独立 fresh tenant-admin 会话，分类、模型、定义全部通过正式 API 读写和回读。
- 两租户部署均成功且定义启用后，才写 `READY_FOR_PLAN_E3`。
- 随后执行既有计划审批矩阵：DRAFT 取消、未过真实节点的 SUBMITTED/PROCESSING 撤回、首真实 UserTask 后永久拒绝、终态/重复/权限/原因长度/并发零副作用，以及 PC 按钮和错误恢复。

## 7. 明确不做

- 不修改审批节点、候选角色 token、首节点 marker 或取消/撤回状态机。
- 不创建计划审批业务 fixture，直到两租户定义部署并通过 READY 门禁。
- 不修改数据库 category 列的非空约束，不增加默认分类，不直写 Flowable/BPM 表。
- 不删除 A 残留模型，不自动回滚正式 API 已产生的分类或模型写入。
- 不把 BPM 凭据写入配置文件；继续使用仓库外 handoff 的 fresh 正式登录。
- 不处理 AI、Qwen、费用/领料撤回、PC 类型债务或其它 UI 优化。

## 8. 实施顺序

1. `BE-P2-001-R2-F`：后端模型 category 非空白契约与真实 Controller 行为测试。
2. 独立规格/安全复审与协调验证；通过后 server-only 热部署。
3. `QA-BE-P2-001-R2-E3-BPM-READY-R7`：仓外工装修订、机械复审、安全终审。
4. 正式执行 A 分类创建/模型更新/单次部署，再执行 B 分类创建/模型创建/单次部署。
5. 定义 READY 后执行计划审批 API 与 PC UI E3；完成后按既有恢复快照恢复角色、停用 A/B，并精确报告业务 fixture 残留。
