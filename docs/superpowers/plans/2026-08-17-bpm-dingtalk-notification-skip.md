# BPM DingTalk Notification Skip Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the BPM module's runtime dependency on external SMS/DingTalk delivery so workflow state changes never call the current `DEBUG_DING_TALK` notification path.

**Architecture:** Keep the existing `BpmMessageService` interface and all Flowable call sites stable. Make its implementation an explicit deterministic no-op with non-sensitive debug diagnostics, and prove through direct behavior tests that every BPM notification method works without `SmsSendApi` or web configuration.

**Tech Stack:** Java 8, Spring Boot, Flowable 6.8.1, JUnit 5, Maven, Docker Compose Maven tool container.

---

## File map

- Modify: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImpl.java`
  - Owns the product-approved BPM external-notification skip policy.
- Create: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImplTest.java`
  - Proves all four BPM notification methods are dependency-free no-ops.

No other production, test, configuration, database, UI, SMS-channel, template, user, or mobile-number file is authorized.

### Task 1: Add the failing BPM notification-skip contract

**Files:**
- Create: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImplTest.java`

- [ ] **Step 1: Write the failing test**

Create the following test. It deliberately constructs the service without Spring dependencies: the current implementation must fail because it reaches `WebProperties`/`SmsSendApi`; the target implementation must accept all four calls without external infrastructure. The reflection assertion prevents a later accidental reintroduction of `SmsSendApi` into this implementation.

```java
package cn.iocoder.yudao.module.bpm.service.message;

import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceApproveReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceRejectReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskCreatedReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskTimeoutReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsSendApi;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;

class BpmMessageServiceImplTest {

    private final BpmMessageServiceImpl messageService = new BpmMessageServiceImpl();

    @Test
    void processInstanceApprove_skipsExternalNotification() {
        BpmMessageSendWhenProcessInstanceApproveReqDTO request =
                new BpmMessageSendWhenProcessInstanceApproveReqDTO();
        request.setProcessInstanceId("process-1");
        request.setProcessInstanceName("计划审批");
        request.setStartUserId(1L);

        assertDoesNotThrow(() -> messageService.sendMessageWhenProcessInstanceApprove(request));
    }

    @Test
    void processInstanceReject_skipsExternalNotification() {
        BpmMessageSendWhenProcessInstanceRejectReqDTO request =
                new BpmMessageSendWhenProcessInstanceRejectReqDTO();
        request.setProcessInstanceId("process-1");
        request.setProcessInstanceName("计划审批");
        request.setStartUserId(1L);
        request.setReason("测试驳回");

        assertDoesNotThrow(() -> messageService.sendMessageWhenProcessInstanceReject(request));
    }

    @Test
    void taskAssigned_skipsExternalNotification() {
        BpmMessageSendWhenTaskCreatedReqDTO request = new BpmMessageSendWhenTaskCreatedReqDTO();
        request.setProcessInstanceId("process-1");
        request.setProcessInstanceName("计划审批");
        request.setStartUserId(1L);
        request.setStartUserNickname("申请人");
        request.setTaskId("task-1");
        request.setTaskName("采购审批");
        request.setAssigneeUserId(2L);

        assertDoesNotThrow(() -> messageService.sendMessageWhenTaskAssigned(request));
    }

    @Test
    void taskTimeout_skipsExternalNotification() {
        BpmMessageSendWhenTaskTimeoutReqDTO request = new BpmMessageSendWhenTaskTimeoutReqDTO();
        request.setProcessInstanceId("process-1");
        request.setProcessInstanceName("计划审批");
        request.setTaskId("task-1");
        request.setTaskName("采购审批");
        request.setAssigneeUserId(2L);

        assertDoesNotThrow(() -> messageService.sendMessageWhenTaskTimeout(request));
    }

    @Test
    void implementation_hasNoSmsSendApiDependency() {
        boolean hasSmsDependency = Arrays.stream(BpmMessageServiceImpl.class.getDeclaredFields())
                .anyMatch(field -> SmsSendApi.class.isAssignableFrom(field.getType()));

        assertFalse(hasSmsDependency);
    }

}
```

- [ ] **Step 2: Run the test and verify RED**

Run from the repository root on the host Docker runtime:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm -am '-Dtest=BpmMessageServiceImplTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: non-zero exit. The four direct calls fail because the current implementation reaches uninitialized external notification dependencies, and the dependency assertion reports that `SmsSendApi` is present. Compilation or fixture errors do not count as the product RED; correct those and rerun until the failure is attributable to the existing notification behavior.

### Task 2: Implement the deterministic BPM notification skip

**Files:**
- Modify: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImpl.java`
- Test: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImplTest.java`

- [ ] **Step 1: Replace external delivery with explicit no-op methods**

Keep `@Service`, `@Validated`, `@Slf4j`, the class name, interface, and method signatures. Remove `SmsSendApi`, `WebProperties`, `BpmMessageConvert`, `BpmMessageEnum`, `@Resource`, `HashMap`, and `Map` imports/fields. Use this implementation body:

```java
@Service
@Validated
@Slf4j
public class BpmMessageServiceImpl implements BpmMessageService {

    @Override
    public void sendMessageWhenProcessInstanceApprove(BpmMessageSendWhenProcessInstanceApproveReqDTO reqDTO) {
        log.debug("[sendMessageWhenProcessInstanceApprove][按产品策略跳过 BPM 外部通知，processInstanceId({})]",
                reqDTO.getProcessInstanceId());
    }

    @Override
    public void sendMessageWhenProcessInstanceReject(BpmMessageSendWhenProcessInstanceRejectReqDTO reqDTO) {
        log.debug("[sendMessageWhenProcessInstanceReject][按产品策略跳过 BPM 外部通知，processInstanceId({})]",
                reqDTO.getProcessInstanceId());
    }

    @Override
    public void sendMessageWhenTaskAssigned(BpmMessageSendWhenTaskCreatedReqDTO reqDTO) {
        log.debug("[sendMessageWhenTaskAssigned][按产品策略跳过 BPM 外部通知，processInstanceId({}), taskId({})]",
                reqDTO.getProcessInstanceId(), reqDTO.getTaskId());
    }

    @Override
    public void sendMessageWhenTaskTimeout(BpmMessageSendWhenTaskTimeoutReqDTO reqDTO) {
        log.debug("[sendMessageWhenTaskTimeout][按产品策略跳过 BPM 外部通知，processInstanceId({}), taskId({})]",
                reqDTO.getProcessInstanceId(), reqDTO.getTaskId());
    }

}
```

Do not add catches, feature flags, provider checks, async executors, retry logic, outbox tables, template/channel updates, or fallback recipients.

- [ ] **Step 2: Run the target test and verify GREEN**

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm -am '-Dtest=BpmMessageServiceImplTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: `BpmMessageServiceImplTest` 5/5, zero failures/errors/skips, `BUILD SUCCESS`.

- [ ] **Step 3: Run related BPM regression tests**

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm -am '-Dtest=BpmMessageServiceImplTest,BpmTaskCompletedEventTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: target 5/5 plus `BpmTaskCompletedEventTest` 5/5, zero failures/errors/skips, `BUILD SUCCESS`. Do not claim the known unrelated `BpmProcessInstanceOperatorPropagationTest` fixture errors as fixed or introduce changes to that test.

- [ ] **Step 4: Run clean compile and diff checks**

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm -am -DskipTests clean compile
git diff --check
git status --short
```

Expected: compile and diff check exit 0. Only the two authorized files are modified; existing `.planning/` and `.vite/` remain untouched.

- [ ] **Step 5: Commit the isolated change**

```powershell
git add -- yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImpl.java yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/message/BpmMessageServiceImplTest.java
git diff --cached --check
git commit -m "fix(bpm): skip external workflow notifications"
```

Return the commit SHA, exact RED/GREEN counts, compile result, changed-file list, worktree state, and explicit unverified items. Do not deploy or touch shared services from the implementation session.

### Task 3: Independent review, deployment, and blocked E3 continuation

**Files:**
- No source edits are authorized in this task.

- [ ] **Step 1: Coordinate independent review**

Review the candidate against `docs/superpowers/specs/2026-08-17-bpm-dingtalk-notification-skip-design.md`: strict two-file diff, no SMS/auth/config/data changes, target and related tests truthful, and no catch-and-continue implementation.

- [ ] **Step 2: Integrate and verify on the authoritative branch**

After review allows integration, integrate the candidate and rerun the target 5/5, `BpmTaskCompletedEventTest` 5/5, BPM clean compile, and `git diff --check` from the authoritative branch.

- [ ] **Step 3: Perform server-only hot deployment**

Build and replace only the local server image/container. Preserve nginx, MySQL, Redis, and pgvector container identities; verify `48080/8080` health and write a no-secret environment marker containing the exact revision and server digest.

- [ ] **Step 4: Resume the retained-history plan E3**

Using the existing plan fixture and the real approver whose mobile is empty, complete the first real UserTask once. Record HTTP/CommonResult, plan status, Flowable task/process state, set-once marker, operation logs, and then prove cancel/withdraw are rejected after the real node. Do not add a mobile number or expect a DingTalk/SMS log.

- [ ] **Step 5: Finish PC/UI and restore the environment**

Release the no-secret fixture marker to PC/UI, finish the authorized plan page matrix, restore temporary role menus exactly, verify permissions are removed, keep product-approved plan/project audit history, and stop A/B tenants according to the existing finalize procedure.
