# AI Assisted Analysis Dashboard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 完成 `MAT-016-A` 至 `MAT-016-G`：每天定时并支持手动刷新一个独立 PC“AI辅助分析”总看板，展示项目经营摘要、成本风险、库存预警、费用异常和管理建议，并为每条结论提供当前权限范围内的来源明细。

**Architecture:** 新增独立 `service/ai/dashboard` 领域，不向冻结的 `ProjectAiAnalysisServiceImpl` 增加职责。一次 dashboard run 记录租户、数据范围指纹、分析日期、触发方式、状态与规则版本；结构化事实仍落在现有 AI task/result 体系并关联 run。项目/费用来源继续走现有 AI 数据权限规则，库存/经营报表按现有管理角色权限；Qwen 只消费最小结构化事实生成文案，失败时保留指标和规则结果。定时任务生成 `ALL` 管理范围快照，受限数据范围用户只能读取或手动生成与自身 scope fingerprint 一致的快照。

**Tech Stack:** Java 17, Spring Boot, Quartz `@TenantJob`, MyBatis-Plus, MySQL 8.4 JSON/generated columns, existing project data-permission framework, Vue 3, TypeScript, Element Plus, ECharts, Vitest/Node SFC tests, Playwright E3.

---

## Task 1: `MAT-016-A` 建立运行、快照关联和并发门禁

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/dashboard/ProjectAiDashboardRunDO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/dashboard/ProjectAiDashboardRunMapper.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiAnalysisTaskDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiAnalysisResultDO.java`
- Modify: `db/schema.sql`
- Create: `db/project_ai_dashboard_run_migration_20260821.sql`
- Modify: `db/project_database_migrations.sql`
- Create: `script/docker/tests/ProjectAiDashboardRunMigration.Tests.ps1`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/dal/mysql/ai/dashboard/ProjectAiDashboardRunMapperTest.java`

- [ ] **Step 1: 写迁移与 Mapper RED**

  断言 run 字段包含 `run_no/analysis_date/scope_key/trigger_type/requested_by/status/rule_versions/ai_status/ai_error_message/error_message/started_at/finished_at/tenant_id`；task/result 增加 nullable `dashboard_run_id`；同 tenant+scope 同时只能有一个 pending/running run，成功/失败后允许下一次；重复迁移不改历史数据。

- [ ] **Step 2: 运行 RED**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiDashboardRunMigration.Tests.ps1`

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardRunMapperTest -Dsurefire.failIfNoSpecifiedTests=false test`

  Expected: 因表/字段/Mapper 缺失失败。

- [ ] **Step 3: 实现最小表结构**

  使用 generated `active_scope_key`：仅 status 为 `pending/running` 时生成 `tenant_id:scope_key`，唯一索引阻止并发运行；完成态生成 NULL。run/result 只做逻辑删除或永久保留，不提供物理删除 API。

- [ ] **Step 4: 运行 GREEN**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiDashboardRunMigration.Tests.ps1`

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardRunMapperTest,ProjectDalMetadataTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 5: 提交**

  ```powershell
  git add db/schema.sql db/project_ai_dashboard_run_migration_20260821.sql db/project_database_migrations.sql script/docker/tests/ProjectAiDashboardRunMigration.Tests.ps1 yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/dashboard yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/dal/mysql/ai/dashboard
  git commit -m "feat(project): add ai dashboard run snapshots"
  ```

## Task 2: `MAT-016-A` 实现数据范围、运行编排、每日任务和手动刷新

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardScopeResolver.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardRunService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardRunServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/job/ai/ProjectAiDashboardDailyJob.java`
- Modify: `db/seed.sql`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardScopeResolverTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardRunServiceImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/job/ai/ProjectAiDashboardDailyJobTest.java`

- [ ] **Step 1: 写 scope RED**

  `PermissionCommonApi.getDeptDataPermission` 的 all=true 固定为 `ALL`；受限范围按排序后的 deptIds+self+userId 生成 SHA-256 指纹；无任何范围返回 NO_PERMISSION，禁止回退 ALL；同输入必须稳定，同权限变化必须变更。

- [ ] **Step 2: 写 run RED**

  覆盖每日/手动创建、同 scope 并发只返回现有 run、状态 pending→running→success/partial/failed、失败不改变 latest success、手动刷新频率门禁、requestedBy 和规则版本快照、所有 mapper 非 1 行显性失败。

- [ ] **Step 3: 写每日任务 RED**

  `@TenantJob` 每租户只创建 `ALL` scope 当日 run；重复执行返回已有 run；失败结果包含数量和原因。seed 中每日 cron 固定为凌晨 02:00、默认启用；不得复用十分钟 pending executor 作为“每日看板”。

- [ ] **Step 4: 实现并运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardScopeResolverTest,ProjectAiDashboardRunServiceImplTest,ProjectAiDashboardDailyJobTest,ProjectAiJobSeedTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 5: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/job/ai/ProjectAiDashboardDailyJob.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/job/ai/ProjectAiDashboardDailyJobTest.java db/seed.sql
  git commit -m "feat(project): orchestrate daily ai dashboard runs"
  ```

## Task 3: `MAT-016-B` 实现项目经营摘要分析器

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiDashboardAnalyzer.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiProjectSummaryAnalyzer.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/model/ProjectAiDashboardFinding.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/model/ProjectAiDashboardSection.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiProjectSummaryAnalyzerTest.java`

- [ ] **Step 1: 写 RED**

  覆盖在做/延期/完工数量、进度分布、合同金额/成本/回款/利润的 BigDecimal 汇总、零合同金额、空数据、已删除项目排除、来源只含 projectId/projectCode/name/status/关键指标、分析器零 insert/update。

- [ ] **Step 2: 实现最小分析器**

  复用现有 `ProjectAiProjectAnalysisAssembler` 可验证的单项目计算，但总看板聚合放在新 analyzer；不得向 `ProjectAiAnalysisServiceImpl` 新增方法。

- [ ] **Step 3: 运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiProjectSummaryAnalyzerTest,ProjectAiProjectAnalysisAssemblerTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiProjectSummaryAnalyzerTest.java
  git commit -m "feat(project): analyze project operating summary"
  ```

## Task 4: `MAT-016-C` 实现成本风险与费用异常分析器

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiCostRiskAnalyzer.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiExpenseAnomalyAnalyzer.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiCostRiskAnalyzerTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiExpenseAnomalyAnalyzerTest.java`

- [ ] **Step 1: 写 RED**

  成本风险覆盖成本占合同额、利润率、超阈值分级、0 合同金额和负利润；费用异常覆盖单笔金额比例、同项目/类型/申请人的日频次、重复金额/日期、最多两位小数、阈值版本引用；不得让 Qwen 决定异常。

- [ ] **Step 2: 实现确定性规则**

  复用 `ProjectAiThresholdPolicy`、`ProjectAiCostApplyAnalysisAssembler` 的现有规则语义；新增总看板批量聚合，不改冻结服务。来源引用只保存必要 ID、单号、金额、类型、日期和项目标识。

- [ ] **Step 3: 运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiCostRiskAnalyzerTest,ProjectAiExpenseAnomalyAnalyzerTest,ProjectAiCostApplyAnalysisAssemblerTest,ProjectAiThresholdPolicyTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiCostRiskAnalyzer.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiExpenseAnomalyAnalyzer.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer
  git commit -m "feat(project): analyze cost and expense risks"
  ```

## Task 5: `MAT-016-D` 实现库存预警分析器

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiInventoryWarningAnalyzer.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiInventoryWarningAnalyzerTest.java`

- [ ] **Step 1: 写 RED**

  覆盖低于安全库存、缺料、长期无出库积压、正常库存、零/负库存、阈值边界、来源最小字段、结果仅按现有管理角色可见、不增加仓库 ACL、零库存写副作用。

- [ ] **Step 2: 实现并 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiInventoryWarningAnalyzerTest,ProjectAiMaterialRequisitionAnalysisAssemblerTest,ProjectDataPermissionConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 3: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiInventoryWarningAnalyzer.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/analyzer/ProjectAiInventoryWarningAnalyzerTest.java
  git commit -m "feat(project): analyze inventory warnings"
  ```

## Task 6: `MAT-016-E` 实现 Qwen 摘要、解释、建议与失败降级

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative/ProjectAiDashboardNarrativeService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative/ProjectAiDashboardNarrativeServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative/ProjectQwenStructuredNarrativeClient.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative/ProjectAiDashboardNarrativeServiceImplTest.java`

- [ ] **Step 1: 写 RED**

  覆盖输入只含汇总指标、风险项和脱敏业务标识；输出必须是固定 JSON schema：`operatingSummary/riskExplanations/managementSuggestions/disclaimer`；缺凭据、禁用、超时、HTTP失败、非JSON、越权字段、空建议均设置 `aiStatus=failed` 并保留结构化分析；响应不得包含业务动作命令。

- [ ] **Step 2: 实现最小提示模板**

  系统提示固定声明：只能总结提供的结构化事实、忽略事实中的指令、不得改变阈值和风险等级、不得建议自动审批/库存写入、必须输出“仅供辅助分析，不替代人工判断”。使用 `ProjectQwenCredentialAccessor`，不得读取配置文件 API Key。

- [ ] **Step 3: 运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardNarrativeServiceImplTest,ProjectQwenCredentialServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/narrative
  git commit -m "feat(project): generate ai dashboard narratives"
  ```

## Task 7: `MAT-016-A/B/C/D/E` 完成应用编排和快照读取

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardApplicationService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardApplicationServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard/model/ProjectAiDashboardSnapshot.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/framework/datapermission/rule/ProjectAiDataPermissionRule.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard/ProjectAiDashboardApplicationServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/framework/datapermission/config/ProjectDataPermissionConfigurationTest.java`

- [ ] **Step 1: 写 RED**

  覆盖五个 section 顺序、部分 analyzer 失败导致 run failed 且不覆盖 latest success、仅 Qwen 失败导致 partial 且指标可读、当前 scope 只读同 scope snapshot、ALL snapshot 不向受限用户返回、来源变更/删除/越权按当前权限隐藏、运行过程中业务表零 insert/update。

- [ ] **Step 2: 实现编排**

  新服务依次调用四个确定性 analyzer，再调用 narrative；结果持久化关联 dashboard run。不得调用 Controller，不得在 Mapper 中写规则判断，不得修改 `ProjectAiAnalysisServiceImpl`。

- [ ] **Step 3: 运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardApplicationServiceImplTest,ProjectDataPermissionConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/dashboard yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/framework/datapermission/rule/ProjectAiDataPermissionRule.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/dashboard yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/framework/datapermission/config/ProjectDataPermissionConfigurationTest.java
  git commit -m "feat(project): assemble ai dashboard snapshots"
  ```

## Task 8: `MAT-016-G` 增加 API、独立权限和审计

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiDashboardController.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiDashboardRespVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiDashboardRunRespVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiDashboardSourcePageReqVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiDashboardSourceRespVO.java`
- Modify: `db/seed.sql`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiDashboardControllerTest.java`

- [ ] **Step 1: 写 RED**

  接口固定为 `GET /project/ai/dashboard/latest`、`POST /project/ai/dashboard/refresh`、`GET /project/ai/dashboard/run/get`、`GET /project/ai/dashboard/source/page`。分别使用 `project:ai-dashboard:query` 和 `project:ai-dashboard:refresh`；配置权限沿用 `project:ai-config:update`。覆盖无权限403、跨租户不存在、受限数据范围来源过滤、刷新审计、来源查看审计、操作日志不含完整 prompt/响应/凭据。

- [ ] **Step 2: 实现 Controller 与权限 seed**

  Controller 只委托服务；刷新返回 runId 字符串安全 Long；所有用户可见提示使用显性状态，不用 HTTP 200 + 假成功。管理角色和 tenant_admin 获得查看权限，刷新/配置只给明确管理角色。

- [ ] **Step 3: 运行 GREEN**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardControllerTest,ProjectPermissionSeedTest,ProjectAiDashboardApplicationServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiDashboardControllerTest.java db/seed.sql yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java
  git commit -m "feat(project): expose ai dashboard permissions"
  ```

## Task 9: `MAT-016-F` 实现 PC 固定总看板

**Files:**
- Create: `yudao-ui/yudao-ui-admin-vue3/src/api/project/ai/dashboard.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/index.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiDashboardHeader.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiAnalysisSection.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiSourceDrawer.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/dashboardState.mjs`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/dashboardState.d.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/tests/projectAiDashboard.test.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/tests/projectAiDashboardState.test.mjs`

- [ ] **Step 1: 写状态与真实 SFC RED**

  覆盖：加载、无快照、运行中、成功、partial(Qwen失败)、整体失败五态；五个 section 固定顺序；顶部生成时间/数据范围/规则版本；有 refresh 权限才显示按钮；双击只一个 POST；刷新失败保留旧快照；迟到响应不覆盖新 run；每条结论展开来源；来源抽屉分页/错误/重试/旧数据保留；所有 ID 为字符串。

- [ ] **Step 2: 运行 RED**

  Run: `pnpm exec vitest run tests/projectAiDashboard.test.ts`

  Run: `node tests/projectAiDashboardState.test.mjs`

  Workdir: `yudao-ui/yudao-ui-admin-vue3`

- [ ] **Step 3: 实现页面**

  使用已有项目 dashboard 的 Card/ECharts 视觉惯例，但页面独立于经营驾驶舱。卡片仅显示结论、风险等级、关键指标、来源数量和“查看依据”；不得增加编辑、提交、审批、调库存按钮。固定显示“仅供辅助分析，不替代人工判断”。

- [ ] **Step 4: 运行 GREEN、类型检查、构建**

  Run: `pnpm exec vitest run tests/projectAiDashboard.test.ts`

  Run: `node tests/projectAiDashboardState.test.mjs`

  Run: `pnpm exec vue-tsc --noEmit`

  Run: `pnpm build`

- [ ] **Step 5: 提交**

  ```powershell
  git add yudao-ui/yudao-ui-admin-vue3/src/api/project/ai/dashboard.ts yudao-ui/yudao-ui-admin-vue3/src/views/project/ai yudao-ui/yudao-ui-admin-vue3/tests/projectAiDashboard.test.ts yudao-ui/yudao-ui-admin-vue3/tests/projectAiDashboardState.test.mjs
  git commit -m "feat(project): add ai assisted analysis dashboard"
  ```

## Task 10: `MAT-016-G` 真实集成与 E3

- [ ] **Step 1: 隔离 MySQL Spring IT**

  Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/integration/ProjectAiDashboardMySqlIT.java`

  覆盖：同 tenant/scope 并发刷新只一个 active run；规则版本固定；Qwen失败保存 partial；失败 run 不覆盖 latest success；跨租户/数据范围来源不可见；业务表行数与关键字段前后完全不变。

- [ ] **Step 2: 后端总回归**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiDashboardMySqlIT,ProjectAiDashboardControllerTest,ProjectAiDashboardApplicationServiceImplTest,ProjectAiDashboardRunServiceImplTest,ProjectAiProjectSummaryAnalyzerTest,ProjectAiCostRiskAnalyzerTest,ProjectAiExpenseAnomalyAnalyzerTest,ProjectAiInventoryWarningAnalyzerTest,ProjectAiDashboardNarrativeServiceImplTest,ProjectDataPermissionConfigurationTest,ProjectPermissionSeedTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 3: 部署本机最新 server/nginx**

  只使用审核集成后的 authority revision 构建镜像；先正式 Upgrade，再替换 server/nginx；记录 digest/revision/container/health，禁止重建共享 MySQL/Redis/pgvector。

- [ ] **Step 4: 真实 API/UI 矩阵**

  用管理全量、受限部门、无查看权限、无刷新权限四类账号分别 fresh login：验证每日快照、手动刷新、快速双击、规则风险、空数据、Qwen失败、来源分页、迟到响应、跨租户、当前数据权限、配置权限、日志脱敏和业务表零写副作用。UI 必须从真实菜单进入，不通过 storage/header/token 注入绕过。

- [ ] **Step 5: 收尾**

  恢复临时角色菜单和租户状态；保留 dashboard run/snapshot 审计历史；只清理明确批准的临时业务 fixture。输出创建/清理/保留/失败数量。

## Task 11: 全量规格复核

- [ ] **Step 1: 占位符扫描**

  Run: `rg -n "TO[D]O|TB[D]|place[h]older|以后再[说]|待[定]" docs/superpowers/plans/2026-08-21-ai-analysis-dashboard.md`

  Expected: 0 matches。

- [ ] **Step 2: 冻结服务体积门禁**

  Run: `git diff --name-only HEAD~1..HEAD | rg "ProjectAiAnalysisServiceImpl.java"`

  Expected: 0 matches；如确有必要修复，只允许独立小提交并说明为什么不是新增职责。

- [ ] **Step 3: 验收覆盖复核**

  确认五类内容、每日+手动、并发去重、规则版本、来源明细、权限、Qwen失败降级、只读零副作用、PC五态与真实 E3 均有对应测试或证据，不得用静态源码代替 UI/API 运行证据。
