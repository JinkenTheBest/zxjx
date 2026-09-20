# Qwen Credential and Analysis Rule Configuration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 完成 `MAT-015-A/B/C`：把租户级 Qwen 凭据安全存入专用表，提供掩码配置、连通测试、轮换、禁用与审计页面，并把成本、库存、费用风险阈值做成可版本化的确定性配置。

**Architecture:** 复用现有 `ProjectAiQwenCredentialDO/Mapper` 与 `ProjectQwenCredentialCryptoService`，新增独立 credential 应用服务和 Controller；Qwen 调用在请求时从当前租户凭据表解密，调用后立即清理临时字符数组。阈值继续复用 `ProjectAiRuleDefDO` 和 `ProjectAiRuleService`，只补乐观版本、审计和 PC 配置页面。Qwen API Key 不再从 `yudao.project.ai.qwen.api-key` 读取；环境变量只允许保存数据库凭据的加密主密钥，不保存 Qwen 凭据本身。

**Tech Stack:** Java 17, Spring Boot, MyBatis-Plus, MySQL 8.4, AES-GCM, Vue 3, TypeScript, Element Plus, Vitest/Node SFC tests, Maven, PowerShell database contract tests.

---

## Task 1: `MAT-015-A` 建立可回放的凭据 schema 与正式迁移

**Files:**
- Modify: `db/schema.sql`
- Create: `db/project_ai_qwen_credential_migration_20260821.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Create: `script/docker/tests/ProjectAiQwenCredentialMigration.Tests.ps1`
- Modify: `script/docker/tests/DatabaseEntryContract.Tests.ps1`

- [ ] **Step 1: 写失败的隔离 MySQL 契约测试**

  断言迁移前不存在表，迁移后存在 `project_ai_qwen_credential`，字段精确为 `id/tenant_id/ciphertext/nonce/key_version/fingerprint/status/version/creator/create_time/updater/update_time/deleted`；`ciphertext` 为二进制列，`nonce` 长度为 12；`tenant_id` 有唯一有效记录约束；重复执行迁移不失败且不改已有密文。

- [ ] **Step 2: 运行 RED**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiQwenCredentialMigration.Tests.ps1`

  Expected: FAIL，原因必须是表或迁移入口缺失，不能是脚本语法、Docker 标签或连接错误。

- [ ] **Step 3: 实现最小 schema 与幂等迁移**

  `db/schema.sql` 用 `CREATE TABLE IF NOT EXISTS` 给 Fresh/Clean 建表；独立迁移用 `information_schema` 条件 DDL 修复历史库。不得插入明文默认密钥，不得从配置文件复制 `DASHSCOPE_API_KEY`。

- [ ] **Step 4: 接入唯一正式迁移入口**

  在 `db/project_database_migrations.sql` 增加 `SOURCE`，两份 Compose 只增加对应只读挂载；不更改其它迁移顺序。

- [ ] **Step 5: 运行 GREEN 与入口回归**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiQwenCredentialMigration.Tests.ps1`

  Run: `pwsh -NoProfile -File script/docker/tests/DatabaseEntryContract.Tests.ps1`

  Expected: 两轮迁移均通过，任务容器/卷清零。

- [ ] **Step 6: 提交**

  ```powershell
  git add db/schema.sql db/project_ai_qwen_credential_migration_20260821.sql db/project_database_migrations.sql script/docker/docker-compose.yml script/docker/docker-compose.dev.yml script/docker/tests/ProjectAiQwenCredentialMigration.Tests.ps1 script/docker/tests/DatabaseEntryContract.Tests.ps1
  git commit -m "feat(project): add encrypted qwen credential schema"
  ```

## Task 2: `MAT-015-A` 补齐运行时主密钥提供者与真实加解密边界

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenEnvironmentMasterKeyProvider.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenEnvironmentMasterKeyProviderTest.java`
- Modify: `yudao-server/src/main/resources/application.yaml`
- Modify: `yudao-server/src/main/resources/application-dev.yaml`

- [ ] **Step 1: 写 RED**

  覆盖：缺主密钥、错误 Base64、AES 密钥不足 32 字节、指纹子密钥不足 32 字节、相同两把密钥、未知历史版本全部显性失败；当前版本和历史版本均可解析；返回数据为防御性复制。

- [ ] **Step 2: 运行 RED**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectQwenEnvironmentMasterKeyProviderTest -Dsurefire.failIfNoSpecifiedTests=false test`

  Expected: testCompile 或行为断言因生产实现缺失失败。

- [ ] **Step 3: 实现最小 Provider**

  只读取 `PROJECT_QWEN_CREDENTIAL_KEY_VERSION`、`PROJECT_QWEN_CREDENTIAL_AES_KEY`、`PROJECT_QWEN_CREDENTIAL_FINGERPRINT_KEY` 及明确编号的历史版本；这些是加密主密钥，不是 Qwen API Key。禁止提供 `yudao.project.ai.qwen.api-key` 回退。

- [ ] **Step 4: 运行 GREEN 和既有 crypto 回归**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectQwenEnvironmentMasterKeyProviderTest,ProjectQwenCredentialCryptoServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test`

  Expected: 0 failures/errors。

- [ ] **Step 5: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenEnvironmentMasterKeyProvider.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenEnvironmentMasterKeyProviderTest.java yudao-server/src/main/resources/application.yaml yudao-server/src/main/resources/application-dev.yaml
  git commit -m "feat(project): provide qwen credential master key"
  ```

## Task 3: `MAT-015-B` 实现凭据服务、API、连通测试与调用时解析

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialAccessor.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenConnectionTester.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiCredentialController.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiCredentialRespVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiCredentialRotateReqVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiCredentialStatusReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialServiceImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiCredentialControllerTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImplTest.java`

- [ ] **Step 1: 写服务与 Controller RED**

  覆盖：无记录返回 `configured=false`；响应只含掩码、fingerprint 尾段、status、version、更新时间；首次保存、按 expectedVersion 轮换、禁用/启用均必须 1 行；版本冲突显性失败；跨租户零读取/写入；测试失败不 insert/update；操作日志快照不含 ciphertext、nonce、API Key、Authorization。

- [ ] **Step 2: 写 provider RED**

  证明 chat/embedding 不再读取 `yudao.project.ai.qwen.api-key`，每次调用都通过 `ProjectQwenCredentialAccessor` 获取当前租户启用凭据；禁用/缺失凭据显性失败；使用完后字符数组被清理。

- [ ] **Step 3: 运行 RED**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectQwenCredentialServiceImplTest,ProjectAiCredentialControllerTest,ProjectQwenChatProviderImplTest,ProjectQwenEmbeddingProviderImplTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 4: 实现事务边界**

  `testCredential` 只测试候选，不持久化；`rotateCredential` 必须先连通测试、再加密并条件写入；失败时保留当前可用记录。明文只在请求处理和单次外呼内存在，禁止日志、异常消息、快照和响应回显。

- [ ] **Step 5: 实现独立权限**

  Controller 路径固定为 `/project/ai/credential/get|test|rotate|status`，统一使用 `project:ai-config:update`；只读掩码接口也不得向普通 `project:ai-dashboard:query` 用户开放。

- [ ] **Step 6: 运行 GREEN 与编译**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectQwenCredentialServiceImplTest,ProjectAiCredentialControllerTest,ProjectQwenChatProviderImplTest,ProjectQwenEmbeddingProviderImplTest,ProjectQwenCredentialCryptoServiceImplTest,ProjectAiQwenCredentialMapperTest -Dsurefire.failIfNoSpecifiedTests=false test`

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -DskipTests compile`

  Expected: 全部通过，且 grep 不再发现生产 provider 注入 Qwen API Key。

- [ ] **Step 7: 提交**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai
  git commit -m "feat(project): manage tenant qwen credentials"
  ```

## Task 4: `MAT-015-C` 给阈值规则增加版本与乐观并发

**Files:**
- Modify: `db/schema.sql`
- Create: `db/project_ai_rule_version_migration_20260821.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiRuleDefDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiRuleDefMapper.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiRuleSaveReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiRuleRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImplTest.java`
- Create: `script/docker/tests/ProjectAiRuleVersionMigration.Tests.ps1`

- [ ] **Step 1: 写 RED**

  覆盖 version 默认 1、更新必须 expectedVersion 匹配并 +1、0/2 行显性失败、阈值只接受声明键、非负小数、成本中阈值不得高于高阈值、旧版本规则快照可读取。

- [ ] **Step 2: 运行 RED**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiRuleServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 3: 实现版本列与条件更新**

  不新增第二套规则表；沿用 `project_ai_rule_def`，新增 `version BIGINT NOT NULL DEFAULT 1`。更新日志同时保存 before/after 与 version；删除继续逻辑删除并要求原因。

- [ ] **Step 4: 运行 GREEN 和迁移双回放**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiRuleVersionMigration.Tests.ps1`

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectAiRuleServiceImplTest,ProjectAiThresholdPolicyTest,ProjectAiRuleControllerTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 5: 提交**

  ```powershell
  git add db/schema.sql db/project_ai_rule_version_migration_20260821.sql db/project_database_migrations.sql script/docker/tests/ProjectAiRuleVersionMigration.Tests.ps1 yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiRuleDefDO.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiRuleDefMapper.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImplTest.java
  git commit -m "feat(project): version ai threshold rules"
  ```

## Task 5: `MAT-015-B/C` 增加 PC 配置入口

**Files:**
- Create: `yudao-ui/yudao-ui-admin-vue3/src/api/project/ai/credential.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/api/project/ai/rule.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/config/index.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/config/CredentialPanel.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/config/ThresholdRulePanel.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/tests/projectAiConfiguration.test.ts`
- Modify: `db/seed.sql`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java`

- [ ] **Step 1: 写页面和权限 RED**

  覆盖：有 `project:ai-config:update` 才显示“AI 分析配置”；API Key 始终 password 输入且响应无明文；连通测试失败保留输入和旧掩码；轮换需要确认且只提交一次；禁用需要二次确认；阈值分组校验、版本冲突提示并重新加载；Long version 不经 Number。

- [ ] **Step 2: 运行 RED**

  Run: `pnpm exec vitest run tests/projectAiConfiguration.test.ts`

  Workdir: `yudao-ui/yudao-ui-admin-vue3`

- [ ] **Step 3: 实现独立配置页和菜单**

  新增叶子菜单“AI 分析配置”，组件 `project/ai/config/index`；只给管理角色和 tenant_admin 赋权。不得把凭据写入 localStorage/sessionStorage、URL、Pinia 或 console。

- [ ] **Step 4: 运行 GREEN、类型检查和构建**

  Run: `pnpm exec vitest run tests/projectAiConfiguration.test.ts`

  Run: `pnpm exec vue-tsc --noEmit`

  Run: `pnpm build`

  Expected: 全部 exit 0。

- [ ] **Step 5: 提交**

  ```powershell
  git add yudao-ui/yudao-ui-admin-vue3/src/api/project/ai yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/config yudao-ui/yudao-ui-admin-vue3/tests/projectAiConfiguration.test.ts db/seed.sql yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java
  git commit -m "feat(project): add ai analysis configuration page"
  ```

## Task 6: `MAT-015` 集成验证

- [ ] **Step 1: 后端回归**

  Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dtest=ProjectQwenCredentialCryptoServiceImplTest,ProjectQwenEnvironmentMasterKeyProviderTest,ProjectAiQwenCredentialMapperTest,ProjectQwenCredentialServiceImplTest,ProjectAiCredentialControllerTest,ProjectAiRuleServiceImplTest,ProjectAiRuleControllerTest,ProjectQwenChatProviderImplTest,ProjectQwenEmbeddingProviderImplTest,ProjectPermissionSeedTest -Dsurefire.failIfNoSpecifiedTests=false test`

- [ ] **Step 2: 数据库回归**

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiQwenCredentialMigration.Tests.ps1`

  Run: `pwsh -NoProfile -File script/docker/tests/ProjectAiRuleVersionMigration.Tests.ps1`

  Run: `pwsh -NoProfile -File script/docker/tests/DatabaseEntryContract.Tests.ps1`

- [ ] **Step 3: 静态泄漏扫描**

  Run: `rg -n "api-key|DASHSCOPE_API_KEY|Authorization|ciphertext|nonce" yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/config`

  Expected: 无明文回显、存储或日志路径；允许的命中只有字段类型、输入控件和明确的禁止性测试。

- [ ] **Step 4: 记录未验证项**

  未配置真实 Qwen Key 时，不得宣称真实 DashScope 连通成功；只报告 mock/受控服务和加密持久化证据，真实连通留给本机 8080 E3。
