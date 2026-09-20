# AI-DESIGN-R2：项目级 Qwen 安全基础规格

> 日期：2026-08-20
> 状态：方案 C 已获批准，作为后续实现的唯一基线
> 本文只定义规格，不在本任务修改业务源码、测试、配置、数据库或前端。

## 1. 决策与范围

本任务采用方案 C：为每个租户建立唯一的 `project_ai_qwen_credential` 凭据记录，由项目域的租户凭据服务负责读写，由 Provider 在每次请求时通过当前租户 Resolver 取得短生命周期的 Qwen 明文。Qwen API key 不再由项目 AI Provider 从环境变量、文件、BPM 配置或通用 `ai_api_key` 取得。

成功标准：

- 凭据按租户隔离，数据库只保存 AES-GCM 密文及非秘密元数据。
- Qwen 明文只在单次请求的内存生命周期内存在，不进入响应、日志、异常、缓存、审计正文、消息、追踪属性或持久化实体。
- 新凭据必须先在无数据库事务的阶段分别验证 embedding 与 chat，验证失败时旧凭据完全不变。
- 写入使用短事务和乐观锁；并发轮换只能有一个版本成功，失败者得到显式冲突。
- 没有配置、凭据停用、主密钥缺失、密文解密失败、租户上下文缺失或版本冲突时 fail-loud，禁止任何隐式回退。
- Dashboard 与 H5 的 AI 洞察接口均必须具有 `project:ai:query`；库存分析和报表分析仍由确定性规则产生，并沿用既有角色与租户数据权限。
- `ProjectAiAnalysisServiceImpl` 在本设计及后续实现中零 diff、零新增职责、零适配代码。

明确批准的非范围：不启用通用 AI 模块，不新增 PC 页面，不新增 H5 页面，不新增 chat 页面，不新增 retry 机制。

## 2. 安全边界与关键不变量

### 2.1 主加密密钥

主加密密钥不是 Qwen 凭据。它只用于保护数据库中的 Qwen 凭据密文，可由平台运行时 secret 管理或 KMS 按 `keyVersion` 提供，不能写入数据库、Git、仓库配置、镜像层、seed、迁移脚本或业务日志。为避免未启用 AI 的租户阻塞整个 server 启动，主密钥采用按需解析：服务启动不强制要求主密钥；只有 rotate 或 Provider 实际使用凭据时，拿不到所需主密钥才 fail-loud 并明确报告“凭据加密密钥不可用”，不得尝试其他来源。

主密钥至少使用 256-bit AES key。`keyVersion` 是外部密钥版本标识，不是 Qwen key 的版本，也不是 Qwen key 本身，不能作为 API 响应字段暴露 KMS 内部引用。密钥轮换只改变后续写入使用的 `keyVersion`；旧记录可在显式迁移流程中重新加密，但不能通过猜测或回退旧配置恢复访问。

### 2.2 加密与指纹

- 明文使用 AES-GCM 加密；每次写入生成新的随机 96-bit nonce，禁止复用 nonce。
- `ciphertext` 包含 GCM authentication tag；认证附加数据（AAD）至少绑定 `tenant_id`、凭据类型 `qwen` 和 `keyVersion`，防止跨租户或跨类型搬移密文。
- `fingerprint` 是不可逆的固定长度摘要，用于显示“已配置”、变更检测和审计关联，不得用于解密。其定义固定为 `HMAC-SHA-256(fingerprintSubKey, canonicalTenantId || 0x00 || apiKey)`：`canonicalTenantId` 是当前租户 ID 的无前导零十进制 UTF-8 字节，`apiKey` 是原始 Qwen key 的 UTF-8 字节，`0x00` 是唯一分隔字节，输出以小写 64 位十六进制保存。`fingerprintSubKey` 使用平台运行时 secret/KMS 派生的独立子密钥；同一 Qwen key 在不同租户下 fingerprint 必须不同。不得把原始 key 或可逆编码当作 fingerprint。
- 解密、认证标签校验、AAD 校验或主密钥解析任一失败，都视为凭据不可用；不得返回旧值、环境值、文件值、BPM 值或通用 `ai_api_key`。

### 2.3 明文生命周期

Qwen 明文只允许存在于更新请求的短暂内存路径和一次 Provider 调用路径。实现应以不可变的临时凭据对象传递，所有可清理的 `char[]`/`byte[]` 工作副本在 `finally` 中清零；不得放入 singleton、缓存、线程本地变量、异步任务载荷、数据库 DO、事件、HTTP 响应、metrics tag、MDC、trace span、SQL 参数日志或异常 message。HTTP 请求解析产生的原始字符串不能被复制到其他长期对象，响应只返回掩码状态与版本元数据。

日志和异常只能记录稳定错误码、租户 ID（按既有脱敏规则）、操作类型、`keyVersion`、fingerprint（如确有审计需要）和上游 HTTP 状态；禁止记录 Authorization header、请求体、密文、nonce、明文、完整上游响应或包含 key 的异常栈文本。

## 3. 数据模型

新增表名固定为 `project_ai_qwen_credential`，每个租户最多一条活动记录：

| 字段 | 类型/约束 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT`，主键 | 采用项目现有主键/序列惯例 |
| `tenant_id` | `BIGINT NOT NULL UNIQUE` | 只能由当前租户上下文写入，禁止接受调用方租户 ID |
| `status` | `TINYINT NOT NULL DEFAULT 1` | 映射现有 `CommonStatusEnum`：`0` 启用、`1` 停用；停用不是回退开关，安全默认停用 |
| `ciphertext` | `VARBINARY`，非空 | AES-GCM 密文和 tag；不返回 API |
| `nonce` | `VARBINARY(12)`，非空 | 每次成功写入随机生成 |
| `key_version` | `VARCHAR(64)`，非空 | 平台 secret/KMS 主密钥版本 |
| `fingerprint` | `CHAR(64)`，非空 | 不可逆 HMAC-SHA-256 摘要 |
| `version` | `BIGINT NOT NULL DEFAULT 0` | 乐观锁版本，成功更新严格加一 |
| `creator` / `updater` | 现有审计字段 | 不写入秘密 |
| `create_time` / `update_time` | 现有审计字段 | 更新时间只反映 DB 成功提交 |
| `deleted` | `BIT/TINYINT`，按现有租户基类与 MySQL 迁移惯例 | 不提供删除 API；唯一租户记录不做物理删除 |

类型必须遵守当前 MySQL/项目迁移惯例：ID 和 `tenant_id` 使用 `BIGINT`，`status` 使用与 `CommonStatusEnum` 对应的 `TINYINT`，`deleted` 使用现有租户基类的 `BIT/TINYINT` 语义，版本使用 `BIGINT`，时间和审计字段沿用现有表定义。数据库必须保留 `tenant_id BIGINT NOT NULL` 唯一约束及非空约束；唯一租户约束与无 delete API 一致。禁止建立按 API key、密文、nonce 或 fingerprint 的跨租户共享记录，禁止把凭据塞入既有 `project_ai_analysis_*` 表或通用 AI key 表。

## 4. API 与权限

### 4.1 独立权限

凭据管理使用独立权限，不复用 `project:ai:query`、`project:ai:analyze`、`project:dashboard:query` 或通用系统配置权限：

- `project:ai-credential:query`：只读凭据状态与元数据。
- `project:ai-credential:update`：新增、轮换、启用或停用当前租户凭据。

Controller 必须使用后端 `@PreAuthorize` 等现有授权机制，前端隐藏按钮不能代替 API 授权。角色 seed 的授予范围必须单独评审；默认不把 update 授给只读、库存或报表角色。

### 4.2 查询

`GET /project/ai/qwen-credential` 返回：

```json
{
  "configured": true,
  "status": 0,
  "fingerprint": "前12位或后12位短指纹",
  "version": 3,
  "updateTime": "2026-08-20T12:00:00"
}
```

查询响应固定使用 `status`、`configured`、`fingerprint`、`version`、`updateTime` 字段；`updateTime` 匹配项目现有 VO 命名。API 可只返回完整 DB fingerprint 的前 12 位或后 12 位短指纹。不得返回 `keyVersion`、KMS 内部引用、`apiKey`、密文、nonce、AAD 或上游验证内容。未配置时返回 `configured=false`、`status=1`、`version=0`，其他秘密字段为空或省略。

### 4.3 轮换

`PUT /project/ai/qwen-credential/rotate` 请求只接受当前租户的：

```json
{
  "apiKey": "短暂请求明文，仅在更新路径使用",
  "expectedVersion": 3
}
```

`apiKey` 必填且不能为空白；请求不得含 `tenantId`，也不允许空 key 隐式复用旧 key。无记录时 `expectedVersion=0`，embedding/chat 验证成功后创建记录并以 `status=0` 启用；已有记录时必须精确匹配当前版本，验证成功后轮换密文并保持/设置 `status=0`。该接口不接受 status 字段，不承担停用。写入必须是条件插入或条件更新，受影响行数必须为 1；成功响应只返回新的 metadata 和 `version`。

### 4.4 启停状态

`PUT /project/ai/qwen-credential/status` 请求只接受当前租户的：

```json
{
  "status": 1,
  "expectedVersion": 3
}
```

`status` 只允许 `CommonStatusEnum` 的 `0`（启用）或 `1`（停用），请求不得接收 `apiKey`。该接口只对已有记录做启停；当前租户无记录时返回显性的“Qwen 凭据不存在”，不得创建空记录、调用旧配置或隐式复用 key。启用已有记录不重新接收 key，但 Provider 仍必须按当前租户解密并在解密/上游使用阶段 fail-loud。状态写入必须带 `tenant_id + expectedVersion` 条件，受影响行数必须为 1；失败不改变旧行。

错误必须有稳定业务错误码：未授权、租户上下文缺失、凭据不存在、输入为空、embedding 验证失败、chat 验证失败、平台密钥缺失、加解密失败、乐观锁冲突分别显性区分；错误文本不得拼接 API key、Authorization、上游原文或请求 JSON。

## 5. 数据流与组件职责

1. 请求进入 Controller；安全上下文提供当前用户和当前租户，Controller 先做独立权限校验。
2. 应用服务从 `TenantContext`/现有租户 Resolver 取得租户 ID，忽略 body、query、header 中可能伪造的租户字段，并按 `tenant_id` 查询唯一记录。
3. 更新请求的候选明文只传给临时 `QwenCredentialMaterial`。候选凭据在无数据库事务的 preflight 阶段分别调用 embedding 和 chat，使用固定、无业务数据的探针文本，校验 HTTP 状态、响应结构、非空回答及既有向量维度约束；不做自动重试。
4. 两个探针都成功后，应用服务从平台 secret/KMS 取得当前主密钥，生成新 nonce、AES-GCM 密文、AAD、`keyVersion` 和按租户绑定的 fingerprint。
5. 进入短数据库事务：rotate 按 `tenant_id + expectedVersion` 条件插入或更新并写 `status=0`；status 接口按 `tenant_id + expectedVersion` 条件更新 status。两者受影响行数必须为 1。成功后提交并返回 metadata；任何失败都显性抛出且旧行不变。
6. Provider 的业务请求每次通过当前租户 Resolver 读取 `project_ai_qwen_credential`，要求 `status=0`，在内存中解密并立即调用 Qwen；不在 Provider 构造器注入单一全局 API key，不跨请求缓存凭据。
7. Provider 对 embedding/chat 的上游错误做脱敏映射，既不回显请求头，也不把上游 body 直接放入异常。返回结果仅是业务所需的向量或回答。
8. 请求结束时清理可清理的明文副本；审计只记录操作结果、版本变化、指纹变化和错误码，不记录秘密。

库存、报表和规则分析的数据流保持现状：业务数据先按既有租户和角色数据权限查询，再由确定性阈值、排序、聚合和规则引擎计算。Qwen 不参与库存数量、库存告警阈值、报表金额、权限判定或状态机决策。

## 6. 轮换、停用与失败策略

### 6.1 轮换原子性

轮换必须遵守“先验证、后短事务写入”：

- embedding 或 chat 任一验证失败：返回对应错误码，旧 `ciphertext`、`nonce`、`fingerprint`、`keyVersion`、`status` 和 `version` 全部不变。
- KMS 主密钥不可用、加密失败或短事务提交失败：旧值不变；不得报告成功。
- 条件更新受影响行数为 0：返回乐观锁冲突，旧值不变；客户端必须重新查询后再决定是否重试，服务端不自动重试。
- 数据库提交成功后才更新审计时间和版本；不能先改内存缓存再写库。

### 6.2 无配置、停用、解密失败

以下任一状态直接 fail-loud：

- 当前租户没有 `project_ai_qwen_credential` 记录；
- 记录不存在有效密文或 `status=1`；
- 当前租户上下文缺失或非法；
- 主密钥/`keyVersion` 缺失；
- AES-GCM tag/AAD 校验失败、密文损坏或解密失败；
- Provider 上游验证失败或响应不符合契约。

上述状态禁止回退到环境变量、文件、BPM 配置、Spring configtree 中的 Qwen API key、`DASHSCOPE_API_KEY`、`QWEN_API_KEY` 或 generic `ai_api_key`。如果旧代码仍暴露这些来源，后续实现必须先移除其作为项目 Qwen credential 的运行时读取路径；本规格不授权修改其他模块或创建兼容回退层。

### 6.3 并发与租户隔离

两个租户即使使用相同 Qwen key，也必须生成各自的密文、nonce 和 fingerprint 记录。两个并发更新同一租户时，只有期望版本匹配者成功；另一个必须收到冲突而不能覆盖新值。跨租户查询、更新、解密、Provider 调用和审计读取都必须在数据库租户过滤与应用层当前租户校验下失败或返回无权，不能因为调用方传入另一个 `tenantId` 而切换上下文。

## 7. 迁移与发布

迁移只新增 `project_ai_qwen_credential` 表、必要索引和对应的权威数据库迁移入口，必须支持 clean、fresh、upgrade 和重复执行。不得回填任何 API key，不得从环境、文件、BPM 或 `ai_api_key` 自动导入，不得在 seed 或 Git 中放测试/真实秘密。

迁移前应对旧 Qwen 配置做只读盘点并输出脱敏计数；迁移后旧配置即使存在也不能作为项目 Provider 的凭据来源。正式部署所需的主密钥由平台 secret/KMS 在运行时注入，部署检查必须在缺失时 fail-loud；不能把主密钥写入应用配置文件、compose 环境变量、镜像或数据库。

发布顺序：先部署空表和权限迁移，再部署 Resolver/Provider 读取路径，最后由有独立 update 权限的租户管理员逐租户完成验证和写入。未完成配置的租户必须明确显示未配置并保持 AI 调用失败，不得因为发布顺序自动使用全局 key。

## 8. 测试规格

### 8.1 单元与契约测试

- AES-GCM：随机 nonce、tag 校验、AAD/tenant 绑定、`keyVersion` 选择、错误密文 fail-loud；断言数据库与日志中没有明文。
- fingerprint：同一候选 key 可稳定匹配，不可由 fingerprint 解出 key；不同租户隔离其派生上下文。
- Resolver：当前租户命中唯一记录；未配置、停用、租户缺失、主密钥缺失、解密失败均抛明确错误；所有 fallback provider/config/file/BPM/generic key 均被拒绝。
- API：查询不含 secret 字段；update 不接受 tenantId；query/update 权限独立；错误响应不包含 key、Authorization、ciphertext、nonce 或上游 body。
- 轮换：embedding/chat 都成功才写库；任一失败、加密失败、DB 失败、version 冲突都断言旧行逐字段不变。
- 并发：同一 `version` 的两个更新一成功一冲突；两个租户互不影响。
- Provider：每个请求从当前租户 Resolver 取凭据；不在 singleton/cache/thread-local 中保留明文；上游异常做脱敏映射。
- Dashboard/H5：AI 洞察缺 `project:ai:query` 必须 403；具有该权限且同时满足既有 dashboard 权限时才可读；库存/报表接口继续按既有角色与租户规则工作。
- `ProjectAiAnalysisServiceImpl`：规格实现阶段必须有零 diff 守护；不向其中增加凭据解析、Provider 编排或新分析类型。

### 8.2 集成测试

使用真实 MySQL/Redis/应用上下文验证：表结构、唯一租户约束、租户 SQL 过滤、条件更新、事务边界、服务重启后无内存凭据残留，以及旧环境/file/BPM/generic key 存在时仍然 fail-loud。主密钥缺失和损坏密文只在隔离 MySQL/测试环境验证；不得直写共享 DB 制造删除、损坏密文或其他破坏性状态。测试探针不得使用真实生产 key，测试 secret 必须来自仓外临时 secret 管理并在清理时归零。

### 8.3 E3 验收

在本机 `http://127.0.0.1:8080`（后端诊断端口 `48080`）使用两个独立租户和真实角色账号完成：

1. 租户 A 的 credential query/update/轮换正向闭环；租户 B 不能读取或修改 A 的 metadata/凭据。
2. A 的 embedding/chat 验证成功后可调用 Provider；失败的候选 key 不覆盖旧 fingerprint/version。
3. 停用、租户 B 未配置、缺失主密钥或损坏密文均无 env/file/BPM/generic fallback，HTTP/API 错误显性且无秘密泄露；后两类仅在隔离 MySQL/测试环境验证，不直写共享 DB。
4. 同版本并发轮换一成功一冲突；成功版本唯一递增。
5. PC Dashboard 与 H5 洞察账号缺 `project:ai:query` 稳定 403，具备该权限才可读取；不把 UI 按钮隐藏当作证据。
6. 库存与报表的数值、告警、权限和租户隔离仍由确定性既有规则给出，未被 Qwen 或新 AI 模块接管。

E3 证据必须包含脱敏 HTTP 结果、两个租户/角色矩阵、DB 版本与 fingerprint 变化、失败后旧值保持、日志/响应敏感字段扫描结果和精确清理结果；mock 或仅沙箱结果不能冒充真实 E3。

## 9. 明确非目标

- 不把 Qwen API key 放入 `project_ai_analysis_task`、`project_ai_analysis_result`、generic AI credential 表、BPM 表、文件、环境变量、Git 或前端。
- 不从任何 legacy source 自动迁移或回退 Qwen API key。
- 不新增通用 AI 模块，不扩大 `ProjectAiAnalysisServiceImpl`，该文件零 diff。
- 不新增 PC/H5 配置页面、chat 页面、通用对话入口或 retry 机制。
- 不让模型决定库存数量、报表金额、阈值、权限、租户、排序、状态机、幂等或回退策略。
- 不新增仓库/用户/部门 ACL 模型；库存/报表继续使用既有角色与租户权限。
- 不在本规格任务内改业务 Java/Vue、schema、seed、compose 或运行环境；这些只能在本规格获批准后的独立实现任务中按写集拆分。

## 10. 后续实现门禁

任何实现 PR 必须引用本文件并保持写集最小化：凭据表/迁移、凭据领域服务与 Resolver、Provider 适配、独立 Controller/VO、权限 seed、契约/集成/E3 测试分别审查。只要出现明文回显、fallback、跨租户访问、事务包围上游调用、旧值被失败轮换覆盖、dashboard/H5 缺少 `project:ai:query` 或 `ProjectAiAnalysisServiceImpl` 非零 diff，立即拒绝集成。
