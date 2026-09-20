# BPM Model Category Gate Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent BPM model create/update requests without a non-blank category from reaching the service, safely recover the A/B `project_plan_approval` definitions, and then complete plan-approval E3 while retaining all plan records and their projects as audit history.

**Architecture:** Keep the product fix at the HTTP contract boundary by making `BpmModelSaveReqVO.category` required and non-blank; do not add a reverse category-service dependency or weaken the database constraint. A repository-external deterministic runner creates or reuses each tenant's approved category, updates A's existing model from a full GET snapshot, creates B's model with the category, and calls deploy at most once per tenant. After both definitions are READY, API/UI E3 creates uniquely prefixed plan fixtures and preserves their records and projects instead of physically deleting or bypassing project reference guards.

**Tech Stack:** Java 8, Spring MVC, Bean Validation, Mockito, JUnit 5, Flowable, MySQL, Docker Compose Maven, Python runner, local `127.0.0.1:8080`/`48080` runtime.

---

## File map and fixed boundaries

- Modify `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/vo/model/BpmModelSaveReqVO.java`: expose and enforce the non-blank category request contract.
- Create `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/BpmModelControllerTest.java`: exercise real Spring MVC JSON binding and validation for both create and update, and prove invalid requests never reach `BpmModelService`.
- Modify outside the repository only: `C:\Users\11242\AppData\Local\Temp\qa-be-p2-001-r2-e3-bpm-ready-r1\runner.py`: deterministic category/model/deploy recovery orchestration. This file is evidence tooling, not product source, and must receive a new reviewed SHA before execution.
- Keep `db/schema.sql`, `BpmModelServiceImpl`, `BpmCategoryServiceImpl`, BPMN nodes, role mappings, plan state-machine code, PC code, and shared MySQL unchanged in this package.
- Preserve existing untracked `.planning/` and `yudao-ui/yudao-ui-admin-vue3/.vite/`; never stage or delete them.

### Task 1: Add the failing MVC contract tests

**Files:**
- Create: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/BpmModelControllerTest.java`
- Read: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/BpmModelController.java`
- Read: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/vo/model/BpmModelSaveReqVO.java`

- [ ] **Step 1: Create a standalone Spring MVC fixture with the real validator and JSON converter**

```java
@ExtendWith(MockitoExtension.class)
class BpmModelControllerTest {

    @Mock
    private BpmModelService modelService;
    @Mock
    private BpmFormService formService;
    @Mock
    private BpmCategoryService categoryService;
    @Mock
    private BpmProcessDefinitionService processDefinitionService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @InjectMocks
    private BpmModelController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper()))
                .build();
    }
}
```

- [ ] **Step 2: Add create/update rejection cases for missing, null, empty, and whitespace category**

Use two endpoint arguments (`POST /bpm/model/create`, `PUT /bpm/model/update`) and these four JSON variants while keeping `key` and `name` valid:

```java
static Stream<Arguments> invalidCategoryRequests() {
    return Stream.of(
            Arguments.of("missing", null, false),
            Arguments.of("null", null, true),
            Arguments.of("empty", "", true),
            Arguments.of("blank", "   ", true));
}

private static String requestJson(String category, boolean includeCategory) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("id", "model-1");
    body.put("key", "project_plan_approval");
    body.put("name", "项目计划审批");
    if (includeCategory) {
        body.put("category", category);
    }
    return JsonUtils.toJsonString(body);
}
```

For every variant, assert HTTP 400 and `verifyNoInteractions(modelService)`. Do not assert source strings or call the validator directly; the test must pass through Spring MVC JSON binding and `@Valid`.

- [ ] **Step 3: Add valid delegation cases**

For create, stub `modelService.createModel(argThat(req -> "project_approval".equals(req.getCategory())))` to return `model-1`, perform the POST, assert HTTP 200 and response `$.data == "model-1"`, then verify one service call. For update, install a `LoginUser` with id `30L` in `SecurityContextHolder`, perform the PUT with `category="project_approval"`, assert HTTP 200 and `$.data == true`, and verify `modelService.updateModel(30L, ...)` once. Clear the security context in `@AfterEach`.

- [ ] **Step 4: Run RED**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm '-Dtest=BpmModelControllerTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: the eight invalid create/update requests currently return success or enter `BpmModelService`, so the test suite fails on HTTP/service-interaction assertions. Compilation, fixture wiring, permissions, or JSON syntax failures are test-fixture failures and must be corrected before counting RED.

### Task 2: Enforce the minimal request contract

**Files:**
- Modify: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/vo/model/BpmModelSaveReqVO.java`
- Test: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/controller/admin/definition/BpmModelControllerTest.java`

- [ ] **Step 1: Add the required OpenAPI and Bean Validation contract**

```java
import javax.validation.constraints.NotBlank;

@Schema(description = "流程分类", requiredMode = Schema.RequiredMode.REQUIRED,
        example = "project_approval")
@NotBlank(message = "流程分类不能为空")
private String category;
```

Do not add a database default, nullable migration, service fallback, category lookup inside `BpmModelServiceImpl`, trim-to-default behavior, or a new exception translation path.

- [ ] **Step 2: Run GREEN and focused regressions**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm '-Dtest=BpmModelControllerTest,BpmCategoryServiceImplTest,BpmTaskCompletedEventTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: all selected tests pass with zero failures, errors, and skips attributable to this package.

- [ ] **Step 3: Compile the BPM module from clean sources**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm -DskipTests clean compile
```

Expected: exit 0 and `BUILD SUCCESS`.

- [ ] **Step 4: Verify scope and commit the candidate**

Run `git diff --check`, verify the candidate changes exactly the VO and new controller test, stage only those paths, and commit once with:

```powershell
git commit -m "fix(bpm): require model category"
```

Return the candidate SHA, parent SHA, exact files, valid RED, GREEN counts, compile result, resource cleanup, and all unverified runtime items.

### Task 3: Independent review, integration, and server-only hot deployment

**Files:**
- Review only: the two candidate files from Tasks 1-2.
- Environment writes: existing local server image/container workflow only; no source edits unless a separately approved environment defect is found.

- [ ] **Step 1: Perform independent specification and security review**

Confirm the candidate changes only the HTTP request contract, applies equally to create/update, rejects null/empty/whitespace before service interaction, retains valid delegation, does not introduce a category-service cycle, and does not weaken the database constraint. Re-run the exact focused tests and BPM clean compile in a detached candidate worktree.

- [ ] **Step 2: Coordinator integration verification**

Check ancestry and `git diff --check`, review every changed line, run the focused tests and clean compile on the integrated main worktree, then integrate only if both review passes and coordinator commands exit 0.

- [ ] **Step 3: Build and replace only the local server application**

Build a server image from the integrated SHA, record image digest/revision and current server/nginx/MySQL/Redis/pgvector identities, replace only the server container, and verify:

```text
127.0.0.1:48080/actuator/health = HTTP 200, status UP
127.0.0.1:8080/actuator/health  = HTTP 200, status UP
PC/H5 login and deep links remain HTTP 200
MySQL/Redis/pgvector container IDs and StartedAt remain unchanged
```

Do not retry BPM deploy during hot deployment.

### Task 4: Revise and review the deterministic A/B recovery runner

**Files:**
- Modify outside repository: `C:\Users\11242\AppData\Local\Temp\qa-be-p2-001-r2-e3-bpm-ready-r1\runner.py`
- Keep fixed: `C:\Users\11242\AppData\Local\Temp\qa-be-p2-001-r2-e3-bpm-ready-r1\project_plan_approval.bpmn20.xml`

- [ ] **Step 1: Add strict category fixtures and state transitions**

The offline self-check must cover: zero category rows => create-ready; exactly one fully matching `project_approval` row => reuse; duplicate code, same-name/different-code, wrong fixed field, disabled row, malformed list/page response => fail-loud. Category response evidence may contain only non-secret ids and fixed business fields.

- [ ] **Step 2: Freeze A update and B create invariants**

A must read model id `834d22de-97f8-11f1-9245-ea54f68c280d`, build the update from its complete GET payload, change only category, call `/bpm/model/update` once, and prove all other fields plus normalized BPMN are unchanged. B may call `/bpm/model/create` once only when the target model and definition are both absent, and its create body must already contain `category=project_approval`.

- [ ] **Step 3: Enforce one deploy call maximum per tenant**

Persist per-tenant checkpoints with `not-run/reused/created/updated/deployed/failed`. Count deploy requests and abort before a second call. On A failure, B remains explicitly `not-run`. Preserve primary and logout failures separately; never delete a category/model or restore roles/tenants on a partial BPM write.

- [ ] **Step 4: Run non-mutating gates and independent review**

Run `py_compile` and `--self-check`; scan for fixed sleeps, deprecated `/update-bpmn`, old route values, secret prints, undefined names, automatic retries, and deploy loops. Record the new runner SHA and unchanged BPMN SHA. A separate reviewer must approve the exact frozen hashes before `--execute`; no API/login/write occurs in precheck.

### Task 5: Execute BPM recovery and retained-history plan E3

**Files:**
- Runtime evidence only, outside repository.
- No product source, database, role, or migration edits during E3.

- [ ] **Step 1: Execute the frozen runner once**

Using the reviewed hashes and new server revision, enable A/B through the formal bootstrap flow, execute A then B, and require category/model/definition readback plus normalized XML equality. Each tenant may receive at most one deploy request. Write `READY_FOR_PLAN_E3` only when both highest definitions are unique, active, correctly categorized, and bound to the expected models.

- [ ] **Step 2: Exercise the approval node gate with formal APIs**

With uniquely prefixed projects/plans and independent applicant/approver/operation-log-reader sessions, verify DRAFT cancel, SUBMITTED/PROCESSING withdrawal before a real approval node, `StartUserNode` exclusion, first real UserTask completion marker, rejection of later cancel/withdraw, terminal and repeated operations, reason validation, permission/cross-tenant behavior, and the withdraw-vs-task-complete race. Record HTTP status, CommonResult code/msg, business status, process/task state, marker evidence, and successful operation-log counts without storing credentials.

- [ ] **Step 3: Complete BE-P1-001 deletion-guard E3 under the approved history policy**

Create one uniquely prefixed project and linked plan through formal APIs, move the plan to an audited canceled/withdrawn/processed state as required by the scenario, and call project delete. The delete must remain rejected because the plan history is a business reference; project, plan, marker, process outcome, and audit log remain queryable under their normal visibility rules.

- [ ] **Step 4: Preserve plan records and their projects as expected audit history**

Do not physically delete, bypass guards, directly update the database, add a delete/archive endpoint, or treat retained rows as cleanup failures. The final evidence must list every retained tenantId, run prefix, projectId, planId/planNo, final plan status, processInstanceId when present, marker state, and retention reason `PRODUCT_APPROVED_AUDIT_HISTORY`. Any unrelated cost/material/temp objects still follow their existing formal cleanup paths.

- [ ] **Step 5: Restore temporary access and close the environment**

After API and PC UI E3, restore the exact saved role/menu/user-role snapshots, verify temporary permissions are absent, disable A/B through formal tenant update and re-read `status=1`, formally log out every fresh session, and report retained audit-history rows separately from unexpected residuals. Expected history does not block task acceptance; missing restore evidence, unexpected objects, failed tenant shutdown, or a secret in evidence does.

## Verification checkpoints

- Checkpoint A: Task 2 candidate has a valid behavior RED, focused GREEN, clean compile, two-file scope, and one commit.
- Checkpoint B: independent review and coordinator verification pass before integration.
- Checkpoint C: new server is healthy and data-service identities are unchanged before runner execution.
- Checkpoint D: reviewed runner/BPMN/env hashes are frozen; one deploy maximum per tenant is mechanically enforced.
- Checkpoint E: both definitions are READY before any plan fixture is created.
- Checkpoint F: plan/API/UI E3 finishes; expected plan/project history is recorded, temporary access is restored, A/B are disabled, and unexpected residual count is zero.

## Retry and scope budget

- Product-code correction budget: at most two implementation iterations within the two-file write set; a third failure stops for coordinator review.
- Runner correction budget: at most two offline harness revisions before another independent review; real `--execute` is never retried automatically.
- Runtime deployment budget: one deploy request per tenant after the fix. Any partial write stops the chain and preserves the scene.
- No expansion into AI/Qwen, expense/material withdrawal, PC type debt, database category migration, or unrelated UI optimization.
