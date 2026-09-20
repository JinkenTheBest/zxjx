# Project Qwen Secure Tenant Foundation Implementation Plan

> **For Codex:** REQUIRED SUB-SKILL: Use `subagent-driven-development` to execute this plan task-by-task. Each task must receive a separate specification review and code-quality/test-truth review before the next dependent task starts.

**Goal:** 为项目域建立按当前租户解析、数据库仅存 AES-GCM 密文、无任何 legacy fallback 的 Qwen 凭据基础，并让 Dashboard 与 H5 AI 洞察同时受 `project:ai:query` 约束，最终取得隔离 MySQL 与本机 HTTP/UI E3 证据。

**Architecture:** `project_ai_qwen_credential` 每租户唯一一行；外层应用服务在无事务状态下完成 embedding/chat preflight 与加密，再调用独立 `ProjectQwenCredentialWriteService` 的公开 `@Transactional` 方法执行 `tenant_id + expectedVersion` 短事务写入。Embedding/chat Provider 每次请求从当前租户 Resolver 获取短生命周期明文；rotate 请求、控制台、访问日志、异常日志和系统操作审计均有显式 secret-suppression 边界，且禁止任何 legacy fallback。

**Tech Stack:** Java 8、Spring Boot、Spring Security、MyBatis-Plus、MySQL 8.4、JUnit 5/Mockito、PowerShell/Pester 风格契约测试、Vue 3/Vitest/Playwright、Docker Compose。所有生产与测试 Java 源码必须兼容 Java 8，禁止使用 `record`、`var`、`List.of`、`String.repeat`、模式匹配或其它 Java 9+ API/语法。

**Approved specification:** `docs/superpowers/specs/2026-08-20-project-qwen-secure-foundation-design.md`

---

## 目标、非目标与不变量

### 目标

- 新增权威 schema、幂等兼容迁移及正式 upgrade 入口，支持 clean、fresh、upgrade、重复执行。
- 建立 tenant-bound DO/Mapper、AES-256-GCM、HMAC-SHA-256 fingerprint、外部 master-key 接口、凭据服务/API 与无秘密审计。
- rotate 先在事务外分别验证 embedding/chat，再短事务条件写入；任一失败保持旧行逐字段不变。
- embedding/chat Provider 每次按当前租户解析，未配置、停用、租户缺失、master-key 缺失、解密失败均显式失败。
- Dashboard 与 H5 的 `/project/dashboard/ai-insights` 同时要求既有 dashboard 权限和 `project:ai:query`。
- 用隔离 MySQL 验证破坏性场景，并在当前本机 `127.0.0.1:8080`/`48080` 完成双租户、真实角色 HTTP/UI E3。

### 非目标

- 不修改 `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiAnalysisServiceImpl.java`；整个实施链对该文件必须为零 diff。
- 不新增 PC/H5 凭据配置页、chat 页面或知识问答入口。
- 不启用或接线 generic `yudao-module-ai`。
- 不新增任务 retry/reset，不改变库存/报表的确定性规则、阈值、金额、排序、权限或状态机。
- 不把 Qwen key 写入 Spring/YAML/Compose/configtree、BPM、generic `ai_api_key`、数据库明文字段、日志、异常、审计正文、HTTP 响应、缓存或 Git。
- 非秘密的 endpoint、model、connect/read timeout 可继续由现有配置提供。
- 不在共享 MySQL 上制造损坏密文、缺密钥、并发覆盖或其它破坏性状态。
- 不在仓库内虚构 master-key 的 file/env/configtree/Compose adapter；首包只定义按需、fail-closed SPI 和 `src/test` test provider。外部 runtime secret/KMS adapter 未 READY 时，真实 Qwen E3 必须报告 `BLOCKED_EXTERNAL_MASTER_KEY_ADAPTER`，不得用测试实现冒充。

### 依赖顺序与提交纪律

```text
A schema/迁移入口
  -> B DO/Mapper
    -> C AES-GCM/HMAC/master-key 接口
      -> D credential service/controller/VO/audit
        -> E tenant resolver + embedding/chat Provider
          -> F Dashboard/H5 permission
            -> G isolated MySQL + host HTTP/UI E3
```

- A–G 每项一个独立提交；依赖任务未通过 RED/GREEN、规格审核和质量审核，不开始下一项。
- 每个提交只暂存该任务列出的文件；发现未列出的必要文件时先停下，由协调会话核验并裁决，不自行扩写集。
- 所有构建、测试、Docker、HTTP 和 UI 命令直接在本机宿主执行；沙箱结果不得作为通过证据。
- 每项提交前执行：`git diff --check`、`git diff 411403156d22267c721c1f66458753e4d85b078b...HEAD -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiAnalysisServiceImpl.java`；后者预期无输出。

## 文件职责图

- `db/schema.sql`：fresh/clean 权威表结构与权限 seed。
- `db/project_ai_qwen_secure_foundation_migration_20260820.sql`：幂等 upgrade，创建凭据表和独立权限；不回填任何 key。
- `db/project_database_migrations.sql`、`script/docker/docker-compose.yml`、`script/docker/docker-compose.dev.yml`：唯一正式迁移顺序和只读挂载入口。
- `.../dal/dataobject/ai/ProjectAiQwenCredentialDO.java`、`.../dal/mysql/ai/ProjectAiQwenCredentialMapper.java`：仅承载密文元数据和 tenant/version 条件 SQL。
- `.../service/ai/credential/crypto/*`：外部 master-key 契约、AES-GCM/AAD 与 tenant-bound HMAC；不依赖 Controller/Mapper。
- `.../service/ai/credential/*`：外层无事务 preflight、独立短事务写服务、Resolver、safe audit DTO 和系统操作日志审计。
- `.../controller/admin/ai/ProjectAiQwenCredentialController.java` 与 `.../vo/*`：独立 query/update 权限和固定 metadata 契约。
- `yudao-framework/yudao-spring-boot-starter-web/.../ApiAccessLogInterceptor.java` 与 `.../GlobalExceptionHandler.java`：让 `@ApiAccessLog(requestEnable=false)` 同时约束非 prod 控制台和异常持久日志；访问日志 Filter 的既有注解行为由回归测试锁定。
- `.../service/ai/vector/ProjectQwen*ProviderImpl.java`：每次调用使用 Resolver，不保存全局 key，不做 fallback。
- `.../controller/admin/dashboard/ProjectDashboardController.java` 与 H5 现有 AI 洞察页面：双权限门禁，不新增配置 UI。
- `script/docker/tests/ProjectQwenSecureFoundationIntegration.Tests.ps1`、`script/trial-run/project-qwen-secure-foundation-e3.mjs`：隔离 DB 和真实本机 E3；脚本只读取仓外临时 secret，输出必须脱敏。

---

### Task A: DB/schema 兼容迁移与正式入口

**Files:**

- Create: `db/project_ai_qwen_secure_foundation_migration_20260820.sql`
- Modify: `db/schema.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Modify: `script/docker/verify-project-schema.ps1`
- Modify: `script/docker/tests/DatabaseEntryContract.Tests.ps1`
- Modify: `script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/schema/ProjectAiQwenCredentialSchemaContractTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java`

- [ ] **Step 1: RED — 固定 schema、权限和入口契约**

  在 schema contract 中精确断言：表名；`tenant_id BIGINT NOT NULL` 唯一键；`status TINYINT NOT NULL DEFAULT 1`；`ciphertext VARBINARY NOT NULL`；`nonce VARBINARY(12) NOT NULL`；`key_version VARCHAR(64) NOT NULL`；`fingerprint CHAR(64) NOT NULL`；`version BIGINT NOT NULL DEFAULT 0`；现有审计、时间和逻辑删除列。断言 schema/迁移均不含 `api_key`、`DASHSCOPE_API_KEY`、`QWEN_API_KEY` 或明文回填语句。

  在入口契约中断言两份 Compose 均只读挂载新迁移，且 `project_database_migrations.sql` 在 server 启动前按顺序执行；权限测试精确断言 `project:ai-credential:query` 与 `project:ai-credential:update` 存在且不默认授予只读、库存或报表角色。

- [ ] **Step 2: Run RED**

  Run on host:

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAiQwenCredentialSchemaContractTest,ProjectPermissionSeedTest test
  & ./script/docker/tests/DatabaseEntryContract.Tests.ps1
  ```

  Expected: FAIL，原因是新表、迁移挂载和独立权限尚不存在；不得通过放宽断言转绿。

- [ ] **Step 3: GREEN — 最小 schema 与幂等迁移**

  新迁移只创建表、唯一键、必要索引和独立权限；使用项目既有兼容迁移写法保证重复执行。不得读取、复制或回填 env/file/BPM/generic `ai_api_key`。`db/schema.sql` 与迁移保持同一列形状，`db/project_database_migrations.sql` 和两份 Compose 只增加该迁移的正式入口。

- [ ] **Step 4: Run GREEN and isolated migration matrix**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAiQwenCredentialSchemaContractTest,ProjectPermissionSeedTest test
  & ./script/docker/tests/DatabaseEntryContract.Tests.ps1
  & ./script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1 -Case ProjectAiQwenSecureFoundation
  ```

  Expected: 单测与入口契约 PASS；隔离 MySQL 的 clean、fresh、upgrade、rerun 全部 exit 0；唯一键和非空约束通过；处理/成功/失败计数明确；临时容器、卷、网络精确清零。

- [ ] **Step 5: Commit boundary A**

  ```powershell
  git add db/schema.sql db/project_ai_qwen_secure_foundation_migration_20260820.sql db/project_database_migrations.sql script/docker/docker-compose.yml script/docker/docker-compose.dev.yml script/docker/verify-project-schema.ps1 script/docker/tests/DatabaseEntryContract.Tests.ps1 script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1 yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/schema/ProjectAiQwenCredentialSchemaContractTest.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectPermissionSeedTest.java
  git commit -m "feat: add tenant qwen credential schema"
  ```

---

### Task B: Tenant-bound DO 与 Mapper 条件写入

**Files:**

- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiQwenCredentialDO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiQwenCredentialMapper.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiQwenCredentialMapperTest.java`

- [ ] **Step 1: RED — Mapper 业务属性测试**

  测试必须验证：只按当前 `tenantId` 查询；insert 初始 `version=1,status=0`；rotate 使用 `tenant_id + expectedVersion` 且只更新密文、nonce、keyVersion、fingerprint、status、version；status 只更新状态与 version；零受影响行显式返回 0；两个租户不互相命中；DO 不含 `apiKey` 或 plaintext 字段。

- [ ] **Step 2: Run RED**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAiQwenCredentialMapperTest test
  ```

  Expected: FAIL with missing DO/Mapper.

- [ ] **Step 3: GREEN — 实现最小 DO/Mapper**

  DO 继承项目现有 tenant 审计基类，只保存规格中的密文字段。Mapper 提供以下稳定动作，不接受调用方伪造租户上下文：

  ```java
  ProjectAiQwenCredentialDO selectByTenantId(Long tenantId);
  int insertCredential(ProjectAiQwenCredentialDO credential);
  int rotateByTenantAndVersion(Long tenantId, long expectedVersion,
                               byte[] ciphertext, byte[] nonce, String keyVersion,
                               String fingerprint, int status);
  int updateStatusByTenantAndVersion(Long tenantId, long expectedVersion, int status);
  ```

- [ ] **Step 4: Run GREEN**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAiQwenCredentialMapperTest test
  ```

  Expected: PASS，且并发条件更新测试为一成功、一行数 0。

- [ ] **Step 5: Commit boundary B**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiQwenCredentialDO.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiQwenCredentialMapper.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiQwenCredentialMapperTest.java
  git commit -m "feat: add tenant qwen credential persistence"
  ```

---

### Task C: AES-GCM/HMAC 与外部 master-key 接口

**Files:**

- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenMasterKeyProvider.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenMasterKey.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenEncryptedCredential.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenCredentialCryptoService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenCredentialCryptoServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenCredentialCryptoServiceImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto/ProjectQwenTestMasterKeyProvider.java`

- [ ] **Step 1: RED — 密码学不变量**

  用固定 256-bit 测试 key 验证：每次加密生成不同 12-byte nonce；同租户/同 key fingerprint 稳定为 64 位小写 hex；不同租户 fingerprint 不同；AAD 固定绑定 canonical tenant decimal、`qwen`、`keyVersion`；跨租户、跨 keyVersion、改 tag/nonce/ciphertext 均抛稳定脱敏错误；可清理的 byte[]/char[] 在 finally 后归零；异常文本不含候选 key、密文或 Authorization。

- [ ] **Step 2: Run RED**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialCryptoServiceImplTest test
  ```

  Expected: FAIL with missing crypto contracts.

- [ ] **Step 3: GREEN — 显式算法与按需外部密钥**

  `ProjectQwenMasterKeyProvider` 是生产代码中唯一的 master-key SPI，只暴露 `currentForEncryption()` 与 `resolve(keyVersion)`；接口返回独立 AES key 与 fingerprint sub-key。生产源码不提供 env/YAML/file/configtree/Compose 默认实现，使用 `ObjectProvider<ProjectQwenMasterKeyProvider>` 按需解析：无 bean 时 server 可启动，但 rotate/decrypt 立即 fail-closed。Crypto service 使用 Java 8 可用的 `AES/GCM/NoPadding`、128-bit tag、`SecureRandom` 96-bit nonce，并严格实现：

  ```text
  HMAC-SHA-256(fingerprintSubKey,
    UTF8(canonicalTenantId) || 0x00 || UTF8(apiKey))
  ```

  `ProjectQwenTestMasterKeyProvider` 只位于 `src/test`，用固定 32-byte AES key 与独立 fingerprint sub-key 支撑单元/隔离测试，禁止打入生产 artifact。外部非仓库 adapter 的明确契约是：由平台批准的 runtime 扩展在应用 classpath 注册一个 Spring `ProjectQwenMasterKeyProvider` bean；`currentForEncryption()` 返回非秘密 `keyVersion`（1–64 字符）、恰好 32-byte AES key 和至少 32-byte fingerprint sub-key，`resolve(keyVersion)` 只从平台 KMS/secret manager 按精确版本取值。key bytes 不得经过命令行、环境变量、文件、YAML、Compose、数据库、日志或镜像层。该 adapter 的交付不属于本仓库首包；其 READY 证据是运行态 bean 唯一、按需解析成功、未知版本 fail-closed 和 secret scan 0。

- [ ] **Step 4: Run GREEN**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialCryptoServiceImplTest test
  ```

  Expected: PASS；测试日志扫描找不到测试 key、密文、nonce、Authorization。

- [ ] **Step 5: Commit boundary C**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/crypto
  git commit -m "feat: add qwen credential cryptography"
  ```

---

### Task D: Credential service/controller/VO、短事务与日志安全子包

**Files:**

- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialMaterial.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialPreflightValidator.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialWriteService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialWriteServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialSafeAuditDTO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialAuditService.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialAuditServiceImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ProjectQwenCredentialLogRecordConstants.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiQwenCredentialController.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialRespVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialRotateReqVO.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialStatusReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialServiceImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialTransactionBoundaryTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialAuditServiceImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiQwenCredentialControllerTest.java`
- Modify: `yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/apilog/core/interceptor/ApiAccessLogInterceptor.java`
- Modify: `yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/web/core/handler/GlobalExceptionHandler.java`
- Create: `yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/apilog/core/filter/ApiAccessLogFilterTest.java`
- Create: `yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/apilog/core/interceptor/ApiAccessLogInterceptorTest.java`
- Create: `yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/web/core/handler/GlobalExceptionHandlerTest.java`

- [ ] **Step 1: RED — API、事务与审计属性**

  测试固定三接口：`GET /project/ai/qwen-credential`、`PUT /project/ai/qwen-credential/rotate`、`PUT /project/ai/qwen-credential/status`。断言独立 query/update 权限；请求 VO 无 `tenantId`；查询只返回 `configured/status/fingerprint/version/updateTime`；rotate 不接收 status；status 不接收 apiKey；rotate 方法必须精确标注 `@ApiAccessLog(requestEnable = false)`。

  Service 测试断言 embedding/chat 都在事务外成功后才加密写库；embedding 失败、chat 失败、master-key 缺失、加密失败、DB 异常、version 冲突均使旧行逐字段不变；status 无记录显式失败；受影响行数不是 1 即冲突。

  Spring 事务边界测试必须在真实代理调用链上用 `TransactionSynchronizationManager.isActualTransactionActive()` 取证：preflight 的 embedding/chat 回调均为 `false`，独立 `ProjectQwenCredentialWriteServiceImpl` 的 Mapper 调用为 `true`，提交/回滚后恢复 `false`。测试禁止通过 mock `@Transactional` 注解或同类私有方法冒充事务证据。

  使用 sentinel `qwen-secret-sentinel` 覆盖三条日志路径：`ApiAccessLogFilter` 持久访问日志 requestParams 为空；非 prod `ApiAccessLogInterceptor` 控制台不打印 query/body；`GlobalExceptionHandler` 对包括非 `ServiceException` 的异常也必须尊重当前 HandlerMethod 上的 `requestEnable=false`，错误日志 requestParams 为空，且控制台、exceptionMessage/rootCause/stackTrace 均不出现 sentinel。未标注接口继续保持既有日志行为，证明修改范围最小。

  审计固定落到现有系统 `@LogRecord` → `LogRecordServiceImpl` → `OperateLogCommonApi` 链路，禁止复用要求 `projectId` 的 `ProjectOperationLog`。`ProjectQwenCredentialAuditServiceImpl` 的公开方法只接收 `ProjectQwenCredentialSafeAuditDTO`；DTO 只能包含 tenantId、固定 action/result/errorCode、oldVersion/newVersion 和 12 位短 fingerprint。`type/subType/bizNo/success` 使用 `ProjectQwenCredentialLogRecordConstants` 的固定模板，不引用 rotate VO、material、ciphertext、nonce、keyVersion、请求体或 Throwable。测试捕获最终 `OperateLogCreateReqDTO`，逐字段断言其持久内容和序列化文本均无 sentinel/`apiKey`/Authorization/ciphertext/nonce。

- [ ] **Step 2: Run RED**

  ```powershell
  mvn -pl yudao-framework/yudao-spring-boot-starter-web -Dtest=ApiAccessLogFilterTest,ApiAccessLogInterceptorTest,GlobalExceptionHandlerTest test
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialServiceImplTest,ProjectQwenCredentialTransactionBoundaryTest,ProjectQwenCredentialAuditServiceImplTest,ProjectAiQwenCredentialControllerTest test
  ```

  Expected: FAIL with missing service/controller/VO.

- [ ] **Step 3: GREEN — 外层无事务 preflight 与独立短事务 bean**

  `ProjectQwenCredentialMaterial` 是 Java 8 普通 final class 并实现 `AutoCloseable`，构造器防御性复制，关闭时清零工作副本。`ProjectQwenCredentialServiceImpl` 不标 `@Transactional`，固定流程为：当前租户解析 → 输入/expectedVersion 校验 → embedding probe → chat probe → encrypt/fingerprint → 调用注入的 `ProjectQwenCredentialWriteService`。`ProjectQwenCredentialWriteServiceImpl` 是独立 Spring bean，其公开 `rotate`/`updateStatus` 方法使用 `@Transactional(rollbackFor = Exception.class)`，只做条件 insert/update 恰一行和 metadata 读取；禁止 private `@Transactional`、同类自调用、`REQUIRES_NEW` 包围上游 HTTP 或在事务中调用 preflight。

  Controller 只做参数、权限和用例委派，并在 rotate 方法使用 `@ApiAccessLog(requestEnable = false)`。`ApiAccessLogInterceptor` 在该注解下只打印 URL/耗时而不读取或打印 query/body；`GlobalExceptionHandler` 通过 request 上既有 `ATTRIBUTE_HANDLER_METHOD` 读取同一注解，禁止把 request params 和可能携带 secret 的原始异常 message/stack 文本写入控制台或 `ApiErrorLogCreateReqDTO`，仅保留异常类型、稳定错误码/固定脱敏说明和不含 message 的 stack frame 位置。未标注方法保持原行为。稳定业务错误码不得拼接输入或上游原文，但日志安全不能依赖异常恰好是 `ServiceException`。

  成功 DB 提交后或失败捕获后，外层服务构造 safe audit DTO 并调用独立 audit bean；审计失败必须显式报告且不得把原请求或 Throwable 作为 fallback 日志参数。

- [ ] **Step 4: Run GREEN and leakage scan**

  ```powershell
  mvn -pl yudao-framework/yudao-spring-boot-starter-web -Dtest=ApiAccessLogFilterTest,ApiAccessLogInterceptorTest,GlobalExceptionHandlerTest test
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialServiceImplTest,ProjectQwenCredentialTransactionBoundaryTest,ProjectQwenCredentialAuditServiceImplTest,ProjectAiQwenCredentialControllerTest test
  rg -n "apiKey|ciphertext|nonce|Authorization|keyVersion" yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialRespVO.java
  ```

  Expected: framework 与 project tests PASS；响应 VO 扫描无输出；Spring 证据为 preflight=false/write=true；访问日志、非 prod 控制台、异常日志和最终 `OperateLogCreateReqDTO` 的 sentinel 命中均为 0；失败测试显示稳定 error code 且旧行不变。

- [ ] **Step 5: Commit boundary D**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiQwenCredentialController.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialRespVO.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialRotateReqVO.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiQwenCredentialStatusReqVO.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ProjectQwenCredentialLogRecordConstants.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/ai/ProjectAiQwenCredentialControllerTest.java yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/apilog/core/interceptor/ApiAccessLogInterceptor.java yudao-framework/yudao-spring-boot-starter-web/src/main/java/cn/iocoder/yudao/framework/web/core/handler/GlobalExceptionHandler.java yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/apilog/core/filter/ApiAccessLogFilterTest.java yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/apilog/core/interceptor/ApiAccessLogInterceptorTest.java yudao-framework/yudao-spring-boot-starter-web/src/test/java/cn/iocoder/yudao/framework/web/core/handler/GlobalExceptionHandlerTest.java
  git commit -m "feat: add secure qwen credential api"
  ```

---

### Task E: Embedding/chat Provider 按当前租户解析且无 fallback

**Files:**

- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolver.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolverImpl.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenCredentialPreflightValidatorImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenClientConfiguration.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImplTest.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolverImplTest.java`
- Modify: `yudao-server/src/main/resources/application.yaml`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Modify: `script/docker/tests/verify-application-config-security.Tests.ps1`

- [ ] **Step 1: RED — 每请求 resolver 与 fallback 禁止测试**

  测试两个连续租户请求使用各自 credential；同一 singleton Provider 不缓存第一次明文；租户缺失、未配置、停用、master-key 缺失、坏密文均抛稳定错误。即使设置 `DASHSCOPE_API_KEY`、`QWEN_API_KEY`、`yudao.project.ai.qwen.api-key`、BPM/generic `ai_api_key` 测试夹具，也必须失败而不能调用上游。

  Provider 测试只允许 endpoint/model/timeout 配置，Authorization 必须来自本次临时 material；上游 401/429/5xx、超时、空 embedding/choices、维度不符错误均脱敏，不包含 header/body/key。

- [ ] **Step 2: Run RED**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialResolverImplTest,ProjectQwenEmbeddingProviderImplTest,ProjectQwenChatProviderImplTest test
  & ./script/docker/tests/verify-application-config-security.Tests.ps1
  ```

  Expected: FAIL，因为 Provider 仍读取 `yudao.project.ai.qwen.api-key`，Compose 仍传 `DASHSCOPE_API_KEY`。

- [ ] **Step 3: GREEN — 移除 key 配置并接入 resolver**

  删除 Provider 的 api-key `@Value`、字段和构造器参数；删除 application/两份 Compose 的项目 Qwen key 配置，只保留非秘密 endpoint/model/timeout。每次 `embed`/`answer` 进入时调用 Resolver，并在 try-with-resources/finally 中关闭临时 material。Preflight 实现直接用候选 material 依次调用固定、无业务数据探针，不自动重试。

- [ ] **Step 4: Run GREEN and static fallback guard**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialResolverImplTest,ProjectQwenEmbeddingProviderImplTest,ProjectQwenChatProviderImplTest test
  & ./script/docker/tests/verify-application-config-security.Tests.ps1
  rg -n "DASHSCOPE_API_KEY|QWEN_API_KEY|api-key|ai_api_key" yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolverImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenCredentialPreflightValidatorImpl.java
  rg -n -- "--yudao\.project\.ai\.qwen\.api-key=|yudao\.project\.ai\.qwen\.api-key:" yudao-server/src/main/resources/application.yaml script/docker/docker-compose.yml script/docker/docker-compose.dev.yml
  ```

  Expected: tests PASS；安全契约 PASS；两条静态守卫均无输出。扫描只覆盖项目 Qwen runtime 读取点和项目专用配置键；不扫描 generic 模块的合法既有字符串，避免把未启用模块误报为 fallback，同时 Resolver 单测仍证明项目路径不会调用 generic/BPM/file/env source。

- [ ] **Step 5: Commit boundary E**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolver.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolverImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenCredentialPreflightValidatorImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImpl.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenClientConfiguration.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialResolverImplTest.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenEmbeddingProviderImplTest.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/vector/ProjectQwenChatProviderImplTest.java yudao-server/src/main/resources/application.yaml script/docker/docker-compose.yml script/docker/docker-compose.dev.yml script/docker/tests/verify-application-config-security.Tests.ps1
  git commit -m "feat: resolve qwen credentials per tenant"
  ```

---

### Task F: Dashboard 与 H5 `project:ai:query` 门禁

**Files:**

- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/dashboard/ProjectDashboardController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/dashboard/ProjectDashboardControllerTest.java`
- Modify: `mobile-h5/src/utils/permissions.ts`
- Modify: `mobile-h5/src/router/index.ts`
- Modify: `mobile-h5/src/views/HomePage.vue`
- Modify: `mobile-h5/src/views/AiInsightsPage.vue`
- Modify: `mobile-h5/tests/homePage.test.ts`
- Modify: `mobile-h5/tests/loginAndRequest.test.ts`
- Modify: `mobile-h5/tests/aiInsightsPage.test.ts`
- Modify: `mobile-h5/tests/aiInsightsStates.test.ts`

- [ ] **Step 1: RED — 后端双权限与 H5 可见性**

  Controller 测试精确断言 `/ai-insights` 使用逻辑 AND：`@ss.hasPermission('project:dashboard:query') and @ss.hasPermission('project:ai:query')`；权限矩阵为两权限→200/code0，缺任一权限→403。H5 测试同时锁定三层：Home 首页 AI 洞察按钮仅在有 `project:ai:query` 时显示/可导航；`/ai/insights` route meta/guard 缺该权限时回 `/home?denied=project:ai:query`；即使绕过 UI 直接挂载页面，页面也在发请求前再次检查权限，无权限时不调用 `/project/dashboard/ai-insights`。401/403/上游失败不得渲染假数据。

- [ ] **Step 2: Run RED**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectDashboardControllerTest test
  npm --prefix mobile-h5 run test -- tests/homePage.test.ts tests/loginAndRequest.test.ts tests/aiInsightsPage.test.ts tests/aiInsightsStates.test.ts
  ```

  Expected: 后端因当前仅有 dashboard 权限而 FAIL；H5 缺 AI 权限门禁断言 FAIL。

- [ ] **Step 3: GREEN — 最小双权限接线**

  后端只将该方法改为两个 `hasPermission` 的逻辑 AND，不改其它 dashboard 接口。H5 在 `HomePage.vue` 用 `hasStoredPermission('project:ai:query')` 控制现有 AI 洞察快捷入口，在 `router/index.ts` 为现有路由增加 `meta.permission`，并在 `AiInsightsPage.vue` 请求前复查同一权限；复用现有 denied 提示，不新增配置页、凭据按钮或凭据 API，不把前端隐藏当作后端授权证据。

- [ ] **Step 4: Run GREEN and regression**

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectDashboardControllerTest,ProjectDashboardServiceImplTest test
  npm --prefix mobile-h5 run test -- tests/homePage.test.ts tests/loginAndRequest.test.ts tests/aiInsightsPage.test.ts tests/aiInsightsStates.test.ts tests/mobileAiApi.test.ts
  npm --prefix mobile-h5 run test
  npm --prefix mobile-h5 run build
  ```

  Expected: 全部 exit 0；库存/报表 dashboard service 回归保持确定性结果。

- [ ] **Step 5: Commit boundary F**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/dashboard/ProjectDashboardController.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/dashboard/ProjectDashboardControllerTest.java mobile-h5/src/utils/permissions.ts mobile-h5/src/router/index.ts mobile-h5/src/views/HomePage.vue mobile-h5/src/views/AiInsightsPage.vue mobile-h5/tests/homePage.test.ts mobile-h5/tests/loginAndRequest.test.ts mobile-h5/tests/aiInsightsPage.test.ts mobile-h5/tests/aiInsightsStates.test.ts
  git commit -m "fix: require ai query permission for insights"
  ```

---

### Task G: 隔离 MySQL、真实本机 HTTP/UI E3 与发布守卫

**Files:**

- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialMySqlIT.java`
- Create: `script/docker/tests/ProjectQwenSecureFoundationIntegration.Tests.ps1`
- Create: `script/trial-run/project-qwen-secure-foundation-e3.mjs`

- [ ] **Step 1: RED — 集成矩阵先失败**

  MySQL IT 必须覆盖：唯一租户约束、tenant SQL 隔离、条件轮换一成功一冲突、失败前后旧行逐字段一致、事务外 probe 与短事务写入、重启后无内存 key。PowerShell 工装必须创建精确名称和任务标签的临时 MySQL 8.4 容器/卷/网络，并覆盖缺主密钥、坏 tag/AAD、损坏密文、legacy source 存在仍无 fallback；共享 MySQL 地址一律拒绝。

  ```powershell
  mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectQwenCredentialMySqlIT test
  & ./script/docker/tests/ProjectQwenSecureFoundationIntegration.Tests.ps1 -RunId qwen-secure-r1
  ```

  Expected: 首次因尚未接好真实隔离 fixture/运行服务而 FAIL；脚本仍必须执行 finally 清理并报告 created/succeeded/failed/cleaned 数量。

- [ ] **Step 2: GREEN — 完成隔离集成工装**

  隔离 IT 只装配 `src/test` 的 `ProjectQwenTestMasterKeyProvider`，并使用非真实测试 credential；测试 provider 不得进入生产 classpath。工装不从 env/file/Compose 构造生产 master-key。每个 destructive case 只连临时 MySQL；清理前核对容器、卷、网络名称都以 run id 为前缀，清理后精确计数为 0。MySQL IT 还要经过真实 `@LogRecord`/系统 OperateLog 持久链查询 `system_operate_log`，断言落库 type/subType/bizId/action/extra 仅含 safe DTO 固定字段，secret sentinel 命中 0，且没有写入项目 `ProjectOperationLog`。

- [ ] **Step 3: Run complete host verification**

  ```powershell
  mvn -pl yudao-framework/yudao-spring-boot-starter-web -Dtest=ApiAccessLogFilterTest,ApiAccessLogInterceptorTest,GlobalExceptionHandlerTest test
  mvn -pl yudao-module-project/yudao-module-project-biz -am clean test
  mvn -pl yudao-server -am -DskipTests package
  & ./script/docker/tests/DatabaseEntryContract.Tests.ps1
  & ./script/docker/tests/ProjectQwenSecureFoundationIntegration.Tests.ps1 -RunId qwen-secure-r2
  npm --prefix mobile-h5 run test
  npm --prefix mobile-h5 run build
  git diff --check
  git diff 411403156d22267c721c1f66458753e4d85b078b...HEAD -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiAnalysisServiceImpl.java
  ```

  Expected: 全部 exit 0；隔离资源残留 0；日志/响应 secret scan 0；`ProjectAiAnalysisServiceImpl.java` 零 diff。

- [ ] **Step 4: External master-key adapter READY gate**

  在构建生产镜像前，由平台负责人提供仓库外 adapter READY 证据：运行应用 classpath 中恰有一个生产 `ProjectQwenMasterKeyProvider` bean；adapter 的来源是批准的 KMS/runtime secret manager；未知 `keyVersion` 显式失败；master/fingerprint key 不出现在 Git、artifact、image history、environment、Compose、command line、数据库或日志。若任一证据缺失，停止生产部署与真实 rotate/Qwen E3，回报 `BLOCKED_EXTERNAL_MASTER_KEY_ADAPTER`；不得把 `ProjectQwenTestMasterKeyProvider`、临时 env/file/configtree 或空实现带入生产。

- [ ] **Step 5: Build and replace only application images**

  按仓库现有本机发布流程构建含精确 Git revision 的 server/nginx 镜像，只替换应用容器。替换前后记录共享 MySQL/Redis/pgvector 的 container ID、StartedAt、Image、RestartCount，要求完全不变；`48080` health 与 `http://127.0.0.1:8080` PC/H5 深链通过后才进入 E3。

- [ ] **Step 6: Real HTTP/UI E3 matrix after READY**

  ```powershell
  node ./script/trial-run/project-qwen-secure-foundation-e3.mjs --base-url http://127.0.0.1:8080 --diagnostic-url http://127.0.0.1:48080
  ```

  Expected evidence, all redacted:

  - 租户 A query/rotate/status 正向闭环；租户 B 不能读写 A metadata，body/query/header 伪造 tenantId 无效。
  - adapter READY 后，Qwen 候选 key 只通过批准的仓外 secret broker 一次性标准输入进入 E3 runner 内存，不使用参数、env 或文件；A 的 embedding/chat 各一次真实成功，记录模型、HTTP、时延、向量维度和非空回答，不记录 prompt/body/key。
  - 无效候选 key 的 embedding 或 chat 任一失败时，旧 fingerprint/version/status/updateTime 保持不变。
  - 同 expectedVersion 两个并发 rotate：恰一成功、一冲突，版本只加一。
  - 停用和 B 未配置显式失败且无 fallback；缺 master-key/坏密文只由隔离 MySQL 工装验证。
  - PC Dashboard 与 H5：缺 `project:ai:query` 为真实 403；具备该权限和 dashboard 权限才可读；前端隐藏不计授权证据。
  - 库存与报表数值、告警、权限、租户隔离回归通过，未被 Qwen 接管。
  - API access log、非 prod 控制台（若该 profile 启用）、ApiErrorLog、system OperateLog、HTTP 响应和 server/nginx 日志扫描不含 key、Authorization、ciphertext、nonce、上游 body；测试账号 logout，正式 API 清理可清理数据，租户按产品规则停用而不删除。

- [ ] **Step 7: Commit boundary G**

  ```powershell
  git add yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/credential/ProjectQwenCredentialMySqlIT.java script/docker/tests/ProjectQwenSecureFoundationIntegration.Tests.ps1 script/trial-run/project-qwen-secure-foundation-e3.mjs
  git commit -m "test: verify secure tenant qwen foundation"
  ```

---

## 最终发布门禁

- [ ] A–G 提交均通过协调规格审核、代码质量/测试真实性审核和协调独立复验。
- [ ] `git diff 411403156d22267c721c1f66458753e4d85b078b...HEAD -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiAnalysisServiceImpl.java` 无输出。
- [ ] `rg` 证明项目 Qwen runtime path 不读取 env/file/BPM/generic `ai_api_key`；非秘密 endpoint/model/timeout 仍可配置。
- [ ] Java 编译 target/source 均为 1.8；新增源码无 record/Java 9+ API。
- [ ] rotate 的 access log、非 prod interceptor、全局异常日志和系统 OperateLog 四条链路 secret sentinel 命中 0；审计未调用 `ProjectOperationLog`。
- [ ] 数据库和权限迁移先于 Resolver/Provider 发布；未配置租户明确失败，绝不临时恢复全局 key。
- [ ] 所有破坏性 DB 场景仅在精确命名、带任务标签的隔离 MySQL 中完成，cleaned=created、残留 0。
- [ ] 外部 master-key adapter READY 后才执行本机 `127.0.0.1:8080`/`48080` 的双租户 HTTP/UI E3；未 READY 时状态必须是 `BLOCKED_EXTERNAL_MASTER_KEY_ADAPTER`，不能写成通过。
- [ ] 未新增 PC/H5 配置页、generic AI 模块、retry/reset；库存/报表确定性逻辑未改变。

## 自检清单

- 规格覆盖：A=迁移，B=持久化，C=密码学，D=API/轮换/审计，E=Resolver/Provider/no-fallback，F=Dashboard/H5 权限，G=隔离 MySQL 与真实 E3。
- 类型一致：`expectedVersion` 始终为 long；DB `version` 为 BIGINT；status 只允许 `CommonStatusEnum` 的 0/1；API 不暴露 `keyVersion`。
- 明文生命周期：只存在于 rotate 请求与单次 Provider 调用；可清理副本在 finally/close 中归零；DO、VO、访问日志、控制台、异常日志和系统 OperateLog 均无明文。
- 事务一致性：外层 service 无事务，独立 write bean 的 public 方法持有短事务，Spring 测试证明 preflight=false/write=true；不存在 private `@Transactional` 或同类自调用。
- Java 兼容：仓库真实基线为 Java 8，计划和实现均不使用 record/Java 17 API。
- 冻结守卫：`ProjectAiAnalysisServiceImpl.java` 全链零 diff。
- 提交边界：每个任务只暂存其 Files 清单，失败显性化，不删除或弱化测试。
