# ZXJX Global Development Implementation Plan（历史归档）

> 自 2026-08-20 起，本文件只保留历史执行计划，不再产生、排序或分配当前任务。当前唯一任务明细表、唯一状态源和唯一派工源为 `docs/MANUAL_ACCEPTANCE_TASKS.md`。

> **For agentic workers:** REQUIRED SUB-SKILL: Use `test-driven-development` for implementation and `verification-before-completion` before reporting success. Tasks reuse fixed role sessions; the coordinator performs separate specification and code-quality review passes.

**Goal:** 修复当前审查确认的高风险缺陷，建立可重复隔离环境，并以真实租户、真实账号、真实登录完成权限、CRUD 和 UI 验收。

**Architecture:** 先修复测试环境入口，再并行处理互不重叠的后端完整性、后端权限和前端认证问题。所有实现先写失败测试，再写最小代码；提交经规格审查、质量审查和协调会话集成后，才进入真实用户测试。领域规则保持在领域/应用服务，接口授权保持在后端，前端权限仅作交互辅助。

**Tech Stack:** Java 8、Spring Boot、MyBatis Plus、Flowable、MySQL、Redis、PostgreSQL/pgvector、Vue 3、TypeScript、Vant、Element Plus、Node Test Runner、Vitest、Docker Compose、PowerShell。

---

## 1. 全局执行规则

1. 协调会话：`019fe973-1b83-7ff0-9a97-496072173dbb`。
2. 协调模型固定为 `gpt-5.6-sol / high`；固定实施与测试会话已一次性固定为 `gpt-5.6-luna / high`。
3. 后续给固定执行会话发消息必须携带协调会话 ID，但禁止再次传递或文字提醒 model/thinking 参数。每个已分配任务只在完整完成、确认真实阻塞或发现必须重新分配的新问题时主动回报；任务内部命令、测试、修改、暂存与提交前检查不逐条回报。协调会话不使用定时轮询；每累计收到 5 次任务级最终/阻塞/重分配回报，必须立即重新对齐唯一台账。
4. 实施会话只返回任务状态、提交 SHA、修改文件、RED/GREEN 命令、完整验证结果、发现问题和未验证项。
5. 每个实现提交由协调会话依次执行规格审查和代码质量审查；固定实施会话不得自证审查通过。
6. P1 工作包最多修改 3 个业务文件；测试、迁移和文档可另列。发现必须扩大范围时停止并汇报。
7. 禁止修改或删除现有未跟踪目录 `yudao-ui/yudao-ui-admin-vue3/.vite/`。
8. 禁止在 `ProjectAiAnalysisServiceImpl.java` 新增职责。
9. 禁止使用生产或来源不明环境；当前只允许用户批准的共享开发 Docker。不得停止、重建、清空或替换 MySQL/Redis/pgvector；隔离任务若需清理，只能按本任务 run-id 和 Compose project 精确执行。
10. 不允许以源码字符串断言、mock 或超级管理员 token 代替真实用户测试。
11. 业务源码和业务测试代码只允许固定后端开发、移动前端开发或 PC 前端开发岗位修改；UI/UX 与真实测试岗位只读审查、取证和汇报。
12. 固定执行会话不得向用户请求工具审批或权限升级；使用已配置的 `approval_policy=never` 与全权限默认环境直接执行。旧回合若残留审批状态，只能在同一固定会话新回合重试同一精确操作，授权不扩大任务范围或破坏性操作范围。
13. 环境与 DevOps 岗位只允许修改 Compose、隔离环境脚本和环境门禁测试，不得修改前后端业务源码。
14. 每次开始新任务、继续任务或处理执行会话回报前，协调会话与固定执行会话必须重新阅读 `AGENTS.md`、`docs/08_Development_Rules.md`、`docs/PROJECT_LEDGER.md` 和本计划。
15. 固定会话返回缺口后，协调会话只能先做只读证据核验和影响分析，并单独向用户说明事实、产品口径冲突、修改建议和影响。用户明确确认前，禁止写入候选区、台账或计划，禁止分配修改任务，禁止协调会话自行决定产品需求。
16. 用户确认需要处理后，才允许创建正式台账 ID、责任会话、范围和验收门禁；执行岗位不得自行扩大任务。
17. 真实验收整轮只允许一个引导超管账号；它通过系统功能创建全部租户、角色和普通测试账号，越权测试必须退出超管后逐账号真实登录。
18. 已确认范围内且文件写集互不冲突的环境、后端、移动前端、PC 前端、审核、自动化、QA 与 UI/UX 任务必须并行推进。凡继续推进需要用户作出产品、需求、范围、风险、权限、破坏性操作、前置依赖、文件冲突或其它无法从既有确认规则安全推出的决定，受影响任务必须暂停等待用户裁决；列举类型不是封闭清单。受影响任务不得越过门禁，其他独立任务不得无故停等。
19. 每一份任务级回报必须由协调会话立即完成规格、代码质量/测试真实性、证据等级和范围审核；审核不通过退回原固定会话。审核后立即更新唯一台账中已经确认的任务状态、提交、证据和审核结论。每累计五份任务级回报，再对全部已确认问题、事件、需求、责任会话、提交、状态和证据等级做一次全量重新对齐并清零计数；第五次全量对齐不能替代逐份审核。尚待用户裁决的新缺口保持台账外。

### 1.1 固定会话注册表

| 角色 | 固定会话 ID |
|---|---|
| 环境与 DevOps | `019fe9a3-b1c4-79c3-9da9-a2c9d9e2e98d` |
| 后端领域开发 | `019fe9a3-b1e6-7170-9808-22dfef23a049` |
| 后端安全权限 | `019fe9a3-b1c3-7cf0-a4cc-0a00a5af3602` |
| 移动前端 | `019fe9a3-b1e6-7170-9808-22b334434494` |
| PC 前端 | `019fe9a3-b1ae-7762-80a4-cd7a55ae81db` |
| UI/UX 真实页面测试与审查 | `019fe9a4-2933-7a31-b560-93814a18e8f2` |
| 真实测试验收 | `019fe978-fd8d-7843-8677-78038c166bcf` |

禁止固定会话创建子代理、新线程或角色分身。新任务按职责继续发送到上述同一会话。UI/UX 和真实测试发现的问题必须先由协调会话审核，再交给固定前后端开发岗位修改。

## 2. 阶段与依赖

| 阶段 | 内容 | 进入条件 | 退出门禁 |
|---|---|---|---|
| 0 | 唯一台账和计划 | 用户批准 | 旧跟踪文档清理，新文档唯一 |
| 1A | 开发 Docker 可追溯应用入口 | Docker Desktop 与共享数据容器可用 | 最新 server/nginx digest + host health + PC/H5/API，数据容器未重启 |
| 1B | 项目删除完整性 | 无 | E2 数据库验证通过 |
| 1C | 移动合同权限 | 无 | 注解、Service 范围和 API 测试通过 |
| 1D | 前端认证契约 | 无 | tenant、msg、401/403、刷新和缓存测试通过 |
| 2 | 规格/质量审查与集成 | 对应实现有提交 | 两阶段审查通过，协调验证通过 |
| 3A | UI/UX 真实页面测试与审查 | API/认证契约稳定；无账号时只做匿名与静态审查 | 逐页面证据和问题清单经协调审核 |
| 3B | 经确认的 UI P1 修复 | UI 问题经协调复核并分配给固定前端开发 | 组件测试、构建和真实浏览器复验通过 |
| 4 | 真实用户测试 | 新开发镜像和 P1 集成完成 | 多租户、多账号、CRUD、越权达到 E3 |
| 5 | P2 领域和架构工作 | 已由用户确认且与当前 E3/写集不冲突；涉及产品口径的分支仍须等待裁决 | 独立工作包逐项验收，不因其它岗位等待而让固定会话空闲 |

**当前并行任务：** 当前版本已达到`READY_FOR_MANUAL_ACCEPTANCE`：完整主线revision`c7df32c5`已部署到latest nginx，双health、PC/H5深链与MIME通过；server及三数据容器不变。A/B已正式启用为status0，tenant-admin A/B与8个业务账号10/10 fresh登录、权限、最小读、退出闭环通过；tenant A保留项目/计划状态与tenant B隔离符合预期，业务/角色/菜单写入0。用户可立即手动验收，结束前不得停用A/B，结束后再执行明确FINALIZE。当前10账号均无操作日志查询权限，相关面板不会作为本次手验可用项；`UI-P1-004`既有E2边界不变。新增`AUTH-P1-001`已批准并进入规格/实施阶段：有效账号全局唯一，后端自动解析租户，PC/H5登录只保留账号、密码和登录；在重复账号预检、数据库迁移和后端兼容完成前不得先替换当前运行登录页，也不得干扰本轮手验现场。`ARCH-P2-002`不影响手验；AI业务功能已按2026-08-20用户裁决恢复开发并进入E0设计启动，真实Qwen/AI E3另受独立门禁；FE-P2-002剩余类型债务与低优先级UI优化均不阻塞本轮。

阶段 1A–1D 写集合互不重叠，可以并行；阶段 4 必须等待其全部集成。

### 手动验收发布门禁

只有同时满足以下条件，才把系统交给用户手动验收：开发 Docker 使用最新可追溯 server/nginx 与 PC/H5 产物，MySQL/Redis/pgvector 未被替换或重启；全部 P1 完成协调审核；唯一引导超管已通过系统功能创建租户、角色和测试账号；各账号完成独立真实登录；关键业务完成列表、详情、新增、编辑、删除/作废、审批、附件、错误表单与越权 E3；PC/H5 完成真实浏览器 UI/UX 复验。AI业务功能已恢复开发，但其Qwen、知识/分析/问答和真实E3仍须通过独立发布门禁，不能冒充本轮手动验收证据或以mock替代真实AI；本轮手动验收门禁不再表述为AI永久暂缓。已知 P2 若可能造成数据错误、安全越权或核心流程不可用，也必须先处理，不能以“非 P1”为由带入手动验收。

## 3. Task ENV-001：修复 O13 宿主机 49080 入口

**角色：** DevOps/测试环境工程师。

**当前状态：** host/inspect fail-closed、精确清理和无凭据 gateway 已集成为 `6a4a767a`、`114ff99f`、`e5737d6a`。协调主工作树 RuntimePortBinding 已真实通过：24/24 Maven BUILD SUCCESS，server 仅 internal backend，gateway 精确绑定 `127.0.0.1:49080->80`，host health 200/UP，清理后容器/卷/网络均为 0。`QA-E3-001` 第一阶段进一步完成唯一 bootstrap 与 10 个后续账号的真实登录，`ENV-P1-001` 已达到 E3 并关闭；当前环境关键路径转为 `ENV-UI-001` 与真实 Qwen 隔离运行。

### 3.1 Task ENV-UI-001：在 O13 发布真实 PC 与 H5 页面

**角色：** 固定环境与 DevOps 会话。只允许修改 Compose、构建镜像、Nginx/gateway 配置和环境门禁测试；不得修改 PC/H5 业务源码。若前端构建自身失败，返回证据，由协调会话分配给对应固定前端开发会话。

**当前审核状态：** `ENV-UI-001-R1` 已在最新前端基线上证明 PC/H5 登录表单真实渲染、console 无错误，并由协调审核后集成为 `caf7a657`。协调当前分支重新执行环境契约 150/150、trial-run 58/58 和真实 RuntimePortBinding：24 模块 Maven BUILD SUCCESS，gateway `127.0.0.1:49080->80`，server internal-only，PC/H5 HTML、深层路由、JS/CSS MIME 与 API JSON 路由均通过，精确清理归零。环境发布门禁已关闭，UI/UX 进入 `UI-AUDIT-001-R1` 真实页面阶段。

**目标入口：**

- PC：`http://127.0.0.1:49080/admin/`
- H5：`http://127.0.0.1:49080/m/`
- API：继续使用 `http://127.0.0.1:49080/admin-api/`

- [ ] 使用仓库锁文件和已有构建脚本分别构建 PC、H5；PC base path 固定 `/admin/`，H5 base 固定 `/m/`，API 使用同源 `/admin-api`。
- [ ] 由无凭据 gateway 静态提供两个构建产物；history fallback 只能落到各自 `index.html`，`/admin-api/`、`/actuator/` 继续代理后端，静态路由不得吞掉 API 404/403。
- [ ] 增加运行时测试：两个入口返回 HTML 200，至少一个深层路由刷新返回各自应用，静态 JS/CSS 200，API health 200；server 仍无宿主端口，gateway 仍只绑定 loopback。
- [ ] 验证 PC 与 H5 登录页能在真实浏览器渲染、无阻断级 console error、API 请求走当前 O13；Down 后容器/卷/网络精确归零。
- [ ] 只有上述门禁和 QA 账号就绪后，才向固定 UI/UX 会话下发动态 `UI-AUDIT-001`；之前的源码审查不得写成 UI 验收通过。

**Files:**

- Modify: `script/trial-run/environment/compose.yaml`
- Modify: `script/trial-run/environment/Invoke-O13Environment.ps1`
- Modify: `script/trial-run/environment/tests/EnvironmentContract.Tests.ps1`
- Test: `script/trial-run/environment/tests/RuntimePortBinding.Tests.ps1`

- [ ] **Step 1: 建立 RED 复现**

  使用唯一 run-id 启动单一 O13 项目；证明容器内 `/actuator/health` 为 UP，但 `curl http://127.0.0.1:49080/actuator/health` 失败，同时保存 `docker inspect` 的 `HostConfig.PortBindings` 和 `NetworkSettings.Ports`。

- [ ] **Step 2: 编写失败的运行时端口测试**

  测试必须断言：只有无凭据 gateway 可绑定 `127.0.0.1:49080`；server 保持无宿主端口且基础模式只连接 internal backend；host health 在限定时间内返回 200；端口未发布时 `Up` 失败并进入精确清理。

- [ ] **Step 3: 运行 RED**

  Run: `pwsh -NoProfile -File script/trial-run/environment/tests/RuntimePortBinding.Tests.ps1`

  Expected: 因 host connection refused 或空 `NetworkSettings.Ports` 失败，而不是语法错误。

- [ ] **Step 4: 实现已确认根因的最小修复**

  增加固定 digest 的最小 HTTP gateway：gateway 连接 internal backend 与非 internal edge 并独占 loopback 端口；server 不连接 edge，避免绕过默认无外网和 Qwen profile 的显式 egress 边界。gateway 不得获得任何业务凭据或 secret。脚本必须同时验证 server 内部健康、gateway 精确映射和 host 入口，失败时自动精确清理。

- [ ] **Step 5: 运行 GREEN 和清理验证**

  Run: `pwsh -NoProfile -File script/trial-run/environment/Invoke-O13Environment.ps1 -Action Validate -RunId env001-<timestamp>`

  Run: `pwsh -NoProfile -File script/trial-run/environment/Invoke-O13Environment.ps1 -Action Up -RunId env001-<timestamp> -LoadProfile normal-10`

  Run: `curl.exe -f http://127.0.0.1:49080/actuator/health`

  Run: `pwsh -NoProfile -File script/trial-run/environment/Invoke-O13Environment.ps1 -Action Down -RunId env001-<timestamp>`

  Expected: health 200；MySQL/pgvector verifier exit 0；按 run-id 查询容器、网络、卷均为 0。

### 3.2 Task DB-P2-002-R1：统一 clean / upgrade / seed / 流程部署路径

**责任岗位：** 固定环境与 DevOps 会话负责迁移、seed、部署脚本和环境门禁；固定后端安全会话只读核对权限菜单/套餐边界，不与环境会话修改同一文件。业务 Java/Vue 源码不得在本任务修改。

**当前状态：** `DB-P2-002-R7`已集成为`9668d8ce`并关闭迁移问题。第四份pre-seed/ordered兼容迁移修复`project_material_requisition_item.deleted`；隔离19/19、EntryContract54、两Compose config通过。共享正式Upgrade连续两轮exit0，四张动态表列形状、routine/lock、既有item值和五服务容器身份均正确且不变；未执行Clean、手工ALTER、回滚或容器重建。升级后原code500领料已能GET/DELETE code0，领料与业务项目残留均清零。原正式BPM部署脚本依赖外部认证参数；用户已否决把BPM凭据放进配置文件。该入口后续改为独立的应用内审计/幂等设计任务，不反向阻塞当前开发、隔离验证、Upgrade或热部署。

**R1/R2 审核状态：** R1 `71d9472c` 与 R2 `f8bdf77d` 已审核并集成为 `868bec7a`、`823aeaa2`。协调独立复验 DatabaseEntryContract 27/27、DBSchemaAuthority 8/8、两份 Compose config、隔离 MySQL Clean/Fresh/Upgrade 双轮；R2 真实安全测试证明无 label、错误名称、共享容器和非权威库名均在 SQL 前拒绝，不兼容列形状和值保持不变，合法任务容器 Clean 两轮通过且容器/卷 0 残留。Step 1–4 已完成，现进入 Step 5；共享环境禁止 Clean，只允许向前、幂等迁移。

**R3/R5/R6 审核结果：** R4/R5/R6分别为`project_form_group_def.deleted`、`project_form_field_def.deleted`、`project_list_column_def.deleted`提供同原则的seed前兼容迁移。R5/R2与R6/R2累计通过真实1054 pre-seed RED、direct 1644/45000、缺表/非InnoDB/不兼容形状/锁竞争、完整入口一成功一失败、CleanSafety、EntryContract48、两Compose config及14个隔离MySQL场景，任务容器/卷清理为0。协调与安全复审后已集成并成功用于共享正式Upgrade；禁止Clean、手工ALTER和数据容器重建的保护继续有效。

**R4 文件与验证计划：** 新建 `db/project_form_group_compat_migration_20260811.sql`；修改 `db/project_database_migrations.sql`、`script/docker/Invoke-ProjectDatabase.ps1`、`script/docker/tests/DatabaseEntryContract.Tests.ps1`、`script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1`。测试必须先证明旧入口在既有表缺列时于 seed 失败，再证明新入口补列、错误列形状 fail-closed、原有行不丢、部分前进状态可安全重放、Clean/Fresh/Upgrade 两轮结果一致。不得修改 `db/seed.sql`、业务 Java/Vue、共享数据或直接执行临时 ALTER。

- [x] **Step 1：建立可重复的升级 RED。** 在隔离 MySQL 先导入可代表当前共享库的旧基线/删减 fixture，证明现有部署路径不会自动补齐上述表、列、菜单和流程定义；RED 必须来自真实 SQL/API/部署结果，不使用字符串存在性冒充。
- [x] **Step 2：实现唯一幂等升级入口。** 统一 clean 与 upgrade 的迁移顺序；表/列/索引/seed 重跑不重复、不覆盖现有业务数据。历史 `db/project_erp_schema.sql` 继续 fail-loud，所有执行入口只引用权威 schema 和显式 migration。`db/seed.sql` 本身不会执行租户套餐迁移，因此 clean 与 upgrade 入口都必须显式执行 `db/tenant_package_menu_policy_migration_20260810.sql`，不能只在 verifier 中调用；附件菜单、角色映射和租户套餐交集必须保持 `REQ-013` 的平台/租户边界。
- [x] **Step 3：纳入 BPM 正式部署入口（历史环境包）。** 既有 `script/bpmn/deploy-project-processes.ps1` 已证明流程文件和正式 API/Flowable 部署形状，但它依赖外部Token/Tenant参数。用户现已明确BPM凭据不得写配置；后续不得继续用长期bootstrap/token文件作为正式方案，也不得直写Flowable表。需要部署时走另行设计的应用内授权、可审计、幂等入口；该设计不重开已关闭的DB迁移项。
- [x] **Step 4：隔离 GREEN。** 在干净库和模拟升级库各跑至少两次迁移/seed/流程部署；除表/列/menu/process definition 外，必须直接核对 raw `system_tenant_package.menu_ids` 已包含活动项目闭包、排除 1138/1225 平台闭包，活动附件菜单 7936–7938 唯一且角色映射仍位于套餐交集；项目模块 compile、相关 schema/seed/流程契约通过，所有容器/卷/网络按精确任务名清理。
- [x] **Step 5：协调审核后升级共享开发环境。** 累计实现已集成为`4c50563f+da3423f6+97c32ed6+e2c231ac`；共享正式Upgrade exit0，三项兼容迁移、seed、ordered migrations、权威列形状、routine/lock及容器身份全部通过。全过程未执行Clean、手工ALTER、回滚或数据容器重建。
- [x] **Step 6：QA E3 重放（DB缺列与删除守卫闭环）。** 无引用项目删除、费用/领料引用守卫、省略planApprovalId的费用create/get/delete与物料清理保持通过。R7正式Upgrade后领料GET/DELETE与关联项目清理归零。计划审批删除守卫E3已按用户批准的“保留完整历史”口径完成：tenant164唯一项目`2087123349853548553`关联计划2–5，终态CANCELED/WITHDRAWN/WITHDRAWN/APPROVED；项目DELETE稳定1050400002且项目仍在，计划/项目按`PRODUCT_APPROVED_AUDIT_HISTORY`保留而不计清理失败。最终角色/权限恢复与A/B停用status1通过，`BE-P1-001`关闭；不做物理删除、守卫绕过或新增归档接口。

**R7 完成证据：** 专用兼容SQL及唯一pre-seed/ordered入口已按设计实现；真实ERROR1054 RED、缺表/非InnoDB/不兼容形状/锁竞争direct1644、ConcurrentCompat/ConcurrentEntry、双轮幂等、routine/locks与容器/卷0残留均通过。协调集成后共享向前Upgrade双轮及业务API后置闭环完成；禁止共享Clean、手工ALTER、Java绕过或重建数据容器的约束全程保持。

## 4. Task BE-DEL-001：阻止删除仍有业务事实的项目

**角色：** 后端领域工程师。

**当前审核状态：** `BE-DEL-001-R3` 完整六提交链已通过协调规格、质量与独立验证并集成为 `94524e97..202b5366`。协调定向回归389/389、隔离MySQL竞态7/7、compile通过且精确清理。共享正式Upgrade后，QA已用A-normal正式API证明：无引用项目DELETE code0且后置GET为1050100000；费用与领料引用均使DELETE返回1050400002并保留项目。后续只读审计确认现有单条tenant/deleted边界守卫覆盖全部已知关键事实，当前剩余门禁是合同绑定、附件、计划审批等正式HTTP E3；未经用户确认的新观察不纳入任务，总项继续正在解决。

**Files:**

- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/project/ProjectBaseServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/project/ProjectReferenceGuardService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/project/ProjectReferenceMapper.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/project/ProjectBaseServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/project/ProjectReferenceGuardServiceTest.java`
- Integration test: project MySQL test package following existing conventions.

- [x] **Step 1: 枚举阻断删除的事实表**

  至少覆盖流程任务、报工、验收、入库/出库、库存/成本台账、合同绑定、外协、附件、审批单、AI 结果，以及其他活动项目通过 `parent_project_id/source_project_id` 对当前项目的引用。只检查当前租户，不得跨租户误阻断。

- [x] **Step 2: 写失败测试**

  分别证明：无引用可删；任一引用存在时抛出明确的“项目存在业务引用，不能删除”业务错误；Mapper 删除不被调用；操作日志不记录成功；逻辑删除引用与另一租户同 projectId 数据不影响当前租户。另用真实 MySQL、两个独立事务和确定性 latch 证明删除与新建事实并发时不能留下“已删除项目 + 活动事实”，禁止用 sleep 碰运气。

- [x] **Step 3: 运行 RED**

  Run: project 模块中仅执行新增测试类的 Maven 容器命令。

  Expected: 因引用守卫尚不存在或删除仍发生而失败。

- [x] **Step 4: 实现最小引用守卫**

  `ProjectBaseServiceImpl.deleteProject` 在 `deleteById` 前调用守卫。守卫只回答“是否存在阻断事实”，不承担级联删除、附件删除或状态迁移。失败必须抛业务异常，不返回默认可删；实现还必须关闭“检查通过后并发插入/改绑事实”的窗口：所有直接写入 `project_id`、`parent_project_id`、`source_project_id` 的 create/update 入口都要在同一事务先锁定活动目标项目，多目标锁按去重后的项目 ID 顺序获取；由不可删除的父事实间接锚定的写入可复用父事实锁，但必须有代码证据。不能只覆盖单线程快照或当前测试命中的入口。

- [x] **Step 5: 运行 GREEN 和数据库集成测试**

  Expected: 新增单元测试全部通过；真实 MySQL 插入子事实后删除被拒；清理测试数据后删除成功；无孤儿行。

## 5. Task SEC-CONTRACT-001：补齐移动合同权限和项目范围

**角色：** 后端安全工程师。

**当前审核状态：** 已完成。`SEC-CONTRACT-001-R3` 四提交链已集成并通过组合 94/94、隔离 MySQL 7/7 和 compile；共享开发 QA 使用独立 A-normal/A-readonly/B-normal 等账号真实执行 Mobile 八端点和 PC 对等接口，正向 code 0、只读写入 403、跨租户合同 1050401100、跨租户项目 1050100000，达到 E3。

**Files:**

- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileContractController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/contract/ProjectContractServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/contract/ProjectContractBindingServiceImpl.java`
- Test: mobile contract controller permission test.
- Test: contract/binding service access test.

- [x] **Step 1: 建立 PC/Mobile 权限对照测试**

  对 create/update/void/get/page/bind/unbind/transfer 逐个断言 Mobile 与 PC 使用同一 `project:contract:*` 权限码。

- [x] **Step 2: 运行 RED**

  Expected: Mobile Controller 缺注解导致测试失败。

- [x] **Step 3: 添加后端强制授权**

  Controller 注解必须与 PC 一致。Service 对涉及 projectId 的读写复用现有项目可见性/数据权限机制；不得让前端传 operator/tenant 决定授权，不得新增第二套权限框架。

  合同分页必须在查询层对“可见合同集合”正确分页并返回真实 `total`，禁止 DB 分页后在 Java 过滤当前页。读取可以只返回当前账号可见的关联项目；update/void 以及 bind/transfer 的目标合同必须对全部活动关联项目 fail-closed，不能以“任一关联项目可见”授权整份合同写操作。

- [x] **Step 4: 运行 GREEN**

  Expected: 权限契约、Service 单元测试和 project 模块相关测试通过。

- [x] **Step 5: 留出 E3 验收接口**

  记录无权限角色、同租户非授权项目、跨租户项目和有权限项目所需的真实 HTTP 用例，交给阶段 4 测试会话执行。

## 6. Task FE-MOBILE-AUTH-001：移动租户与错误契约

**角色：** 移动前端认证工程师。

**当前审核状态：** 生产修复与交互 follow-up 已集成；固定移动会话 `FE-MOBILE-RELEASE-GATE-002` 已在权威提交 `6defe641` 只读复核全量 29 文件/181 项、定向 55/55、`vue-tsc --noEmit` 和生产 build 全部 exit 0，且无移动端修改。协调已核对固定工作树 HEAD 与范围，当前认定 E1 发布门禁通过；真实租户登录与业务页面仍由共享开发镜像 E3 验收。

**最新 E3：** `FE-P1-001` 已关闭：A/B 独立页面请求分别携带 tenant-id 164/165，A 真实显示 55 条合同、B 为空且跨租户 get 为不存在。`FE-P1-002` 也已关闭：UI 已证明读取 CommonResult `msg`、网络故障显性重试、业务 code403 后保持会话；R8 同一停用 A context 的受保护合同请求为 HTTP200/code401/msg账号未登录，R6 的正常应用 reload 另证回登录与 local/session 认证键清理。direct fetch 与应用封装链路严格分层，不互相冒充。

**Files:**

- Modify: `mobile-h5/src/api/auth.ts`
- Modify: `mobile-h5/src/utils/request.ts`
- Modify: `mobile-h5/src/views/LoginPage.vue`
- Test: `mobile-h5/tests/loginAndRequest.test.ts`
- Test: `mobile-h5/tests/authFailure.test.ts`

- [x] **Step 1: 复用 PC 租户发现协议并写 RED**

  测试租户名称解析、持久化 `tenant-id`、登录请求 header、普通请求 header。禁止硬编码租户 1，禁止从用户可编辑字段直接信任 tenant ID。

- [x] **Step 2: 写 CommonResult/401/403 RED**

  后端 `{code,msg,data}` 的 `msg` 必须显示；HTTP/body 401 清理当前 token 并去登录；403 保留有效 token，显示拒绝原因；网络错误显示可重试信息。

- [x] **Step 3: 运行 RED**

  Run: `npm test -- loginAndRequest.test.ts authFailure.test.ts`

  Expected: 因 tenant header 缺失和读取 `message` 而失败。

- [x] **Step 4: 实现最小修复**

  复用现有 API 约定；不修改后端租户过滤，不把 403 当 401，不静默回退默认租户。

- [x] **Step 5: 运行 GREEN 和 build**

  Expected: 定向测试、mobile 全量测试、`npm run build` 全部 exit 0。

## 7. Task FE-PC-AUTH-001：修复刷新状态和陈旧身份

**角色：** PC 前端认证工程师。

**Files:**

- Modify: `yudao-ui/yudao-ui-admin-vue3/src/config/axios/service.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/user.ts`
- Modify when required by the recovery path: `yudao-ui/yudao-ui-admin-vue3/src/permission.ts`
- Test: new focused auth-state Node/Vitest tests under existing test conventions.

- [ ] **Step 1: 写刷新状态 RED**

  覆盖：无 refresh token 的连续两个 401；并发 401 只刷新一次；刷新失败时队列全部 reject；旧 refresh 成功返回时不得覆盖后来登录的新 token，也不得用新身份重放旧请求；任何分支最终复位状态。

- [ ] **Step 2: 写缓存身份 RED**

  缓存用户 A 后 `getInfo` 失败或 token 变为用户 B，不得继续展示 A 的 permissions、roles 或 cached menus；必须用 deferred 请求覆盖 A 的在途成功不得写入 B、A 的在途失败不得清理已建立的 B store/cache/token。路由守卫必须用 `finally` 复位 `isRelogin.show`，并给同一失败 token 明确登录/错误恢复路径。

- [ ] **Step 3: 运行 RED 并确认不是字符串断言**

  测试必须调用真实状态函数或 store action，不允许只读取源码 `includes`。

- [ ] **Step 4: 实现最小修复**

  把无 refresh token 分支纳入统一 `try/finally`；失败队列显式结束；刷新结果提交前比较发起 token，过期请求全部终止。移除空 catch；`setUserInfoAction` 在提交身份和清理失败状态前都必须比较发起 token；路由守卫对同会话认证失败清理身份、恢复全局标志并显式跳转，旧会话结果只终止旧请求。

- [ ] **Step 5: 运行 GREEN、typecheck 和 build**

  Expected: 定向测试、管理端测试、类型检查和生产构建 exit 0。

**当前审核状态：** max-one-replay已集成为`84c28d77`；跨页stale-cache两文件提交`54d4041a`经协调父链/diff/语义审核，目标与集成态auth-state均16/16，现集成为`6b64c334`。同会话失败仍清认证态；会话已切换时旧guard不再resetRouter或删除B共享cache/token。全库既有ts:check债务不冒充通过；两包等待同一新nginx上的真实浏览器E3。

## 8. Task UI-AUDIT-001：真实页面测试与 UI/UX 审查

**角色：** UI/UX 真实页面测试与审查工程师。此任务只有在开发 Docker 的 PC `/admin/`、H5 `/m/` 均以最新 digest 真实构建部署、浏览器可访问且 QA 真实账号可用后进入动态验证；此前只允许只读准备，且不得计为 UI 验收。未经协调会话审核问题清单，不修改业务源码。

**审查范围：**

- PC 与 mobile-h5 全部业务路由、页面、表单、列表、详情、弹窗、上传和导航。
- 管理员、普通用户、只读用户、无权限用户的真实登录页面行为。
- 320/375/390/430/768/1280/1440 视口，以及键盘、焦点、触控目标、对比度和 reduced-motion。

- [x] **Step 1:** 已建立完整页面、320–1440 视口、角色、错误与交互检查清单；旧基线/旧 runner 证据不作为最终页面结论。
- [ ] **Step 2:** 匿名登录、未登录深链、PC A/B 多角色、H5 55/55 合同与 3/3 详情、PC 租户无删除/30/31/停用启用均已在本机 8080 完成；H5 退出与 A/B 隔离 E3 已关闭。最新匿名可访问性复核在 1280 宽度证明 H5/PC 必填错误、深链保护、无横向溢出和主按钮触控尺寸，但截图未实际落盘，320/390/768/1440、reduced-motion、PC Enter 与可复核 Tab 顺序仍未完成；Tab/ARIA 仅作为待复现观察，不提前登记缺陷。PC 日期保留真实 E3 失败，固定 PC 岗位正在 R7 修复。
- [ ] **Step 3:** 测试加载、空数据、网络失败、401、403、404、500、长文本、边界金额/日期、重复提交、离开未保存页面和附件失败。
- [ ] **Step 4:** 每个问题记录页面路径、账号角色、前置数据、复现步骤、预期、实际、截图绝对路径、网络/控制台证据、严重级别、最小建议和验收标准。
- [ ] **Step 5:** 按“真实浏览器证据、自动化证据、静态推断、未验证”分层汇报，由协调会话审核后再把确认的问题分配给原固定移动前端或 PC 前端会话实施。

### 8.1 Task UI-MOBILE-002：移动端已确认 P1 交互修复

**责任岗位：** 固定移动前端开发会话 `019fe9a3-b1e6-7170-9808-22b334434494`。必须先完成并通过 `FE-MOBILE-AUTH-001` 协调审核；未收到协调会话开始指令前只排队，不得与认证提交混合。

**业务文件上限：**

- `mobile-h5/src/views/HomePage.vue`
- `mobile-h5/src/views/ContractListPage.vue`
- `mobile-h5/src/views/CostApplyFormPage.vue`

**最新 E3 与返工：** 首页单一 XHR 故障注入已证明失败卡不显示假0、其它指标保留且重试恢复，`UI-P1-001`关闭。费用页字段负向、后端原文和失败保留通过；快速双击曾真实产生2个POST。`UI-P1-003-R1`以真实SFC RED新增单次有效尝试锁和显式“重试保存”，实施定向17/17、全量191/191、vue-tsc/build exit0；PC语义复审无阻断，协调fresh复跑同为17/191并确认merge-tree无冲突，已集成为`83248302`。本地nginx现已热替换为该代码产物，8080/48080健康且server/三数据服务容器未变；当前只差真实快速双击单POST E3。合法费用create的code500是共享DB缺列，不影响用不存在项目的单次失败请求验证前端锁，也不能用来证明成功路径。

- [ ] **Step 1:** 先写组件行为 RED：任一首页聚合失败不显示假 0，同一指标 pending 时重复点重试只发一次；合同 51+ 条继续加载、失败重试不重复；费用所有必填字段就地报错，空日期/非法金额/非正整数项目 ID 不请求，双击只提交一次、服务端 `msg` 可见。
- [ ] **Step 2:** 首页为三个指标分别维护 loading/ready/error/retry，成功区块不受单区块失败影响，禁止未处理 rejection。
- [ ] **Step 3:** 合同列表实现 `pageNo/pageSize/loading/finished/error`、去重追加、首屏错误与空态分离；创建请求加入入口互斥，成功后从第 1 页重载。
- [ ] **Step 4:** 费用表单为单据号、项目、费用类型、金额、日期增加与字段绑定的错误，提交入口 guard、输入 trim、服务端错误状态和失败后值保留。
- [ ] **Step 5:** 定向组件测试、mobile 全量测试、类型检查、构建通过后提交；不在本 P1 包中实现附件上传 P2。

### 8.2 Task UI-PC-002：PC 驾驶舱与合同错误态

**责任岗位：** 固定 PC 前端开发会话 `019fe9a3-b1ae-7762-80a4-cd7a55ae81db`。`FE-PC-AUTH-001` 已完成协调 E1 审核并集成；本任务现已开始，不得回改或混入认证提交。

**业务文件上限：**

- `yudao-ui/yudao-ui-admin-vue3/src/views/project/dashboard/index.vue`
- `yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue`

- [x] **Step 1:** 写行为 RED：summary 失败时 MetricCard 不显示 0；其他 dashboard 区块保留；合同列表/详情失败显示错误而不是空数据，并可重试。
- [x] **Step 2:** 驾驶舱增加 summary ready/error 状态，只在真实数据就绪时渲染数值；失败区块单独重试。
- [x] **Step 3:** 合同列表与详情分别维护错误状态；失败时保留已有数据，首次失败与空列表明确区分。
- [x] **Step 4:** 已集成 `b27aa3d6`、`c89eaddb`；真实 SFC 6/6、相关回归和固定 PC 工作树生产构建通过。真实浏览器失败态与响应式视觉仍由 `UI-AUDIT-001` 验收，不把组件测试写成 UI E3。
- [x] **Step 5：定位合同动态路由断点。** 正式A-normal菜单含7800→7929、`project:contract:query`和`componentName=ProjectContract`；浏览器真实点击仍到NoFound且合同API为0。R1省略componentName的fixture假通过；协调完整字段重放确认合成分组`project-contract`自动命名为`ProjectContract`，与叶子同名后触发通用折叠，叶子被移除且`/project/contract`无matched。未新增静态路由、未绕权限、未改404页。
- [x] **Step 6：路由修复验证。** R2提交`f6681b17`严格两文件，只为合成业务分组设置唯一`ProjectContractGroup`并保留叶子权威`ProjectContract`、URL、权限和routerHelper通用保护；协调审核集成为`88851fe2`。真实菜单转换+resolve 3/3、PC UI 34/34、project 122/122均通过；全库类型仍为既有998条，不冒充通过。
- [x] **Step 7：热部署与E3。** 本地nginx已构建为`sha256:4f5f3073...`并仅替换nginx，server及MySQL/Redis/pgvector未重启。A-normal真实从驾驶舱进入合同页；列表total56，列表/详情首命中body500均显错并保留旧数据，页面“重试”/“重试详情”后均HTTP200/code0恢复。页面logout成功，未认证合同深链回登录且不显示合同数据；`UI-P1-006`达到E3关闭。

### 8.3 Task UI-MOBILE-P2-ATTACH：H5 合同附件完整交互

**责任岗位：** 固定移动前端开发会话。用户已明确要求立即实施；与 H5 首页退出写集隔离，可在新镜像 E3 前并行开发，但仍须独立提交、协调审核、本机构建和 8080 E3。

**当前审核状态：** 累计提交已集成为 `03716bba+9cd5e330`，协调本机定向 20/20、全量 190/190、类型与 build 通过并替换本地 nginx。真实 A-normal 已完成选择、上传进度、预览、移除、替换、合同 56 提交/详情/作废，B-normal 页面隔离、退出和未认证深链通过；17MiB 超过后端 16MB 单文件门禁时页面显性失败、无 URL/预览/合同，同页替换 45B 文件后恢复成功。QA 两轮正式清理文件记录 4/4、1/1，服务残留 0，并停用 A/B；`UI-P2-002` 达到 E3 关闭。仓库外第二轮临时源文件因宿主策略未删除，显性保留为本地临时文件，不属于服务残留。

- [x] 核对现有上传 API 和 `attachmentUrls` 契约，完成上传、预览、移除、替换、失败重试与竞态组件 RED/GREEN；前端不自行引入新大小/MIME规则，按后端现有 16MB 单文件门禁验收。
- [x] 复用现有 `/infra/file/upload` 能力，不新增第二套文件协议；移动端不再要求用户手工复制附件 URL。
- [x] 真实浏览器已通过上传中、成功、预览、移除、替换、合同提交/详情/作废及 A/B 隔离；17MiB 真实失败、无伪成功、同页小文件恢复和正式服务清理均通过。

### 8.4 Task DEP-MOBILE-P2-001：移动端依赖漏洞治理

**责任岗位：** 固定移动前端开发会话。该任务必须等待 P1 清零并独立执行，不得与功能修复混合。

**当前状态：** B1 已审核并集成为 `5603c8c9`。production graph high 已关闭、production audit 为 0；剩余 6 项全部属于 dev-only Vite/Vitest/vue-tsc 工具链。用户决定不再处理，接受该开发工具风险，不升级主版本、不修改 package/lock，本任务停止。

- [x] 固定 registry/Node/npm/lock 运行只读 `npm audit --json`，区分 production `postcss`/`nanoid` 与 dev-tooling 路径。
- [x] B1 以 lock/override 最小修复 production high，并用干净 `npm ci`、全量行为、类型和 build 验收。
- [x] B2-A 已完成只读分层；用户决定不实施后续主版本升级，任务以接受 dev-only 风险结束。
- [ ] 禁止直接运行 `npm audit fix --force`；涉及主版本升级时先报告兼容影响和回滚点。
- [ ] 最终运行 mobile 全量测试、类型检查、生产构建和再次审计，记录剩余项及接受理由。

## 8.5 Task SYS-TENANT-P1-001：租户生命周期只允许停用

**责任岗位：** 固定后端领域会话完成后端强制规则；固定 PC 前端会话移除删除交互；QA 只做真实验收。各岗位必须等待当前任务完成并通过协调审核后再开始，不得混入现有提交。

**当前审核状态：** 后端生命周期提交已审核集成为 `a00b6080`，QA R3 已完成真实 HTTP 删除拒绝、停用注销、重新启用须新登录及跨租户不影响矩阵。PC 生产改动 `e9fd97ac` 与 R6 测试 `6defe641` 已集成；协调权威路径租户页 4/4、PC 错误态 6/6。代码与自动化已进入待验收，只剩新开发镜像上的真实浏览器停用/启用/删除入口缺失复验。

- [x] 后端 RED/GREEN 已覆盖 `DELETE /system/tenant/delete` 与 `/delete-list` 的稳定业务拒绝；Service 直调同样拒绝，未执行租户 mapper 删除。
- [x] 既有 QA R3 已以独立账号 E3 证明启用时登录、停用后新登录/旧 token/refresh 失败、另一租户不受影响、重新启用后必须新登录；共享开发镜像仍需做发布后复验。
- [x] 已复用 `TenantSecurityWebFilter -> validTenant` 与 OAuth2 token 服务，移除一分钟状态缓存并按租户注销 access/refresh/Redis；未在业务 Controller 建第二套状态判断。
- [x] PC 已移除单条删除、批量删除、选择框和无用 API 调用，只保留新增、编辑、启用/停用；停用确认、并发互斥、失败保留与后端错误已有组件行为测试。
- [ ] 后端和 PC 自动化提交均已审核集成；待新开发镜像由 QA/UI 使用唯一超管和真实租户账号完成发布后 HTTP/浏览器复验。

## 8.6 Task SYS-TENANT-P1-002：租户输入边界显性拒绝

**责任岗位：** 固定后端领域会话负责 DTO/反序列化与测试；固定 PC 前端会话负责表单边界。不得与租户生命周期提交混合。

**当前审核状态：** 已完成。后端权威基线 R1 `fc892201` 已审核并集成为 `feb64ed2`；R7 累计 `6d5ab56c+c2e4bce6` 以真实 SFC 覆盖 Element Plus `x` number、update/change/clear、number/string、create、连续提交、同日与 DST，协调 13/13、递归 196/196、完整 build 与第二遍安全复审均通过，集成为 `55c8549e+3113a2b7` 并部署到新本地 nginx。UI 选 `2026-09-01` 后列表显示 `12:46:28`；QA 正式 GET 得 `1788237988000`=`2026-09-01 12:46:28.000`，相对原 `1789015588000`=`2026-09-10 12:46:28.000` 精确保留时分秒毫秒。A 已恢复原联系人/epoch，A/B 停用，达到 E3 关闭。

- [x] 联系人 `contactName` 允许 1–30 字符：后端 VO、Service fail-fast、MySQL E2、PC 字段行为及本地真实页面均已完成；30 字符保存成功，31 字符字段级拒绝并保留表单，恢复前正式 GET 仍为长度 30。
- [x] `LocalDateTime` 既有 HTTP 契约继续使用 epoch milliseconds；合法数字或数字字符串保持兼容，ISO、任意非数字、空值、负数和越界值均在入库前显性拒绝，不再由 `getValueAsLong()` 静默得到 0/1970。
- [x] Jackson/tenant Controller RED、Service 边界、相关 OAuth2/租户生命周期回归、真实 MySQL 与 system compile 已通过；部署后的真实 HTTP 边界留给新开发镜像 E3。
- [x] PC R7 两文件代码门禁已完成：协调真实 SFC 13/13、全量 25 文件 196/196、`build:prod` 成功；安全岗位独立复审无必须返工并确认真实 Element Plus 事件顺序。
- [x] 最新本地 nginx UI/QA E3 已证明选另一天后正式 GET 保留原 `12:46:28.000`，并完成原值恢复、A/B 停用与 logout；UI 31 字符被 maxlength 截断、clear 无可达入口作为未验证交互 concern 保留，不冒充字段错误或 clear 通过。

## 8.7 Task SEC-TENANT-MENU-P1-001：项目菜单与平台超管边界

**责任岗位：** 固定后端安全会话负责运行时授权、套餐菜单策略及迁移/契约测试；环境岗位仅在其当前环境任务完成后验证空库和升级库，不能自行改业务授权。

**当前审核状态：** 平台超管边界仍已完成：阶段 A `049028ff`、阶段 B `843e9ac8` 及 QA E3 证明项目根 7800 可见、1138/1225 不可见，租户管理 14/14 与套餐管理 6/6 为业务 403。共享开发库当前没有任何活动 `project:attachment:*` 菜单，正常角色附件绑定真实 403；权威 seed 已定义这些菜单和角色映射。完整业务菜单要求重新进入 `DB-P2-002-R1` 的升级/seed/E3 门禁，安全实现本身不回退。

- [x] 以项目根菜单 `7800` 及全部活动后代为所有非系统租户套餐的必选业务菜单；新建/更新套餐不能移除它，存量套餐通过幂等迁移补齐，不能只修改测试数据。
- [x] 非系统租户套餐强制排除跨租户平台菜单，已明确至少包括租户管理根 `1138`、租户套餐根 `1225` 及全部后代；发现其他疑似平台菜单只回报协调会话，不自行扩大产品口径。
- [x] `TenantController`、`TenantPackageController` 的查询和写入 API 已在后端验证平台 `super_admin`，不依赖套餐过滤或前端隐藏；真实普通租户管理员直调 403 留给 QA R3。
- [x] 自动化覆盖新套餐、更新套餐、存量迁移和角色菜单交集；QA R3 真实覆盖超管访问、租户管理员 API 403、项目根可见和平台菜单不可见。具体项目业务页面可用性继续由同一 run 的 UI R2 审查。
- [x] 隔离 MySQL 在干净库和模拟旧套餐数据库各执行一次，证明迁移幂等、项目菜单齐全、平台菜单缺失并精确清理；最终 O13 HTTP/角色矩阵仍由 QA E3 覆盖。

## 8.8 Task FE-PC-TENANT-001：租户管理页面对齐

**责任岗位：** 固定 PC 前端会话；必须先完成 `UI-PC-002-R1` 并通过协调审核。

**当前审核状态：** 初始生产提交已集成为 `e9fd97ac`。R6 `63f6d663` 仅修改两份组件测试夹具，经协调规格/质量审核后集成为 `6defe641`；权威路径 `D:\pyrep\zxjx` 独立复跑租户 4/4、错误态 6/6。`TEST-P2-002-R1` 又以真实 SFC 空态行为关闭全量唯一 empty-text 失败，协调集成为 `a5b18e28` 并验证 PC Node 185/185、build 成功；类型债务继续由 `FE-P2-002` 单列，当前等待新镜像真实浏览器 E3。

- [x] 移除租户单删、批删、勾选列和对应 API；页面只保留新增、编辑、启用、停用、查询和导出。
- [x] 联系人输入增加 30 字符限制及字段级错误；日期继续发送 epoch ms，不提供 ISO 文本入口。
- [x] 停用前二次确认影响范围，成功后刷新状态；失败保留页面数据并展示后端原因；重复点击只发送一次请求。
- [x] 组件行为测试在当前 Vite 8/Vue 3.5 下进入真实业务断言并由协调权威路径验证 4/4、6/6；全量唯一已知失败和全库类型债务继续按既有 P2 分层。真实浏览器交由 UI/UX 与 QA 验收。

## 8.9 Task TEST-P2-001：淘汰关键路径源码字符串与纯反射证据

**责任岗位：** 固定后端领域与后端安全会话并行执行互不重叠的测试文件；只改测试/测试资源，不改生产业务源码。任何真实行为测试暴露的生产缺陷必须停止并回报协调，不得在本测试质量包中顺手修复。

- [x] **领域包 `TEST-P2-001-BE-R1/R2`：** 已集成 `6ecb42c0`，仅两份测试文件；真实 Spring/MyBatis/H2 执行覆盖 Mapper SQL、显式/拦截器租户边界、逻辑删除与更新副作用。协调独立定向 6/6，执行会话模块全量 2406 tests；R2 另在隔离 MySQL 8.4 对生产 Mapper 原始 SQL 做 server-side PREPARE/EXECUTE，确认 `FOR SHARE NOWAIT/FOR UPDATE`、参数和控制行过滤，任务资源清理归零。
- [x] **安全包 `TEST-P2-001-SEC-R1`：** 已集成为 `16cd52c4`，仅修改 `TenantPackageControllerAuthorizationTest`；真实 Spring Method Security/MockMvc 覆盖超管管理端允许、普通租户管理员即使拥有 permission 仍拒绝、无权限拒绝及三个公开 discovery 不误封。协调独立回归 40/40、BUILD SUCCESS。
- [x] 两包分别单一提交、工作树干净、显性报告 RED/GREEN 与未验证项；协调已分别审核、独立验证和集成，`TEST-P2-001` 关闭。MockMvc 不冒充新部署 HTTP，既有 QA E3 证据继续单独保留。

## 8.10 Task FE-P2-002：PC 类型债务可重复分层与小包修复

**责任岗位：** 固定 PC 前端会话。阶段 A 只读已完成；阶段 B 仅处理经协调审核的单文件最小包。

- [x] 在当前权威基线运行完整 `pnpm ts:check`；执行会话报告约 1000 条生产诊断，协调新鲜复跑 exit 2，并准确复现 `src/views/project/reworkRecord/index.vue:98` 的 TS2322。
- [x] 首包写集确定为一个业务页面：API DTO 的 `attachmentUrls?: string[]` 不能直接作为 UploadFile 非空双向绑定；页面已有 `[]` 初始化且提交时复制数组，适合只收窄本地表单类型，不改 API DTO/运行时 payload。
- [x] `FE-P2-002-B` 首包执行提交 `e2870779` 已通过两遍审核并集成为 `7c76de47`；协调本机 PC Node 185/185、目标文件诊断 0、生产 build 成功，API DTO/runtime payload 不变。全库其它 999 条既有类型错误继续显性保留，禁止混修；下一包仍须重新分层、单包验收后才可继续。
- [x] `FE-P2-002-R5-B`：候选`8469622c`严格只修改`TradeTrendCard.vue`及一份真实SFC测试，以显式legend联合类型收窄保持初始/切换图例名称来自真实趋势响应；协调确认目标生产blob与主线一致、补丁clean，候选/主线真实SFC各1/1、主线完整类型998→997且目标0、生产build通过，集成为`83dafb5a`。全量Node仍有6项既有`jsencrypt`解析失败且未进入业务断言，不冒充全绿。
- [x] `FE-P2-002-R6-A`：员工固定旧工作树得到993条/313文件并提出BPM分类页未使用`exportLoading`；协调在当前主线独立校准为exit2、997条/314文件，目标页恰1条TS6133，并确认该变量无模板/API/runtime引用。旧工作树总数不作权威证据，但下一最小候选范围成立。
- [x] `FE-P2-002-R6-B`：候选`c48a2625`严格只改`src/views/bpm/category/index.vue`和一份真实SFC回归，删除唯一未使用`exportLoading`；协调独立SFC1/1、完整类型997→996且314→313、目标页0、TS6133 128→127、生产build通过并快进集成。全量Node既有6项`jsencrypt`解析失败继续显性保留。
- [x] `FE-P2-002-R7-B/R1`：累计候选`6a6a4e6b+5515ce58`严格两文件，生产仅删`src/views/bpm/processListener/index.vue`唯一无用`exportLoading`；R1只在真实SFC测试中补Pagination可观测stub并断言`total=1/page=1/limit=10`，若生产遗漏total赋值会失败。协调集成为`6624c9fc+ad154058`，主线宿主真实SFC1/1、完整类型995条/312文件、目标0、TS6133=126及生产build均通过；全量Node仍只有6项既有`jsencrypt`解析失败。R7完成后已进入`R8-A`重新只读分层，继续坚持单文件小包与真实行为门禁。
- [x] `FE-P2-002-R8-A/B`：候选`4d958f0f`严格只删`bpm/processExpression/index.vue`唯一无用`exportLoading`并新增真实SFC初始化query/list/可观测total/search reset/resetFields门禁；协调确认候选父生产blob与主线一致、无冲突集成为`b0ae51cb`。主线目标1/1、完整类型994条/311文件、TS6133=125、目标0，生产build成功；全库既有诊断继续显性保留。
- [x] `FE-P2-002-R9-A`：只读锁定AI模型工具页单一TS6133；因用户已暂缓AI交付，协调明确跳过，不修改该页。
- [x] `FE-P2-002-R9-B`：候选`5d01f412`相对`a685d6c7`严格两文件，仅删除BPM模型页唯一无用`queryFormRef`并新增真实SFC查询/分类分组/搜索回归；独立复审允许集成，协调集成为`3724f287`。主线宿主目标1/1、vue-tsc exit2但993条既有诊断且目标页0、生产build通过；完整Node221/227，6项仅为既有`jsencrypt` ESM解析失败。复审临时副本147/147不作当前全量口径，真实主线227项结果显性保留。R10-A已下发继续非AI、非UI-P1-004范围的单文件只读分层。
- [x] `FE-P2-002-R10-A/B`：R10-A在与主线前端等价源码取得vue-tsc exit2、生产993条/310文件、测试0，排除AI与UI-P1-004后锁定流程实例管理页重复未用具名`cancelProcessInstanceByAdmin`导入；真实取消仍调用`ProcessInstanceApi.cancelProcessInstanceByAdmin`。R10-B候选`665225aa`经独立复审允许集成并成为主线`e1a818d8`；主线真实SFC相关6/6，vue-tsc精确992条/310文件、TS6133=123、目标TS6133=0且父基线TS2339仍3条，生产build通过；完整Node223/229，6项仍仅既有`jsencrypt` ESM失败。
- [x] `FE-P2-002-R11-A`：只读审计剩余992条生产诊断，排除AI与UI-P1-004后锁定`bpm/processInstance/manager/index.vue:50..52`三条TS2339；根因是本地`ref([])`推导为`never[]`，API已导出`CategoryVO`且同域页面均使用`ref<CategoryVO[]>([])`。协调读取生产/API/同域惯例/既有真实SFC测试后通过范围审核。
- [x] `FE-P2-002-R11-B`：候选`ff22851b`经固定安全岗位独立目标2/2、BPM6/6、完整Node223/229、类型992→989及父/候选build复审后`ALLOW_INTEGRATION`，已集成为主线`fff3f98f`。协调主线fresh相关6/6、类型989条/309文件且目标0、生产build通过；完整Node仍仅既有6项`jsencrypt` ESM解析失败。生产只做`CategoryVO`类型收窄，API与运行时语义不变。
- [x] `FE-P2-002-R12-A`：在当前989条/309文件基线上重新分层，排除AI、UI-P1-004及高耦合编辑器后，锁定`bpm/simple/SimpleModelDesign.vue:29`唯一TS6133。`designerRef`仅绑定模板且脚本零读取；协调核对下游4个props与success emit、上游success监听，确认删除不改变事件/数据链。
- [x] `FE-P2-002-R12-B`：候选`957367f8`经独立复审`ALLOW_INTEGRATION`并集成为`13e76fa1`。严格两文件，生产只删除死`ref="designerRef"`和本地ref声明；真实Vite/Vue SFC测试锁定4个props与truthy/falsy success。协调主线fresh BPM7/7、类型989→988/309→308/TS6133 123→122且其它主要码不增、目标0、生产build成功；完整Node35文件230项=224/6，6项仍仅既有`jsencrypt` ESM解析。
- [x] `FE-P2-002-R13-A`：补齐审计在当前988条/308文件生产诊断上锁定`system/menu/index.vue:218`唯一死`refreshTable`，全仓零模板/脚本/API引用。协调独立类型与源码核验确认候选成立，并纠正员工文件数预期：同页另有任务外TS2322，所以删除后总诊断988→987、TS6133 122→121，但文件数保持308。冻结R13-B为该生产页+1份真实Vite/Vue SFC行为测试。
- [x] `FE-P2-002-R13-B`：候选`e621e7f9`经协调与安全独立复审后集成为`29051e2a`。严格两文件，生产只删系统菜单页死`refreshTable`；真实SFC测试覆盖初始化查询、过滤/handleTree列表、搜索重查与展开/折叠。协调主线目标+相关13/13；完整类型987条/308文件/TS6133=121、完整Node225/231且6项仅既有`jsencrypt`、生产build成功。安全首审旧基线误判已由R1纠正，当前HEAD与候选父PC tree完全一致。
- [x] `FE-P2-002-R14-A`：当前987条/308文件/TS6133=121的只读分层完成，排除AI、UI-P1-004及高耦合页面后锁定`erp/home/components/TimeSummaryChart.vue`唯一死`formatDate`导入。目标文件无其它诊断；真实调用仅ERP首页销售/采购两处，API输入均为`{time:string,price:number}[]`。协调读取生产、调用方和API类型链后通过范围审核。
- [x] `FE-P2-002-R14-B`：候选`7b36098e`经固定安全`ALLOW_INTEGRATION`后无冲突集成为`caf54227`。严格两文件，生产仅删`TimeSummaryChart.vue`未使用import；真实SFC测试锁定初始空source及销售/采购/再次更新。协调/安全独立目标1/1、完整Node226/232且6项仅既有`jsencrypt`失败、类型987→986/308→307/TS6133 121→120且目标0、生产build均通过；主线再次目标1/1。R14-B验收关闭，R15-A从986条/307文件/TS6133=120基线继续非AI、非UI-P1-004单文件只读分层。
- [x] `FE-P2-002-R15-A`：固定PC工作树完整类型为986条/307文件/TS6133=120；排除AI、UI-P1-004和高耦合页后锁定`erp/purchase/supplier/index.vue`唯一死`dateFormatter`导入。协调完整类型复跑exit2，并直接核对该导入零模板/脚本引用、真实Supplier API查询/分页/搜索/重置/导出/删除链及测试目录无专用用例；R15-B冻结为该生产页+1份真实SFC测试，预计986→985/307→306/TS6133 120→119。
- [x] `FE-P2-002-R15-B`：候选`34d159ce`经安全岗位`ALLOW_INTEGRATION`后无冲突集成为`f29e8402`。严格两文件，生产仅删供应商页死`dateFormatter`导入；实施/协调/安全目标与相关ERP、完整Node既有失败集合、父候选类型986→985/307→306/TS6133 120→119及生产build均一致，主线目标1/1与build再通过。完整主线`c7df32c5`已构建并只替换latest nginx，双health、深链、MIME及server/三数据容器不变门禁通过。

## 8.11 Task ARCH-P2-001：冻结 AI 大类小步拆分

**责任岗位：** 固定后端领域会话。只允许机械迁移既有行为，不得借拆分改变 inventory/report 数据范围、项目知识 chat、failed retry、监听器失败或其它待用户裁决语义。

**阶段 A 审核：** 当前权威 `ProjectAiAnalysisServiceImpl.java` 为 1391 行；协调独立核对 7 个事务方法、27 个单测、3 个真实 MySQL IT、10 个主要依赖、五条 analyze 内部 create/complete self-invocation 及 project 行锁。执行会话的只读职责/事务/拆分报告与源码一致，E0 审核通过。

- [x] 只读盘点职责、入口、依赖、事务、行锁、现有自动化、冲突和回滚点；每个候选生产文件最多 3 个。
- [x] `ARCH-P2-001-R1` 执行提交 `2ef6c5b6` 仅新增 `ProjectAiThresholdPolicy`、修改冻结 Impl 并增加策略行为测试；默认值、规则类型、BigDecimal、appliedRules/evidence、异常、API、事务和任务行为保持，协调集成为 `58c1a60b`。
- [x] R1 已取得缺类编译 RED；执行会话策略 2/2、Impl 27/27、本机 Docker MySQL IT 3/3、compile 成功；协调本机 Docker 独立 29/29 并完整编译，安全岗位独立复审无返工。
- [x] R2 提交 `64a91dd3` 仅新增 lifecycle coordinator、修改 façade 和三份测试装配/行为文件；协调目标 worktree 55/55，实施岗位本机隔离 MySQL 3/3 与 clean compile，安全复审确认 façade 事务、project 行锁、非 project 普通查询、report 白名单、taskNo/状态与 analyze self-invocation 等价。复审方自身 MySQL reactor 超时未冒充通过；提交已集成为 `1ccf95ac`。
- [x] R3-A `d94c03cc` 严格3文件，只机械搬移project facts→metrics/findings/evidence/summary；实施定向56/56、隔离MySQL3/3、clean compile，安全目标提交28/28+compile，协调fresh assembler+Impl+coordinator 33/33与compile均成功，merge-tree/目标blob核对后集成为`a0169af1`。
- [x] R3-B累计生产/测试补强已集成为`f6b242cf+d84c1691`；实施定向60/60、隔离MySQL3/3、clean compile，安全独立62/62+compile与协调集成态62/62均通过，cost-apply组装语义保持。
- [x] R3-C提交`7534b340`严格3文件机械抽取material-requisition assembler；实施缺类RED、定向53/53、隔离MySQL3/3、clean compile638源文件通过。安全独立复审目标30/30与完整reactor compile通过、无返工；协调集成为`bd7c434c`并在当前主线本机Docker取得Impl27+assembler3=30/30、BUILD SUCCESS。R1/R2/R3-A/B/C机械拆分全部验收完成。

## 8.12 Task BE-P2-001：审批首节点后永久不可撤回

**责任岗位：** 固定后端领域会话负责业务/BPM小包；固定环境会话负责 schema/迁移与正式入口接线；固定后端安全会话在独立写集上推进 operation-log object scope，后续再参与目标审核。产品口径已确认，设计见 `docs/superpowers/specs/2026-08-13-approval-withdrawal-node-gate-design.md`，执行见 `docs/superpowers/plans/2026-08-13-approval-withdrawal-node-gate.md`。

- [x] 只读审计现有计划、费用、领料与非 Flowable 本地生命周期入口；确认当前 status/processInstance/history 都不能作为“首节点已经过”的永久事实。
- [x] 用户裁决：规则只适用于计划/费用/领料等真实审批申请；草稿/待提交可取消，已提交但未完成真实审批用户节点可撤回，完成任一非 `StartUserNode` 后永久禁止；合同/技术/工序/外协/项目本地 cancel/void 不变。
- [x] `BE-P2-001-R2-A/R1`：BPM同步`BpmTaskCompletedEvent`及真实listener fail-loud行为已审核集成为`fa116c7a+341f5247`；目标5/5与BPM fresh compile通过。事件在runtime查询前发布、最后节点不丢、StartUserNode照常发布供项目listener排除；publisher/listener异常原样传播。父/candidate组合的8个既有Mockito夹具error同形同数，不冒充GREEN，也不阻断目标包。
- [x] `BE-P2-001-DB-R1-R1`：计划审批三个marker字段、fresh schema/幂等迁移、正式Upgrade入口/两Compose接线已审核集成为`a084e2cf`；EntryContract61、Compose config与隔离MySQL24/24通过。共享正式Upgrade随后连续两轮exit0，列形状、既有业务数据、routine/locks及五服务容器身份均正确且不变。
- [x] 计划审批marker服务累计候选`63dec0d9+9800f97e`已在协调独立59/59后集成为`c4610104+61a6cf8e`：PROCESSING/SUBMITTED、三marker任一已有即零写、终态/迟到、tenant/null/空参数、TenantUtils正常/异常恢复及update 0/2/异常fail-loud均有真实行为断言。同步项目listener候选`ad6d94da`严格2文件，默认/动态流程键、`StartUserNode`精确排除、tenant解析及异常传播审核通过并集成为`2e297597`；候选fresh reactor22/22、计划79/79、BPM5/5，主线640生产/220测试源重编译后79/79通过。普通 UserTask 即使自动通过仍写 marker，仅精确排除 `StartUserNode`，tenantId + processInstanceId 锁行。
- [x] `BE-P2-001-R2-D-IT-R1`候选`4da26970`严格只新增Java IT和BPMN测试资源，协调在全新带标签MySQL 8.4上从候选源码离线安装BPM reactor19/19，再取得真实Spring+Flowable/MySQL IT4/4、计划61/61、BPM事件5/5并集成为`e949633b`。已证明listener失败同时回滚task complete+marker、两独立Spring事务marker set-once、`StartUserNode`不写、普通节点写及跨租户/未知流程零副作用；临时容器/卷/网络均清零。该证据只关闭节点完成事务前置，不扩展为task-vs-withdraw或BPM cancel回滚。
- [x] `BE-P2-001-R2-D/R2`状态机累计候选经安全岗位终审ALLOW后已集成为`a6cb74ca+0a06f48a+a0952343`：DRAFT cancel、未过节点SUBMITTED/PROCESSING withdraw、marker拒绝及withdraw-first迟到completion同步回滚；R2精确断言`PLAN_APPROVAL_STATUS_INVALID(1050400702)`并保留Future/runtime/history/marker/log/BPM cancel门禁。实施隔离MySQL/Flowable8/8、计划扩展109/109与compile通过；协调主线全新重编译640生产/222测试源后Service79+Gate5+Listener8=`92/92`、0 failure/error，状态机E2验收完成。
- [x] `BE-P2-001-R2-E/R1`：生产候选`21745035`严格新增`POST /cancel`、update权限、id/reason NotBlank+Size500并委托已集成状态机；仅测试R1`ca090a80`明确LoginUser dept40，补齐cancel精确user/dept/id/reason、blank/501/missing-id各自400+零Service，以及withdraw允许/403运行时门禁。安全累计终审16/16+compile后ALLOW；协调集成为`92434202+0008a737`并在主线全新编译640生产/222测试源后取得Controller9+Runtime7+Service79+Listener8+Gate5=`108/108`、compile成功。实现/测试门禁完成，当前进入最新server热部署与HTTP/UI E3。
- [x] PC 计划审批`BE-P2-001-PC-R1`已审核集成为`99c27384`：DRAFT显示取消，SUBMITTED/PROCESSING显示撤回，终态隐藏；复用原因Dialog/session guard/action lock，空原因零请求、双击单POST、仅data=true成功并刷新列表/同ID详情。协调候选目标15/15、项目全量143/143、生产build，以及主线目标15/15/build均通过；前端不读取或推断marker，未改共享axios/operation-log。后端状态机、Controller与HTTP/UI E3仍独立后续。
- [x] `BE-P2-001-PC-R2-E3-PREFLIGHT-R1`只读执行矩阵已审核：页面`maxlength=500`允许截断后的合法500字符请求且wire不得超过500；direct HTTP 501由后端`@Size`拒绝并保持Service/BPM/业务/marker/log零副作用。DRAFT cancel、无真实节点withdraw、首节点后拒绝、终态隐藏、空白零请求、双击单POST、失败保留、logout/深链及角色fixture均已冻结；此项仅为E0执行设计，等待新server后运行。
- [x] `BE-P2-001-PC-R2-E3-RUNTIME-PREFLIGHT-R1`已完成匿名真实运行态核对：`/admin/project/plan-approval`精确回登录深链，未读默认凭据、零业务写入；已登录菜单/route/list/detail/按钮与operation-log仍依赖QA账号和fixture marker，不重复匿名或静态预检，不把前置依赖定性代码故障。
- [x] `UI-BE-P2-001-R2-E3-PREFLIGHT-R1`已用fresh A-normal/user229取得真实只读证据：login/permission-info code0，计划菜单文本存在但不可见、操作日志查询false、零业务写入；logout及匿名计划深链保护通过。当前按依赖HOLD，工装`planCancelPermission`摘要不作为新权限码，后续以fresh permission-info精确核对`project:plan-approval:query/update`与`project:operation-log:query`。
- [x] `QA-BE-P2-001-R2-E3-PREFLIGHT-R1`只读执行清单已审核为E0：覆盖DRAFT取消、SUBMITTED/PROCESSING未过真实节点撤回、首真实UserTask后永久拒绝、终态/重复/权限/原因长度/并发零副作用及plan/BPM/log/marker后置。QA工作树仍为旧`0384895c`，其中缺新Controller/marker/listener不代表当前主线回归；零登录、零写入、零残留。真实执行继续等待最新Controller/server、正式BPM定义/审批账号和可安全处置fixture，不需要新增产品裁决。
- [x] `QA-BE-P2-001-R2-E3-RUNTIME-PREFLIGHT-R1`使用唯一bootstrap/tenant1正式login/logout与只读API，确认当前运行版process-definition list/simple/get/page均无`project_plan_approval`；跨A/B租户的角色、用户和流程读取均按隔离边界403，不能据此外推目标租户缺定义或权限失败。协调主线已确认新`/cancel`存在，旧QA checkout静态结果不计回归；现由安全岗位冻结正式model API部署/权限/租户序列，ENV READY后用合法目标租户会话复用或部署定义，并以cancel/withdraw/approve/reject把唯一前缀fixture推进合法终态，不物理删除。
- [x] `ENV-BE-P2-001-R2-E-SERVER-HOT-R1`：精确`0008a737`已完成server-only重建与热替换；运行镜像`sha256:29af3f18…`、OCI revision一致，48080/8080均UP，PC/H5资源与深链通过，未认证`/cancel`返回业务401而非404；nginx及MySQL/Redis/pgvector ID/StartedAt未变，旧`a0952343`候选标签已删且旧server回滚标签保留。Maven使用skipTests，不冒充测试或已认证E3。
- [x] `BE-P2-001-R2-F-CATEGORY-GATE`：用户批准的`project_approval`租户分类、A完整模型更新、B带分类创建及后端缺失/空白category入口400门禁已完成。后端候选`28acc669`严格2文件，经协调隔离21/21、BPM clean compile、diff-check及安全`ALLOW_INTEGRATION`后集成为`dc56f023`；主线复验21/21和clean compile通过。环境按精确`dc56f023`完成24模块package、server-only镜像替换与回滚标签，运行digest/OCI revision=`sha256:a07202eb…619`/`dc56f023`，双health、PC/H5资源及无秘密ENV marker SHA=`EDE1F7C3…F9DE`通过，nginx和三数据容器未替换。未增加DB默认、可空迁移或Service循环依赖；该定向修复子项达到E2。
- [x] `QA-BE-P2-001-BPM-ROLE-PREP-R1/R6/R10/R11/R12/R13/R14/R15`：A/B角色、菜单、账号、分类、模型和定义前置已完成。R15冻结execute仅一次且exit0：A复用category/model/active v1 definition、update0/deploy0；B创建category/model并唯一deploy1后取得active v1 definition；两边association与执行语义BPMN均通过。协调复算READY/A/B三SHA、解析30条正式HTTP 200/code0并确认秘密字段扫描0；BPM前置达到`READY_FOR_PLAN_E3`。费用/领料撤回入口不扩张。
- [x] `QA-BE-P2-001-R2-E3-PLAN-R1`：计划状态机、BPM、日志、项目守卫及PC/UI E3全部通过。R4续跑从R3恢复checkpoint继续，只读确认role172=111、临时角色180–185不存在、A/B六用户原角色精确、计划2–5与项目仍在；本轮恢复写入0，34/34正式API均HTTP200/code0。A/B随后正式停用并由fresh bootstrap再次确认status1。计划及关联项目按`PRODUCT_APPROVED_AUDIT_HISTORY`保留，cleanupFailure=0；`BE-P2-001`与`BE-P1-001`关闭。
- [x] `BE-P2-001-R2-G-BPM-DINGTALK-SKIP`：候选`46d9511d`相对`28acc669`严格两文件，通过协调规格审核与固定安全岗位`ALLOW_INTEGRATION`后集成为`5b8f8d01`；执行、独立复审与主线fresh组合测试均10/10，主线19模块clean compile通过。完整HEAD`e4da66d7`24模块package与镜像构建exit0，仅替换server为`sha256:4ffe7cfc…72969`且OCI revision一致，双health通过，nginx及三数据容器不变，回滚标签可用。计划5旧server因通知返回1002013000，部署后同一task唯一approve code0并完成流程，证明运行态阻塞解除。通用短信/验证码、钉钉客户端、手机号、DB、配置和Flowable状态机零改动；G子项达到E3。设计`b2a0d619`，实施计划`037382d5`。

## 8.13 Task UI-P1-004：六类详情统一操作轨迹

**责任岗位：** 固定 PC 前端会话已完成共享组件和六页接线；固定后端安全会话已完成object/project/contract scope与Controller，并在不抢后端领域BPM写集的前提下实施工作汇报create最小日志包；固定后端领域会话专注计划审批事务门禁和后续状态机；UI/QA岗位做真实验收。设计见 `docs/superpowers/specs/2026-08-13-project-operation-timeline-design.md`，执行见 `docs/superpowers/plans/2026-08-13-project-operation-timeline.md`。

- [x] 只读审计确认 operation-log 当前只放行 outbound/signoff；合同 void 日志 projectId 为空，绑定类有 projectId；工作汇报当前无统一日志写入；六个详情页均未接共享面板。
- [x] 用户裁决：项目详情显示项目动作和对应合同 bind/unbind/transfer；合同详情只显示 contract_void；费用/领料/计划显示既有动作；工作汇报首包只记录真实 create，不虚构 update/delete/submit。
- [x] `UI-P1-004-PC-R1/R1`：共享operation-log三scope API/面板、失败保留、重试、permission gate、requestId竞态及完整标量scope监听已审核集成为`9c6078f4+2be07b2d`；目标9/9、project127/127、UI34/34及生产build通过。
- [x] `UI-P1-004-BE-R1-A`：object scope集中allowlist、父项目可见/未删除和六类业务对象真实归属校验已审核集成为`ad317d5d`；显式拒绝project/project_contract，service+H2 MyBatis 29/29与compile通过。
- [x] `UI-P1-004-BE-R1-B/R1`累计候选`22c458aa+3c0276e8`已审核集成为`4fe7049f+01676365`：project/contract scope的Service→可见性→DataPermission→Mapper真实链路、合同混合可见性与查询前拒绝、OR/NULL/tenant/LIST/COUNT均由隔离MySQL 11/11覆盖；主线Controller/MyBatis/Service 40/40通过，临时容器/卷清零。
- [x] `UI-P1-004-BE-R1-C` Controller入口候选`8efb3057`已审核集成为`7e908818`：只在现有Controller增加`project-page`与`contract-page`，统一要求`project:operation-log:query`、使用`PageParam`并委托已集成Service；未在Controller复制可见性、租户或SQL规则，旧`/page`不变。协调候选及主线Controller/Service/MyBatis组合43/43通过；尚未冒充真实HTTP/E3。
- [x] 工作汇报写入包累计`31a08842+179c8f02`已集成：只在mobile可信`loginUserId/loginDeptId`真实create写`project_work_report/work_report_create`，通用create不写日志，快照仅reportId/projectId/processTaskId/reportDate/progressPercent。R2补齐真实service顺序replay、两事务并发DuplicateKey loser恰一report/log且无二次task/project update，以及task/project更新返回0或异常、operation-log异常的事务回滚。执行方全新MySQL8/8、既有独立复审MySQL2/2，协调服务回归53/53和compile通过；协调自建MySQL工装三次均在测试前失败并清理为0，未冒充候选结论。生产包完成E2，等待部署与真实HTTP/UI E3。
- [x] PC页面接线首包`UI-P1-004-PC-R2`已集成为`59a12032`：项目+合同两页分别使用project/contract scope，权限、详情关闭与快速切换stale门禁已通过。
- [x] `UI-P1-004-PC-R3/R4`累计集成为`00b76190+2ded52ef`：费用/领料/计划详情使用响应返回的真实projectId/id挂object scope，operation-log query权限gate，快速切换只保留最新scope；Dialog在`close`开始即清详情和失效generation，真实close已发生/closed未发生时释放旧请求也不能回写。协调独立候选4/4、project165/165，主线定向48/48、project165/165及生产build通过。
- [x] `UI-P1-004-PC-R5`已集成为`ecbd76ba`：工作汇报详情按真实响应projectId/id挂object scope，permission gate、关闭失效和快速切换stale门禁由真实挂载SFC覆盖；候选相关29/29，主线operation-log相关167/167及生产build通过。至此六类详情页面接线全部完成，仍不冒充后端scope/日志写入或E3。
- [ ] 既有项目/合同/费用/领料四类负向、费用/领料空基线失败重试及计划真实非空历史2/3/3/3条日志证据保持；空基线不证明旧行保留，项目/合同正向、workReport安全process-task和delayed stale仍未验证。后续R2三次均在仓外项目定位、SPA等待或permission摘要解析工装处失败，业务写入始终0；最后R3已按硬预算停止，不允许R4。QA已精确恢复role172原111项、确认A-normal operation-log权限false并停用A/B为status1。总项继续E2；若未来继续，必须重新设计确定性工装/fixture，不复用本轮重试链。

## 8.14 Task FE-P2-001：H5费用申请数字精度首包

**责任岗位：** 固定移动前端与后端领域会话已分别完成H5精度和请求VO校验包；QA/UI在应用热部署后执行真实请求和页面E3。设计见`docs/superpowers/specs/2026-08-13-mobile-cost-precision-design.md`，实施见`docs/superpowers/plans/2026-08-13-mobile-cost-precision.md`。

- [x] 用户裁决：首包只做费用申请；项目ID规范由协调确定，但不得经过JavaScript浮点数；金额必须精确、正数且最多两位小数。
- [x] `FE-P2-001-R1-A/R1`：H5费用projectId/amount规范化字符串、正Long/16+2金额负向、列表无浮点、正式金额响应仅string及类型行为门禁已审核集成为`eff7db9f+f73004b3`；协调主线48/48、`vue-tsc --noEmit`和生产build430 modules均成功。
- [x] `FE-P2-001-R1-B`：移动费用请求VO的`@Positive`、`@DecimalMin("0.01")`与`@Digits(integer=16,fraction=2)`及JSON精确绑定测试已审核集成为`f1627256`；字符串高位Long和`0.10`绑定精确，非法值被Bean Validation拒绝。候选与主线组合10/10、project-biz compile/fresh compile通过。
- [x] `cf6edcd5`费用精度主线server/nginx已构建并热替换；48080/8080、PC/H5/API/MIME通过，MySQL/Redis/pgvector容器身份未变化；未等待operation-log、AI或低优先级UI。
- [x] 普通精度、页面与指数E3全部通过并完成清理：QA GET确认两条UI费用amount均为`0.10`，两费用、fixture项目、旧指数探针和临时项目全部正式删除且已知残留0；高位ID/`0.10`真实wire保持JSON string，页面三位小数/0/指数零POST、双击仅1 POST、logout/storage清理均通过。指数修复`7ba01f5e`已随server revision`4bf7ccf0`/digest`sha256:3740c8e0…`部署；A-normal独立真实API会话发送数字/字符串`1e2/1E2`四项均HTTP200/code400，四个互不为前缀的applyNo均total0/ids空，意外创建0、残留0。A/B最终status1，`FE-P2-001`达到E3关闭。
- [ ] 领料数量/单价、PC金额、合同金额及全仓Long治理留给后续独立包，不从本首包外溢。

## 8.15 Current product decisions：AI、权限与UI优化

- `SEC-P2-001`：库存分析和经营报表分析属于管理层能力，当前按既有角色/按钮权限与租户隔离开展E0设计启动；不建立仓库—用户/部门/角色ACL、不增加`warehouseId`项目权限模型。后续真实验收仍须覆盖管理/无权限角色的403与可见性。
- `REQ-011 / AI-E3-001`：用户于2026-08-20裁决AI业务功能可以开始动工，并在推荐方案展示后指示继续；当前恢复开发与E0设计启动，不冒充实现或E3。首包不启用通用`yudao-module-ai`，不新增知识问答、failed reset或PC AI页面，不修改冻结`ProjectAiAnalysisServiceImpl`。
- Qwen凭据：采用租户级专用DB凭据，不存明文；必须覆盖掩码、轮换、审计和独立权限。Provider禁止从env/file/BPM/generic `ai_api_key`回退。库存/报表按既有管理角色和租户，不增加仓库ACL。
- `UI-P2-001`：允许实施但优先级低。H5首包`16e32791`覆盖全局`focus-visible`、`prefers-reduced-motion`和底部导航语义；次包`0bf2ce04`补main/skip link；R3`884920d8`建立费用字段关系，R4`492d7791`修复品牌资源，R5`e996f737+cbe4446d`闭环领料动态ARIA；R6-B至R12-B依次区分首页重试、申请/待办、出库/签收、返工和工序交接多记录动作。R13-B已集成为`6fab2ca7`；R14-B已集成为`4edebf44`，以task.id+processName形成多工序动作唯一非敏感accessible name，保持可见文案、API、路由、分页、刷新、卡片、CSS与触控不变。协调候选目标19/19、全量219/219、生产build和主线目标19/19全部通过；nginx-only热部署后运行revision=`4edebf44`，双health、PC/H5深链、JS/CSS/SVG MIME通过，server和三数据容器未重启。真实读屏、物理键盘触控、对比度仍另行分包。

## 8.16 Task AUTH-P1-001：PC/H5免租户账号密码登录

**状态：设计已获用户批准，实施中。** 权威规格：`docs/superpowers/specs/2026-08-18-tenantless-account-login-design.md`。

- [x] 产品口径：PC/H5登录页只保留账号、密码、登录按钮及启用时必须显示的CAPTCHA；不要求填写租户，移除记住密码、忘记密码、手机、二维码、注册和第三方入口。
- [x] 身份口径：未删除的有效账号在所有租户间全局唯一；后端按账号确定租户，禁止遍历租户试密码或由客户端猜租户。
- [ ] 数据包：预检现有有效账号冲突，增加只约束未删除用户的全局唯一索引，修正开发seed冲突，并完成幂等/并发/异常清理的隔离MySQL验证。
- [ ] 后端包：集中实现全局账号定位与所有用户名写入口校验；登录/刷新响应返回权威`tenantId`，旧客户端头仅作一致性校验，受保护接口租户隔离保持不变。
- [ ] PC包：移除租户发现和非目标登录入口、移除密码持久化，登录成功只采用响应`tenantId`。
- [ ] H5包：移除租户字段与租户发现，登录成功只采用响应`tenantId`。
- [ ] 发布门禁：数据库迁移和后端必须先于隐藏租户的客户端部署；完成后端/PC/H5自动化、双租户真实API、PC/H5真实浏览器、刷新/退出/匿名深链和跨租户隔离E3。

## 9. Task QA-E3-001：真实用户多租户验收

**角色：** 真实用户测试工程师。用户已决定改用共享开发 Docker。必须在最新 server/nginx digest 部署且确认 MySQL/Redis/pgvector 容器 ID 与 StartedAt 未变化后，由固定 QA 会话 `019fe978-fd8d-7843-8677-78038c166bcf` 继续真实 E3。

- [ ] **Step 1: 建立共享开发环境本轮证据基线**

  记录新 server/nginx digest、源码 SHA、host health、PC/H5/API 与数据容器未重启证据；只使用一个引导超管账号并通过页面或公开登录 API 真实登录。凭据存放在仓库外状态中，不得输出明文；所有测试数据使用统一新前缀。

- [ ] **Step 2: 管理员创建组织和权限**

  使用唯一超管通过页面或正式 API 创建租户 A/B；各创建租户管理员、普通用户、只读用户、跨部门用户和无权限用户；创建角色并分别设置菜单、按钮和数据范围。创建过程本身要验证表单、列表、详情、新增、编辑、禁用和删除功能，不得创建第二个平台超管。

- [ ] **Step 3: 每账号真实登录**

  完成配置后退出超管。每个账号通过登录接口或页面取得自己的 token；记录 userId、tenantId、roleId，不记录密码/token 明文。禁止复用超管 token 或篡改 header 冒充角色。

- [ ] **Step 4: 执行权限与 CRUD 矩阵**

  覆盖租户、账号、角色、项目、合同、审批、附件的列表、详情、新增、编辑、删除/作废；租户本身不执行删除成功用例，而要验证单删/批删 API 均拒绝且无副作用。覆盖跨租户、同租户无范围、无菜单直调 API、只读写入和禁用账号。

- [ ] **Step 5: 执行表单和认证矩阵**

  覆盖错误密码、token 失效/登出、必填、长度、格式、金额、日期、附件、重复提交和并发提交；另以已登录租户账号证明平台超管停用租户后新登录与现有 token 请求均立即拒绝，全部 access/refresh token 被注销，重新启用后旧 token 仍为 401，重新登录后才恢复操作。

- [ ] **Step 6: 验证副作用**

  新增/编辑后重新查询；删除/作废后核对页面、API、数据库、关联事实和审计日志；403/404 不得泄露对象存在性。

- [ ] **Step 7: 清理并出具统计**

  输出总用例、通过、失败、阻塞、未执行；输出数据创建数、成功清理数、失败清理数；通过正式 API 清理可清理测试业务数据，租户按产品规则停用而不删除。不得停止、重建或清空共享 MySQL/Redis/pgvector；应用容器是否保留由协调统一决定。

**第一阶段审核结果：** 隔离 run `e3-20260810-qa001` 已完成 Step 1–3，并执行系统租户/账号/角色、认证和负向写入子矩阵；协调独立核对 2 个租户、8 个显式角色、10 个账号/10 个独立会话、证据 SHA256 0 mismatch 以及 Down 后容器/卷/网络 0 残留。Step 4–7 仍需覆盖项目、合同、审批、附件、完整表单/并发、副作用与浏览器路径，不能把第一阶段写成整体 E3 完成。

**R2A 审核结果：** 旧基线 run `e3-20260810-r2a-102819` 真实创建租户 A/B 和 4 个部门后，在自定义角色/账号前由套餐门禁停止：两个租户的 simple 菜单均缺项目根 `7800`，却含租户/套餐平台菜单。该事实直接验证已确认的 `SEC-P1-002 / REQ-013`，无需再次产品裁决；run 基线落后且不得作为最终 UI/E3。QA 已完成精确 Collect/Down，协调独立核对容器/卷/网络及 `49080` 均为 0。待合同权限、项目删除、租户生命周期/输入与套餐菜单 P1 全部协调集成后，使用当前权威基线重新执行 Step 1–7。

**当前开发环境测试决策：** 当前镜像和 11 个独立账号已把真实测试推进到业务阶段；H5 55 条分页、退出/第二账号、合同附件正负链路、PC 租户日期保时、首页失败重试和租户头/403 会话语义均已完成。合法费用 create 的 code500 已由 server 栈定位到 `project_cost_apply.plan_approval_id` 缺列；共享只读核对还发现 requisition 同列与 `project_list_column_def.deleted` 缺失。先在隔离 MySQL 完成 list-column pre-seed R6 并审核，再讨论正式共享 Upgrade；禁止手工改库、Clean/seed 或重启三数据容器。移动重复 POST 修复独立走代码验收和热部署，不与 DB 漂移互相掩盖。

**本轮 QA 审核结果：** 接受 bootstrap + 2 tenant_admin + 8 个业务账号独立 login/profile；接受 A/B 页面 tenant-id=164/165、A 55 条合同与 B 空态、API/页面无权限 code403+msg、403 后会话保持、租户停用时序和正式收尾。费用 R4 唯一 applyNo 正式查询 total=0；合法费用 create 仍为 DB 缺列 code500，不写成成功。R6 正补停用后同一页面 response body code401/sessionStorage；结束后 A/B 必须再次 status=1。未操作 Docker/DB 直写。

### 9.1 Task AI-E3-001：真实 Qwen 与 AI 全链路验收

**状态：正在解决（恢复开发，E0设计启动）。** 用户于2026-08-20明确“AI业务功能可以开始动工”，并在推荐方案展示后指示“继续”。本节恢复为当前开发计划；本记录仅代表裁决与设计启动，不代表实现、部署或E3完成。

**凭据与范围前置：** Qwen采用租户级专用DB凭据，禁止明文，须有掩码、轮换、审计和独立权限；Provider不得从env/file/BPM/generic `ai_api_key`回退。任何key仍禁止进入Git、台账、截图、日志或聊天。首包不启用通用`yudao-module-ai`、不新增知识问答/failed reset/PC AI页面、不修改冻结`ProjectAiAnalysisServiceImpl`；库存/报表仅沿既有管理角色和租户，不建立仓库ACL。

**历史审核状态：** `AI-E3-001-E2` 曾证明server-only egress、configtree secret、host/PC/H5、数据库/verifier、脱敏与精确清理，但真实embedding/chat各1次均为上游HTTP401，因此从未形成真实模型成功证据。该旧文件注入方案已被新产品决定取代，不继续复跑。库存分析和经营报表分析恢复后按既有管理角色/`project:ai:*`权限及租户隔离验收，不建立仓库ACL或叠加项目数据范围；项目知识chat入口和failed任务retry/reset仍需在恢复AI范围时另行确认。

- [x] **环境 E2：** 唯一 run 已证明基础环境隔离、Qwen 模式仅 server 增加专用 egress、secret 不进入 inspect environment/log、host/前端/数据库/verifier 与精确清理通过；真实模型成功响应仍由下一项跟踪。
- [ ] **真实模型连通：** 分别调用真实 `text-embedding-v4` 与 `qwen-plus`，记录脱敏的模型名、HTTP、时延、向量维度和非空回答；覆盖无效 key、超时、限流、空 choices/embedding、非 1024 维与上游 5xx，错误必须显性且不泄露 key。
- [ ] **知识链路：** 使用租户 A 的真实项目数据完成知识源扫描、分块、embedding、pgvector 写入、重复重建幂等、删除源数据后的派生向量清理；检索返回相似度、来源和仅授权项目证据。
- [ ] **带引用问答：** 普通用户用真实问题触发检索与 Qwen 回答；回答必须引用可访问证据，引用不可访问/缺失时 fail-closed；无相关证据不得编造业务结论。
- [ ] **五类业务分析：** 项目、费用申请、领料申请、库存、报表均以真实业务数据触发，验证任务状态、结果、风险等级、指标、证据、反馈、重试、失败和定时任务；同一幂等键不得产生重复成功结果。
- [ ] **租户与角色矩阵（恢复后）：** 租户 A/B、持有管理角色AI权限的用户与无AI权限用户分别真实登录；覆盖列表、详情、触发分析、查看结果、反馈、知识检索、直接 API 越权。库存分析/经营报表不额外引入部门、仓库或项目ACL；跨租户必须无泄露，403/404 不得暴露对象存在性。
- [ ] **真实页面：** PC 与 H5 AI 页面使用上述账号和数据完成加载、空态、生成中、成功、失败、重试、引用跳转、长文本、移动端布局和可访问性审查；截图、网络和控制台证据齐全。
- [ ] **统计与清理：** 输出模型调用、入库文档/分块、检索、问答、五类分析、权限用例的通过/失败/阻塞数；清理测试业务数据、派生向量、O13 容器/网络/卷和仓库外临时状态，报告任何残留。

## 10. 审查与集成流程

每个实施任务按以下顺序：

1. 固定会话返回任何任务外缺口、阻塞、测试失败或新需求时，协调会话先做只读证据核验和影响分析，并单独向用户说明事实、现有产品口径冲突、修改建议和影响；用户确认前不得写入候选区、台账或计划，不得分配修改任务。
2. 只有用户明确确认需要处理后，才将确认项关联已有台账 ID 或新建 ID，由协调会话指定唯一固定责任岗位、写入范围和验收门禁；UI/测试岗位不得自行修复。
3. 固定实施会话在任务完成、确认真实阻塞或发现需重新分配的新问题时主动回报；提交时必须给出 SHA 和完整验证报告。协调会话只根据这些任务级报告登记台账，状态先进入 `待验收`。
4. 协调会话执行第一遍规格审查，只读比较任务和 diff；遗漏或越界则退回同一固定实施会话。
5. 规格通过后，协调会话执行第二遍代码质量审查，检查安全、边界、测试真实性和可维护性。
6. 质量问题退回同一固定实施会话修复，并由协调会话复审。
7. 两遍审核通过后，协调会话在主工作树独立运行验证，再集成提交。
8. 协调会话更新 `docs/PROJECT_LEDGER.md`，禁止另建进度文档。
9. 每个开发任务完成后立即完成上述审核、独立验证及所需 E3；同一责任会话在上一开发任务验收前不得领取下一开发任务。只有显式外部阻塞时才可切换到写集不冲突的工作；已有待验收项优先于新开发，直接解除验收阻塞的修复除外。
10. 全部构建、测试、运行和验收直接在本机宿主执行；容器使用本机 Docker 镜像/容器，真实 UI/API 使用 `127.0.0.1:8080` 本地开发服务。Codex 沙箱、O13 和其它临时沙箱环境不得作为通过证据；只有沙箱证据的任务必须在本机重验。共享 MySQL/Redis/pgvector 继续受数据保护门禁约束。

## 11. 完成定义

项目不能仅因单元测试通过而宣称完成。最终完成必须同时满足：

- 所有 P1 条目为 `DONE`，无开放 P0。
- 最新开发 server/nginx、PC/H5/API 入口、管理员登录达到 E3 前置条件，且 MySQL/Redis/pgvector 容器未被替换或重启。
- 多租户、多角色、越权、CRUD、表单和删除副作用真实用户矩阵达到 E3。
- 后端相关测试、前端测试、类型检查和生产构建均有本轮 exit 0 证据。
- 所有实施提交通过协调会话分开的规格审查和代码质量审查。
- 台账是唯一状态来源，没有重新产生平行计划或进度日志。
