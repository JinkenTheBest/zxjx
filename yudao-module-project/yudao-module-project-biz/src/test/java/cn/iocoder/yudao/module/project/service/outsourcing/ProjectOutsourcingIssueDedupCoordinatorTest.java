package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectOutsourcingIssueDedupCoordinatorTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 920078L;
    private static final Long ISSUE_ID = 100L;
    private static final Long ORDER_ID = 200L;
    private static final Long PROJECT_ID = 300L;
    private static final Long OPERATOR_ID = 400L;

    @InjectMocks
    private ProjectOutsourcingIssueDedupCoordinator coordinator;
    @Mock
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock
    private ProjectOutsourcingIssueMapper issueMapper;
    @Spy
    private ProjectOutsourcingRequestHasher requestHasher = new ProjectOutsourcingRequestHasher();

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void hashCreateShouldPreserveExistingPayloadSemantics() {
        ProjectOutsourcingIssueCreateDTO request = ProjectOutsourcingIssueCreateDTO.builder()
                .requestId(" create-1 ").issueNo(" IS-001 ").orderId(ORDER_ID).remark(" remark ")
                .items(Arrays.asList(
                        ProjectOutsourcingIssueItemDTO.builder().orderItemId(11L)
                                .quantity(new BigDecimal("2.5000")).sourceWarehouseCode(" main ").build(),
                        ProjectOutsourcingIssueItemDTO.builder().orderItemId(12L)
                                .quantity(new BigDecimal("3.0000")).sourceWarehouseCode(" backup ").build()))
                .build();

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("action", "CREATE_ISSUE");
        expected.put("operatorUserId", OPERATOR_ID);
        expected.put("requestId", request.getRequestId());
        expected.put("issueNo", request.getIssueNo());
        expected.put("orderId", request.getOrderId());
        expected.put("remark", request.getRemark());
        expected.put("items", Arrays.asList(
                itemPayload(11L, "2.5000", " main "),
                itemPayload(12L, "3.0000", " backup ")));

        assertEquals(requestHasher.hash(expected), coordinator.hashCreate(request, OPERATOR_ID));
    }

    @Test
    void hashUpdateAndActionShouldPreserveExistingPayloadSemantics() {
        ProjectOutsourcingIssueUpdateDTO request = ProjectOutsourcingIssueUpdateDTO.builder()
                .id(ISSUE_ID).requestId("update-1").remark("changed")
                .items(Arrays.asList(ProjectOutsourcingIssueItemDTO.builder().orderItemId(11L)
                        .quantity(new BigDecimal("2.5000")).sourceWarehouseCode("MAIN").build()))
                .build();
        Map<String, Object> expectedUpdate = new LinkedHashMap<>();
        expectedUpdate.put("action", "UPDATE_ISSUE");
        expectedUpdate.put("operatorUserId", OPERATOR_ID);
        expectedUpdate.put("requestId", request.getRequestId());
        expectedUpdate.put("issueId", request.getId());
        expectedUpdate.put("remark", request.getRemark());
        expectedUpdate.put("items", Arrays.asList(itemPayload(11L, "2.5000", "MAIN")));
        Map<String, Object> expectedAction = new LinkedHashMap<>();
        expectedAction.put("action", "REVERSE_ISSUE");
        expectedAction.put("issueId", ISSUE_ID);
        expectedAction.put("operatorUserId", OPERATOR_ID);
        expectedAction.put("reason", " reverse ");

        assertEquals(requestHasher.hash(expectedUpdate), coordinator.hashUpdate(request, OPERATOR_ID));
        assertEquals(requestHasher.hash(expectedAction),
                coordinator.hashAction(ISSUE_ID, " reverse ", OPERATOR_ID, "REVERSE_ISSUE"));
    }

    @Test
    void beginDraftCommandShouldCreateTenantScopedPendingRecord() {
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO command = invocation.getArgument(0);
            command.setId(10L);
            return 1;
        });

        ProjectOutsourcingCommandDedupDO actual = coordinator.beginDraftCommand(
                "create-1", "CREATE_ISSUE", null, "hash-1");

        assertEquals(10L, actual.getId());
        assertEquals(TENANT_ID, actual.getTenantId());
        assertEquals("create-1", actual.getRequestId());
        assertEquals("CREATE_ISSUE", actual.getAction());
        assertEquals("OUTSOURCING_ISSUE", actual.getBusinessType());
        assertEquals("hash-1", actual.getRequestHash());
        assertEquals(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus(), actual.getStatus());
        assertFalse(coordinator.isCompleted(actual));
    }

    @Test
    void beginDraftCommandShouldReturnValidatedSucceededReplay() {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "create-1", "CREATE_ISSUE", ISSUE_ID, "hash-1", "DRAFT");
        doThrow(new DuplicateKeyException("duplicate"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-1", "CREATE_ISSUE"))
                .thenReturn(existing);

        ProjectOutsourcingCommandDedupDO actual = coordinator.beginDraftCommand(
                "create-1", "CREATE_ISSUE", null, "hash-1");

        assertSame(existing, actual);
        assertTrue(coordinator.isCompleted(actual));
    }

    @Test
    void beginDraftCommandShouldRejectPendingReplay() {
        ProjectOutsourcingCommandDedupDO existing = ProjectOutsourcingCommandDedupDO.builder()
                .requestId("update-1").action("UPDATE_ISSUE").businessType("OUTSOURCING_ISSUE")
                .businessId(ISSUE_ID).requestHash("hash-1")
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        arrangeDuplicate("update-1", "UPDATE_ISSUE", existing);

        assertServiceException(() -> coordinator.beginDraftCommand(
                "update-1", "UPDATE_ISSUE", ISSUE_ID, "hash-1"),
                OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
    }

    @Test
    void beginDraftCommandShouldRejectMismatchedReplay() {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "update-1", "UPDATE_ISSUE", ISSUE_ID + 1, "hash-1", "DRAFT");
        arrangeDuplicate("update-1", "UPDATE_ISSUE", existing);

        assertServiceException(() -> coordinator.beginDraftCommand(
                "update-1", "UPDATE_ISSUE", ISSUE_ID, "hash-1"),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @Test
    void beginDraftCommandShouldFailLoudWhenDuplicateCannotBeReloaded() {
        arrangeDuplicate("create-1", "CREATE_ISSUE", null);

        assertServiceException(() -> coordinator.beginDraftCommand(
                "create-1", "CREATE_ISSUE", null, "hash-1"), OUTSOURCING_PERSISTENCE_FAILED);
    }

    @ParameterizedTest
    @CsvSource({"CONFIRM_ISSUE, CONFIRMED", "REVERSE_ISSUE, REVERSED"})
    void beginCommandShouldReturnReplayAfterLockingMatchingIssue(String action, String expectedStatus) {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "action-1", action, ISSUE_ID, "hash-1", expectedStatus);
        arrangeDuplicate("action-1", action, existing);
        ProjectOutsourcingIssueDO visible = issue("DRAFT");
        ProjectOutsourcingIssueDO current = issue(expectedStatus);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(current);

        ProjectOutsourcingCommandDedupDO actual = coordinator.beginCommand(
                "action-1", action, ISSUE_ID, "hash-1", visible);

        assertSame(existing, actual);
        verify(issueMapper).selectByIdForUpdate(ISSUE_ID);
    }

    @Test
    void beginCommandShouldReturnOriginalConfirmReplayAfterIssueWasReversed() {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "confirm-1", "CONFIRM_ISSUE", ISSUE_ID, "hash-1", "CONFIRMED");
        arrangeDuplicate("confirm-1", "CONFIRM_ISSUE", existing);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(issue("REVERSED"));

        ProjectOutsourcingCommandDedupDO actual = coordinator.beginCommand(
                "confirm-1", "CONFIRM_ISSUE", ISSUE_ID, "hash-1", issue("REVERSED"));

        assertSame(existing, actual);
    }

    @Test
    void beginDeleteCommandShouldReturnSuccessfulReplayWithoutReloadingDeletedIssue() {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "delete-1", "DELETE_ISSUE", ISSUE_ID, "hash-1", "DELETED");
        arrangeDuplicate("delete-1", "DELETE_ISSUE", existing);

        ProjectOutsourcingCommandDedupDO actual = coordinator.beginDeleteCommand(
                "delete-1", ISSUE_ID, "hash-1");

        assertSame(existing, actual);
        verifyNoInteractions(issueMapper);
    }

    @Test
    void beginCommandShouldRejectChangedIssueContext() {
        ProjectOutsourcingCommandDedupDO existing = succeededCommand(
                "confirm-1", "CONFIRM_ISSUE", ISSUE_ID, "hash-1", "CONFIRMED");
        arrangeDuplicate("confirm-1", "CONFIRM_ISSUE", existing);
        ProjectOutsourcingIssueDO current = issue("CONFIRMED");
        current.setProjectId(PROJECT_ID + 1);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(current);

        assertServiceException(() -> coordinator.beginCommand("confirm-1", "CONFIRM_ISSUE",
                ISSUE_ID, "hash-1", issue("DRAFT")), OUTSOURCING_ISSUE_STATUS_INVALID);
    }

    @Test
    void completeDraftCommandShouldPersistAndUpdateCommand() {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder().id(10L)
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);

        coordinator.completeDraftCommand(command, ISSUE_ID);

        ArgumentCaptor<Map<String, Object>> resultCaptor = ArgumentCaptor.forClass(Map.class);
        verify(commandDedupMapper).updatePendingToSucceeded(
                org.mockito.ArgumentMatchers.eq(10L), org.mockito.ArgumentMatchers.eq(ISSUE_ID),
                org.mockito.ArgumentMatchers.eq(ISSUE_ID), resultCaptor.capture());
        assertEquals("DRAFT", resultCaptor.getValue().get("status"));
        assertEquals(ISSUE_ID, command.getBusinessId());
        assertEquals(ISSUE_ID, command.getResultId());
        assertEquals(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus(), command.getStatus());
    }

    @Test
    void completeCommandShouldFailLoudOnLostPendingTransition() {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder().id(10L)
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(0);

        assertServiceException(() -> coordinator.completeCommand(command, ISSUE_ID, "CONFIRMED"),
                OUTSOURCING_PERSISTENCE_FAILED);
    }

    private void arrangeDuplicate(String requestId, String action, ProjectOutsourcingCommandDedupDO existing) {
        doThrow(new DuplicateKeyException("duplicate"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action)).thenReturn(existing);
    }

    private static ProjectOutsourcingCommandDedupDO succeededCommand(String requestId, String action,
            Long issueId, String requestHash, String resultStatus) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issueId", new BigDecimal(issueId + ".0"));
        result.put("status", resultStatus);
        return ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId).action(action).businessType("OUTSOURCING_ISSUE")
                .businessId(issueId).requestHash(requestHash)
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(issueId).resultJson(result).build();
    }

    private static ProjectOutsourcingIssueDO issue(String status) {
        return ProjectOutsourcingIssueDO.builder().id(ISSUE_ID).orderId(ORDER_ID)
                .projectId(PROJECT_ID).status(status).build();
    }

    private static Map<String, Object> itemPayload(Long orderItemId, String quantity, String warehouseCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderItemId", orderItemId);
        result.put("quantity", new BigDecimal(quantity));
        result.put("sourceWarehouseCode", warehouseCode);
        return result;
    }

}
