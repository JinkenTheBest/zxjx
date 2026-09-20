# PC/H5 Tenantless Account Login Implementation Plan

> **For Codex:** REQUIRED SUB-SKILL: Use `subagent-driven-development` to execute this plan task-by-task. Every implementation task also uses `test-driven-development`; run `verification-before-completion` before reporting success.

**Goal:** PC 与 H5 仅凭账号、密码和启用时的 CAPTCHA 登录，由后端按全局唯一有效用户名确定租户，并保持登录后的租户隔离、刷新、退出和错误语义不变。

**Architecture:** 先以幂等 MySQL 迁移建立 `active_username` 生成列和全局唯一索引，再集中所有用户写路径的全局有效用户名校验与数据库冲突映射，最后由仅认证入口可用的解析服务确定租户并进入既有租户上下文。登录/刷新响应返回权威 `tenantId`，PC/H5 只消费响应值；普通账号管理 API 和全部受保护业务 API 继续使用既有租户隔离。

**Tech Stack:** Java 8、Spring Boot、MyBatis Plus、MySQL 8、JUnit/Mockito/MockMvc、Vue 3、TypeScript、Element Plus、Vant、Node Test Runner、Vitest、Docker Compose、PowerShell。

---

## 目标

- 未逻辑删除的 `system_users.username` 跨租户全局唯一；已删除用户名可复用。
- 无 `tenant-id` 的账号密码登录只做一次全局有效账号定位，不遍历租户、不重复尝试密码。
- 登录和刷新响应均返回令牌所属的 `tenantId`；旧客户端提交的 `tenant-id` 若与解析结果不一致则显性拒绝。
- PC/H5 登录首屏只保留账号、密码、登录按钮，以及启用时必须显示的 CAPTCHA。
- 数据库、后端、PC、H5 自动化通过，并在本机 `http://127.0.0.1:8080` 完成双租户真实 API/UI E3。

## 非目标

- 不删除、停用或改造后端短信、二维码、注册、找回密码、第三方登录 API；只移除 PC/H5 当前入口。
- 不让普通业务 API 忽略租户，不改变账号管理 API 的租户数据隔离、菜单、权限或数据范围。
- 不自动重命名线上冲突账号，不用默认租户掩盖重复数据，不删除全局唯一索引作为回滚手段。
- 不遍历租户尝试密码，不新增域名/站点租户映射，不返回租户名称或额外组织信息。
- 不顺手重构认证、OAuth2、租户框架或前端状态管理。

## 依赖与发布顺序

```text
A1 正式 schema / 兼容迁移 / ordered entry
  -> A2 Compose / Upgrade runner / entry-contract / 隔离 MySQL
  -> B 所有用户名写路径与唯一冲突映射
  -> C 仅登录可用的跨租户解析与租户上下文
  -> D 登录/刷新 tenantId 契约与旧 header 一致性拒绝
  -> E PC 登录页精简
  -> F H5 登录页精简
  -> G 双租户真实 API/UI E3
```

- A1/A2 完成并通过正式 Upgrade 入口与隔离 MySQL 验证后，才允许合入/部署 B–D。
- B–D 后端部署并通过无租户登录与旧 header 兼容验证后，才允许部署 E/F；禁止先隐藏租户导致半部署锁死。
- E 与 F 在 D 稳定后可并行开发，但必须一起进入 G 的发布门禁。
- 每个任务完成后由协调会话做规格审核、质量/测试真实性审核和宿主独立复跑；同一责任会话上一任务未验收前不领取下一任务。

## 文件职责图

- `db/schema.sql`：Fresh/Clean 权威 schema 中 `active_username` 生成列与唯一索引的最终形状。
- `db/system_active_username_compat_migration_20260820.sql`：Upgrade 前重复有效用户名预检、幂等兼容迁移与错误形状 fail-loud。
- `db/project_database_migrations.sql`：将新迁移登记到唯一 ordered migration 权威入口。
- `script/docker/docker-compose.dev.yml`、`script/docker/docker-compose.yml`、`script/docker/Invoke-ProjectDatabase.ps1`：在两套正式 Compose 与数据库入口中只读挂载并执行新迁移。
- `script/docker/tests/DBSchemaAuthority.Tests.ps1`、`DatabaseEntryContract.Tests.ps1`、`DatabaseUpgradeIntegration.Tests.ps1`：权威形状、正式入口和隔离 MySQL RED/GREEN/幂等/并发契约。
- `yudao-module-system/.../user/ActiveUsernameService.java` 与 `ActiveUsernameServiceImpl.java`：集中全局有效用户名查询、写前校验及唯一键异常识别；不得散落到 Controller。
- `yudao-module-system/.../auth/TenantlessLoginResolver.java`：仅认证入口调用的“用户名 -> 唯一有效用户/租户”解析边界。
- `AdminUserServiceImpl.java`、`TenantServiceImpl.java`：复用集中校验，覆盖创建、更新、导入、注册所复用的用户创建链和租户管理员创建链。
- `AdminAuthServiceImpl.java`：按确定性顺序解析租户、进入租户上下文、复用既有密码/状态/CAPTCHA/限流/审计/token 链路。
- `AuthLoginRespVO.java`：登录/刷新统一返回权威 `tenantId`。
- PC/H5 登录页、认证 API、状态和请求拦截器：删除租户发现与非目标入口，只使用响应 `tenantId`。

## Task A：正式 DB 权威链中的重复用户名预检与 `active_username` 幂等迁移

### Task A1：权威 schema、兼容迁移与 ordered entry

**提交边界：** 严格三个生产 DB 文件加一份权威测试；不得修改 Compose、runner、Java、前端或 trial-run SQL。若预检发现开发 seed 冲突，先停止并由协调会话按已批准账号口径另拆不超过三个生产文件的 seed 修订包；迁移不得暗改运行数据。

**Files:**

- Modify: `db/schema.sql`
- Create: `db/system_active_username_compat_migration_20260820.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/tests/DBSchemaAuthority.Tests.ps1`

- [ ] **A1.1 RED — 正式 DB 权威形状与 ordered entry 缺失**

  在 `DBSchemaAuthority.Tests.ps1` 增加断言：`db/schema.sql` 必须定义与 `username` 长度、字符集、排序规则一致的 STORED 生成列 `active_username`，表达式只在 `deleted = b'0'` 时返回 `username`；必须存在唯一索引；`project_database_migrations.sql` 必须且只能登记一次新兼容迁移。先运行测试，确认这些断言在实现前失败。

  ```powershell
  pwsh -NoProfile -File script/docker/tests/DBSchemaAuthority.Tests.ps1
  ```

  Expected: exit non-zero，失败精确指向缺失的 `active_username` 权威形状或 migration entry。

- [ ] **A1.2 GREEN — 实现 Fresh 权威形状和 Upgrade 兼容迁移**

  在 `db/schema.sql` 写入最终生成列/唯一索引形状。新建 `db/system_active_username_compat_migration_20260820.sql`：先按数据库实际 collation 统计未删除重复用户名；重复数大于零时 `SIGNAL SQLSTATE '45000'`，错误只含冲突组数量，不输出用户名；零重复时才检查并创建列/索引。已存在的精确形状视为成功；缺表、非 InnoDB、错误表达式、类型、字符集、排序规则或索引列/唯一性均 fail-loud，不自动替换错误对象。

- [ ] **A1.3 GREEN — 验证权威 schema 与 ordered entry**

  ```powershell
  pwsh -NoProfile -File script/docker/tests/DBSchemaAuthority.Tests.ps1
  git diff --check -- db/schema.sql db/system_active_username_compat_migration_20260820.sql db/project_database_migrations.sql script/docker/tests/DBSchemaAuthority.Tests.ps1
  ```

  Expected: authority checks exit 0；新迁移在 ordered entry 中精确出现一次。

- [ ] **A1.4 Commit**

  ```powershell
  git add db/schema.sql db/system_active_username_compat_migration_20260820.sql db/project_database_migrations.sql script/docker/tests/DBSchemaAuthority.Tests.ps1
  git commit -m "feat: define global active username schema"
  ```

### Task A2：Compose、正式 Upgrade runner 与隔离 MySQL 门禁

**提交边界：** 严格三个生产环境文件加两份测试；不得修改 A1 的 SQL、Java、前端或共享数据库。所有破坏性场景只在精确命名并带任务 label 的临时 MySQL 容器执行。

**Files:**

- Modify: `script/docker/docker-compose.dev.yml`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/Invoke-ProjectDatabase.ps1`
- Modify: `script/docker/tests/DatabaseEntryContract.Tests.ps1`
- Modify: `script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1`

- [ ] **A2.1 RED — 两套 Compose 和正式入口尚未接入迁移**

  在 entry-contract 中先断言两套 Compose 均把 `db/system_active_username_compat_migration_20260820.sql` 只读挂载到相同容器路径，runner 声明唯一 `$activeUsernameCompatMigrationPath`，并在 schema 后、seed 前执行它，同时 ordered migration 入口仍包含该迁移。运行后确认实现前失败。

  ```powershell
  pwsh -NoProfile -File script/docker/tests/DatabaseEntryContract.Tests.ps1
  docker compose -f script/docker/docker-compose.dev.yml config
  docker compose -f script/docker/docker-compose.yml config
  ```

  Expected: entry-contract 在缺少挂载/runner 顺序时 exit non-zero；两份 Compose config 本身保持可解析。

- [ ] **A2.2 RED — 隔离 MySQL 重复数据与错误形状**

  在 `DatabaseUpgradeIntegration.Tests.ps1` 增加 `ActiveUsernameRed`、`ActiveUsernameMissingTable`、`ActiveUsernameNonInnoDb`、`IncompatibleActiveUsername`、`ActiveUsernameLockContention` 和 `ActiveUsernameConcurrentEntry` 场景。`ActiveUsernameRed` 创建跨租户未删除重名数据并证明正式 `-Mode Upgrade` 在 DDL 前失败、只报告冲突组数且无部分列/索引；其余场景分别证明缺表、错误引擎/形状和锁竞争 fail-loud，完整入口并发只能一方成功、另一方得到明确锁错误。

- [ ] **A2.3 GREEN — 接入正式 DB 权威链**

  两套 Compose 只读挂载新 SQL。`Invoke-ProjectDatabase.ps1` 把迁移加入与既有 compat migration 相同的受控路径：Fresh/Upgrade 都在 seed 前执行兼容检查，随后由 `db/project_database_migrations.sql` 保持 ordered migration 权威记录；任何失败立即停止，禁止继续 seed。不得把新迁移只放进 `script/trial-run` 或 verifier。

- [ ] **A2.4 GREEN — 删除复用、幂等、并发和精确清理**

  在隔离 MySQL 覆盖：两个已删除同名成功；已删除 + 未删除同名成功；第二个未删除 insert/update 触发唯一键；连续两轮 Upgrade 形状与数据一致；最终 active 重复组为零；并发只有一个写入获胜。每个场景 finally 必须输出并断言任务容器、卷、网络残留均为零。

  ```powershell
  pwsh -NoProfile -File script/docker/tests/DatabaseEntryContract.Tests.ps1
  docker compose -f script/docker/docker-compose.dev.yml config
  docker compose -f script/docker/docker-compose.yml config
  $scenarios = @('ActiveUsernameRed', 'ActiveUsernameMissingTable', 'ActiveUsernameNonInnoDb', 'IncompatibleActiveUsername', 'ActiveUsernameLockContention', 'ActiveUsernameConcurrentEntry', 'Fresh', 'Upgrade')
  foreach ($scenario in $scenarios) {
      pwsh -NoProfile -File script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1 -Scenario $scenario
      if ($LASTEXITCODE -ne 0) { throw "Database scenario failed: $scenario" }
  }
  ```

  Expected: entry-contract、两份 Compose config 和全部隔离场景 exit 0；资源残留为零。此证据不授权对共享数据库执行 Clean。

- [ ] **A2.5 Commit**

  ```powershell
  git add script/docker/docker-compose.dev.yml script/docker/docker-compose.yml script/docker/Invoke-ProjectDatabase.ps1 script/docker/tests/DatabaseEntryContract.Tests.ps1 script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1
  git commit -m "feat: wire active username migration"
  ```

## Task B：所有用户写路径统一返回 `USER_USERNAME_EXISTS`

**提交边界：** 集中唯一性服务、用户/租户管理员写链和稳定错误映射；不得修改登录流程或前端。

**Files:**

- Create: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/user/ActiveUsernameService.java`
- Create: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/user/ActiveUsernameServiceImpl.java`
- Create: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/user/ActiveUsernameServiceImplTest.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/user/AdminUserMapper.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/user/AdminUserServiceImpl.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/tenant/TenantServiceImpl.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/ErrorCodeConstants.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/user/AdminUserServiceImplTest.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/tenant/TenantServiceImplTest.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/integration/TenantLifecycleMySqlIT.java`

- [ ] **B1 RED — enumerate every write path**

  Add failing tests for user create, username update, batch import, registration's existing user-create delegation, and tenant-admin creation. For each path, tenant B attempts an active username owned by tenant A and must receive the same `USER_USERNAME_EXISTS` business error. Verify same-record update is allowed and a deleted owner does not block reuse.

  Do not add duplicate checks to Controllers. If registration already delegates to `AdminUserService`, assert that delegation rather than creating a second registration-specific checker.

- [ ] **B2 GREEN — central global active check**

  Make `ActiveUsernameService` the sole application-layer owner of ignore-tenant active-username lookup. Normalize exactly as the current user service does, query only `deleted = false`, exclude the current user ID on update, and return deterministic zero/one/multiple outcomes. Multiple rows are an integrity failure and must be logged without exposing usernames.

- [ ] **B3 GREEN — database race maps to the same business error**

  Around the final `system_users` insert/update only, translate a duplicate-key exception to `USER_USERNAME_EXISTS` only when the violated constraint is the new `active_username` unique index. Re-throw every other database exception unchanged. Add tests for both the named index collision and an unrelated duplicate key.

- [ ] **B4 Host verification**

  ```powershell
  mvn -pl yudao-module-system -am -Dtest=ActiveUsernameServiceImplTest,AdminUserServiceImplTest,TenantServiceImplTest,TenantLifecycleMySqlIT -Dsurefire.failIfNoSpecifiedTests=false test
  mvn -pl yudao-module-system -am -DskipTests compile
  ```

  Expected: BUILD SUCCESS; all listed write paths use the stable error; no Controller gains business rules.

- [ ] **B5 Commit**

  ```powershell
  git add <Task-B-files-only>
  git commit -m "feat: enforce active username uniqueness on writes"
  ```

## Task C：仅登录可用的跨租户用户名解析与 tenant context

**提交边界：** 只含认证领域解析器和账号密码登录编排；不得扩大普通业务查询的忽略租户范围。

**Files:**

- Create: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/TenantlessLoginResolver.java`
- Create: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/auth/TenantlessLoginResolverTest.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthService.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthServiceImpl.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/user/AdminUserMapper.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthServiceImplTest.java`

- [ ] **C1 RED — deterministic resolver outcomes**

  Add failing tests for: no active user -> existing generic login failure; exactly one -> tenant ID returned; multiple active rows -> fail-loud integrity error plus security log; deleted row ignored. Assert one global username lookup and no loop over tenant IDs.

- [ ] **C2 RED — authentication still occurs inside the resolved tenant**

  Assert order: request/CAPTCHA/limit format checks; one ignore-tenant username lookup; tenant existence/status check; enter the resolved tenant context; re-read the user in that tenant; execute existing password/account status/social binding/login-log/token logic once. Wrong password, disabled account and disabled tenant must preserve the existing non-enumerating external error semantics and single rate-limit/audit count.

- [ ] **C3 GREEN — minimal resolver and tenant context**

  Implement the global lookup in `TenantlessLoginResolver`; expose it only to `AdminAuthServiceImpl`. Use the existing tenant utility for one bounded ignore-tenant query and one bounded resolved-tenant execution. Never put tenant-ignore annotations on Controller methods or account-management APIs.

- [ ] **C4 Host verification and commit**

  ```powershell
  mvn -pl yudao-module-system -am -Dtest=TenantlessLoginResolverTest,AdminAuthServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test
  mvn -pl yudao-module-system -am -DskipTests compile
  git add <Task-C-files-only>
  git commit -m "feat: resolve tenant for account login"
  ```

## Task D：登录/刷新返回 `tenantId`，旧 tenant header 不匹配显性拒绝

**提交边界：** 认证 HTTP 契约、刷新租户稳定性和兼容 header 检查；不得修改业务拦截器的租户隔离规则。

**Files:**

- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/auth/vo/AuthLoginRespVO.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/controller/admin/auth/AuthController.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthService.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthServiceImpl.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/oauth2/OAuth2TokenServiceImpl.java`
- Modify: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/oauth2/OAuth2TokenService.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/auth/AdminAuthServiceImplTest.java`
- Modify: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/service/oauth2/OAuth2TokenServiceImplTest.java`
- Create: `yudao-module-system/src/test/java/cn/iocoder/yudao/module/system/controller/admin/auth/TenantlessAuthControllerTest.java`
- No changes: `yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/dal/mysql/oauth2/OAuth2RefreshTokenMapper.java`

- [ ] **D1 RED — response and compatibility contract**

  Add MockMvc/service tests proving: login without header succeeds and returns resolved `tenantId`; login with matching legacy header succeeds; mismatching header is rejected before password verification/token creation。对 refresh 另断言：无 `tenant-id` 时只执行一次受控 ignore-tenant refresh-token 精确查询；取到 token 自带 `tenantId` 后才进入该租户上下文；匹配旧 header 成功，不匹配在删除旧 access token 或重签前显性拒绝；伪造 header 不能把 refresh 移到其它租户。未知、过期或数据完整性破坏的 refresh token 必须沿既有稳定失败语义 fail-loud。

- [ ] **D2 GREEN — authoritative tenant response**

  Add non-null `tenantId` to `AuthLoginRespVO` and populate it from the issued token/user identity for both login and refresh. 登录仍使用 Task C 的账号解析。refresh-token 在没有 tenant header 时必须按以下固定顺序执行：

  1. 仅由 `AdminAuthServiceImpl` 的 refresh 认证入口发起一个受控 `TenantUtils.executeIgnore` 区段，通过 `OAuth2TokenService` 按 refresh-token 精确读取唯一记录；ignore-tenant 区段只允许读出该记录及其 `tenantId`。
  2. 记录不存在按既有 refresh 失败返回；多条或 `tenantId` 为空属于完整性破坏，显性失败并记录脱敏安全日志。
  3. 若旧客户端提供 `tenant-id`，只断言它与 token 的 `tenantId` 相等；不匹配立即拒绝，客户端值绝不能覆盖 token 身份。
  4. 退出 ignore-tenant 区段后，以 token 的 `tenantId` 进入 `TenantUtils.execute(tenantId, ...)`，在该租户上下文内完成 client/过期校验、旧 access-token 删除、refresh-token 删除或保留、访问令牌重签和用户信息加载。
  5. 返回新令牌真实 `tenantId`。不得给 `OAuth2RefreshTokenMapper` 增加普通全局方法、`@TenantIgnore` 或改变其业务调用默认租户过滤；其它 OAuth2/API 调用仍走原租户边界。

  使用既有稳定认证失败 envelope，不向客户端泄露真实租户。

- [ ] **D3 Regression — protected APIs remain tenant isolated**

  Extend tests to prove an A token plus B header cannot access B account-management/business data and that account-management queries still apply current-tenant filtering.

- [ ] **D4 Host verification and commit**

  ```powershell
  mvn -pl yudao-module-system -am -Dtest=TenantlessAuthControllerTest,AdminAuthServiceImplTest,OAuth2TokenServiceImplTest,AdminUserServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test
  mvn -pl yudao-module-system -am -DskipTests compile
  git add <Task-D-files-only>
  git commit -m "feat: return authoritative tenant on auth"
  ```

## Task E：PC 仅保留账号、密码、验证码和登录

**提交边界：** PC 登录 UI、认证类型/状态和行为测试；不得删除后端 API 或改其它业务页面。

**Files:**

- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/Login/BrandLogin.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/Login/components/LoginForm.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/Login/components/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/login/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/login/types.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/store/modules/user.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/utils/auth.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/config/axios/service.ts`
- Create: `yudao-ui/yudao-ui-admin-vue3/tests/ui/pc-tenantless-login.test.mjs`

- [ ] **E1 RED — visible surface and network behavior**

  Mount the real `BrandLogin.vue` composition and `LoginForm.vue`，assert the form exposes account, password, login and enabled CAPTCHA only. Assert `BrandLogin.vue` no longer imports or mounts `ForgetPasswordForm`；assert absence of tenant, remember-password, forgot-password, mobile, QR, register and third-party controls. Assert initial render and submit perform no tenant-discovery request. 测试必须检查真实组件树/DOM，不能只做 CSS 选择器或源码字符串隐藏断言。

- [ ] **E2 RED — successful and failed state transitions**

  Assert success stores only response `tenantId`, token and existing identity state before protected requests; response lacking `tenantId` fails loudly. Failure preserves username, does not persist password, shows backend error, and rapid double-click produces one login request. Logout clears token and tenant state.

- [ ] **E3 GREEN — remove only PC entry points**

  Delete tenant discovery, tenant form state and password persistence from `LoginForm.vue`。在 `BrandLogin.vue` 中同时删除 `ForgetPasswordForm` import 与 `<ForgetPasswordForm />` 挂载节点；不得用 CSS、`v-show`、条件恒 false 或不可达样式隐藏。Remove imports/rendering of other alternative login forms from the current login composition, but do not delete their backend endpoints. Keep CAPTCHA, brand and non-login-method explanatory text.

- [ ] **E4 Host verification and commit**

  ```powershell
  Set-Location yudao-ui/yudao-ui-admin-vue3
  node --test tests/auth-state.test.mjs
  node --test tests/ui/*.test.mjs
  pnpm ts:check
  pnpm build:prod
  git add <Task-E-files-only>
  git commit -m "feat: simplify pc account login"
  ```

  Expected: focused test and related suite PASS; type check/build exit 0. If the repository-wide type baseline still has an already-recorded failure, report exact old/new counts and do not weaken this task's checks.

## Task F：H5 同样精简并采用响应 `tenantId`

**提交边界：** H5 登录页、认证请求/状态和现有登录测试；不得增加替代登录方式。

**Files:**

- Modify: `mobile-h5/src/views/LoginPage.vue`
- Modify: `mobile-h5/src/api/auth.ts`
- Modify: `mobile-h5/src/stores/auth.ts`
- Modify: `mobile-h5/src/utils/request.ts`
- Modify: `mobile-h5/tests/loginAndRequest.test.ts`

- [ ] **F1 RED — surface, request and response tenant**

  Extend the real login/request test to assert only account/password/login are visible; no tenant input or tenant discovery occurs; successful login stores response `tenantId` before the first protected request; missing `tenantId` fails loudly; double submit produces one request.

- [ ] **F2 RED — failure, logout and anonymous deep link**

  Assert failure keeps username, never persists password and renders the backend error; logout clears token/tenant; an anonymous deep link redirects to login without showing stale business content.

- [ ] **F3 GREEN — minimal H5 implementation**

  Remove tenant name/id form state and discovery calls from `LoginPage.vue`; use the response's `tenantId` in the existing auth store/request header path. Do not add mobile, QR, register, forgot-password or third-party alternatives.

- [ ] **F4 Host verification and commit**

  ```powershell
  Set-Location mobile-h5
  npm run test -- tests/loginAndRequest.test.ts
  npm run test
  npm run build
  git add <Task-F-files-only>
  git commit -m "feat: simplify h5 account login"
  ```

  Expected: focused 与 full Vitest exit 0；`npm run build` 内置的 `vue-tsc --noEmit` 与 Vite production build 均 exit 0。本项目没有独立 `type-check` script，不得记录未执行的类型命令。

## Task G：双租户真实 API/UI E3 与发布门禁

**提交边界：** 只允许测试证据和已批准的环境脚本提交；发现产品/范围缺口先只读核验并交用户裁决，不在本任务顺手修代码。

**Files:**

- Modify only if an automated E3 contract is approved: `script/trial-run/provisioning/api-client.mjs`
- Create only if approved: `script/trial-run/provisioning/tests/tenantless-account-login-e3.test.mjs`
- No changes: `.planning/`
- No changes: `yudao-ui/yudao-ui-admin-vue3/.vite/`

- [ ] **G1 Deploy in the only safe order**

  On the host, record current source SHA, server/nginx digests and MySQL/Redis/pgvector container IDs/StartedAt. Run A's precheck and migration first. Build and replace the local server image, verify backend login/refresh, then build and replace nginx with E/F. Never deploy E/F against the old backend.

- [ ] **G2 Real API matrix with two tenants**

  Using one approved bootstrap account, create or select tenant A/B users with distinct globally unique usernames. Each user performs a fresh login without `tenant-id`; assert response `tenantId` matches its real tenant. Cover matching/mismatching legacy header, wrong password, unknown user, disabled user, disabled tenant, refresh tenant stability, logout/old refresh rejection, and A-token-to-B-data denial. Verify failures do not reveal tenant ownership and rate-limit/audit counts are not duplicated.

- [ ] **G3 Real write-path and database matrix**

  Through formal APIs, exercise create, rename, import, registration delegation where enabled, and tenant-admin creation. Cross-tenant active duplicates must return `USER_USERNAME_EXISTS`; deleted username reuse must succeed. Run the isolated concurrent insert/update case to prove the database winner/loser behavior without touching shared data directly.

- [ ] **G4 Real PC browser matrix at `http://127.0.0.1:8080/admin/`**

  For A and B in separate fresh browser contexts: verify first screen contents, CAPTCHA when enabled, zero tenant-discovery requests, one POST on rapid double-click, response tenant storage, correct protected request header, existing home/permission routing, visible failure with username retained and no password persistence, refresh, logout and anonymous deep link. Capture network, console and screenshot evidence without secrets.

- [ ] **G5 Real H5 browser matrix at `http://127.0.0.1:8080/m/`**

  Repeat the PC identity, request-count, tenant storage, failure, refresh, logout and anonymous deep-link checks on H5. Confirm no tenant or alternative-login control appears at supported mobile widths.

- [ ] **G6 Data isolation and cleanup**

  Prove account-management API lists remain tenant scoped and A tokens cannot observe B users/business objects. Report total/pass/fail/blocked/not-run and created/cleaned/cleanup-failed counts. Clean only task-labelled data through formal APIs; do not stop, rebuild, clear or replace shared MySQL/Redis/pgvector.

- [ ] **G7 Final host commands**

  ```powershell
  pwsh -NoProfile -File script/docker/tests/DBSchemaAuthority.Tests.ps1
  pwsh -NoProfile -File script/docker/tests/DatabaseEntryContract.Tests.ps1
  docker compose -f script/docker/docker-compose.dev.yml config
  docker compose -f script/docker/docker-compose.yml config
  $dbScenarios = @('ActiveUsernameRed', 'ActiveUsernameMissingTable', 'ActiveUsernameNonInnoDb', 'IncompatibleActiveUsername', 'ActiveUsernameLockContention', 'ActiveUsernameConcurrentEntry', 'Fresh', 'Upgrade')
  foreach ($scenario in $dbScenarios) {
      pwsh -NoProfile -File script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1 -Scenario $scenario
      if ($LASTEXITCODE -ne 0) { throw "Database scenario failed: $scenario" }
  }
  mvn -pl yudao-module-system -am -Dtest=ActiveUsernameServiceImplTest,AdminUserServiceImplTest,TenantServiceImplTest,TenantlessLoginResolverTest,TenantlessAuthControllerTest,AdminAuthServiceImplTest,OAuth2TokenServiceImplTest,TenantLifecycleMySqlIT -Dsurefire.failIfNoSpecifiedTests=false test
  mvn -pl yudao-module-system -am -DskipTests compile
  Set-Location yudao-ui/yudao-ui-admin-vue3
  node --test tests/auth-state.test.mjs
  node --test tests/ui/*.test.mjs
  pnpm ts:check
  pnpm build:prod
  Set-Location ../../../mobile-h5
  npm run test -- tests/loginAndRequest.test.ts
  npm run test
  npm run build
  Set-Location ..
  git diff --check
  ```

  Expected: all focused suites and builds exit 0; any known unrelated baseline failure is reported with exact counts and is not silently ignored.

- [ ] **G8 Final integration boundary**

  Keep A–F as separate reviewable commits. After two-stage review and E3 acceptance, integrate in dependency order A → B → C → D → E/F. Do not squash away RED/GREEN evidence references; do not update `docs/PROJECT_LEDGER.md` until the coordinator has accepted the corresponding task report.

## Final acceptance checklist

- [ ] Active duplicates fail before migration; exact migration is idempotent; deleted usernames remain reusable.
- [ ] Every user write path returns `USER_USERNAME_EXISTS`, including database-race losers; unrelated SQL errors remain visible.
- [ ] Login performs one global active-user lookup and one password attempt in the resolved tenant; no tenant iteration exists.
- [ ] Login/refresh return authoritative `tenantId`; mismatching legacy header is rejected and cannot override identity.
- [ ] Account management and protected business APIs remain tenant isolated.
- [ ] PC/H5 expose only approved controls, issue no discovery request and persist no password.
- [ ] Backend is deployed before clients; shared data containers are not restarted or replaced.
- [ ] Double-tenant API/PC/H5 E3, refresh, logout, anonymous deep links, negative cases and cleanup statistics are complete.

## Rollback

- Roll back PC/H5 and backend images together to the previous known-good login UI if runtime authentication fails.
- Keep the validated global active-username constraint unless a separately approved data-risk assessment authorizes its removal.
- Never restore service by accepting a mismatching tenant header, scanning tenants, weakening tenant isolation, deleting the unique index, or silently renaming accounts.
