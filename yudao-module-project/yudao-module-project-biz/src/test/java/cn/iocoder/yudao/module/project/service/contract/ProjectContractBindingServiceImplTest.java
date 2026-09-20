package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_CHANGE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_ORDER_ALREADY_BOUND;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectContractBindingServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectContractBindingServiceImpl projectContractBindingService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectContractMapper projectContractMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testBind_successKeepsOrderStateAndFinance() {
        ProjectBaseDO project = project(100L, null, "delivered");
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(activeContract(10L));
        when(projectBaseMapper.updateContractId(eq(100L), eq(10L))).thenReturn(1);

        projectContractBindingService.bind(10L, 100L, 30L);

        verify(projectBaseMapper).updateContractId(eq(100L), eq(10L));
        ProjectOperationLogCreateReqDTO log = captureLog();
        InOrder order = inOrder(projectBaseMapper, projectContractMapper, projectOperationLogService);
        order.verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectContractMapper).selectByIdForUpdate(eq(10L));
        order.verify(projectBaseMapper).updateContractId(eq(100L), eq(10L));
        order.verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        assertEquals("project_contract", log.getObjectCode());
        assertEquals(10L, log.getBizId());
        assertEquals(100L, log.getProjectId());
        assertEquals("contract_bind", log.getActionType());
        assertEquals("绑定合同", log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(null, log.getBeforeSnapshot().get("contractId"));
        assertEquals(10L, log.getAfterSnapshot().get("contractId"));
        assertLogContainsNoFinancialSnapshot(log);
        assertOrderFactsUnchanged(project, "delivered");
    }

    @Test
    void testBind_rejectsTargetContractWithHiddenProjectAssociationBeforeWrite() {
        ProjectBaseDO project = project(100L, null, "opened");
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(activeContract(10L));
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder()
                                .id(200L).contractId(10L).build()),
                        Arrays.asList(ProjectBaseDO.builder().id(200L).contractId(10L).build(),
                                ProjectBaseDO.builder().id(201L).contractId(10L).build()));

        assertServiceException(() -> projectContractBindingService.bind(10L, 100L, 30L),
                CONTRACT_NOT_EXISTS);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testBind_sameContractIsIdempotent() {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, 10L, "opened"));

        projectContractBindingService.bind(10L, 100L, 30L);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectContractMapper, projectOperationLogService);
    }

    @Test
    void testBind_cannotOverwriteAnotherContract() {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, 20L, "opened"));

        assertServiceException(() -> projectContractBindingService.bind(10L, 100L, 30L),
                CONTRACT_ORDER_ALREADY_BOUND);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectContractMapper, projectOperationLogService);
    }

    @Test
    void testBind_rejectsVoidedContract() {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, null, "opened"));
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).status(ProjectContractStatusEnum.VOIDED.getStatus()).build());

        assertServiceException(() -> projectContractBindingService.bind(10L, 100L, 30L),
                CONTRACT_STATUS_INVALID);
    }

    @Test
    void testBind_rejectsInvisibleOrMissingProject() {
        assertServiceException(() -> projectContractBindingService.bind(10L, 100L, 30L), PROJECT_NOT_EXISTS);

        verifyNoInteractions(projectContractMapper, projectOperationLogService);
    }

    @Test
    void testBind_nullOperatorFailsBeforeAnyInteraction() {
        assertThrows(IllegalArgumentException.class,
                () -> projectContractBindingService.bind(10L, 100L, null));

        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testUnbind_requiresReason() {
        assertServiceException(() -> projectContractBindingService.unbind(100L, "  ", 30L),
                CONTRACT_CHANGE_REASON_REQUIRED);

        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testUnbind_rejects501EmojiBeforeAnyInteraction() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectContractBindingService.unbind(100L, emojiReason(501), 30L));

        assertEquals("reason cannot exceed 500 characters", exception.getMessage());
        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testUnbind_nullOperatorFailsBeforeAnyInteraction() {
        assertThrows(IllegalArgumentException.class,
                () -> projectContractBindingService.unbind(100L, "客户要求拆分", null));

        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testUnbind_success() {
        String reason = emojiReason(500);
        ProjectBaseDO project = project(100L, 10L, "warranty");
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateContractId(eq(100L), isNull())).thenReturn(1);

        projectContractBindingService.unbind(100L, "\u2003" + reason + "\u3000", 30L);

        verify(projectBaseMapper).updateContractId(eq(100L), isNull());
        ProjectOperationLogCreateReqDTO log = captureLog();
        assertEquals("contract_unbind", log.getActionType());
        assertEquals(reason, log.getReason());
        assertEquals(10L, log.getBeforeSnapshot().get("contractId"));
        assertEquals(null, log.getAfterSnapshot().get("contractId"));
        assertLogContainsNoFinancialSnapshot(log);
        assertOrderFactsUnchanged(project, "warranty");
    }

    @Test
    void testUnbind_alreadyUnboundIsIdempotent() {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, null, "opened"));

        projectContractBindingService.unbind(100L, "无需归集", 30L);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectContractMapper, projectOperationLogService);
    }

    @Test
    void testTransfer_requiresReason() {
        assertServiceException(() -> projectContractBindingService.transfer(100L, 20L, null, 30L),
                CONTRACT_CHANGE_REASON_REQUIRED);

        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testTransfer_rejects501EmojiBeforeAnyInteraction() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectContractBindingService.transfer(100L, 20L, emojiReason(501), 30L));

        assertEquals("reason cannot exceed 500 characters", exception.getMessage());
        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testTransfer_nullOperatorFailsBeforeAnyInteraction() {
        assertThrows(IllegalArgumentException.class,
                () -> projectContractBindingService.transfer(100L, 20L, "合同主体调整", null));

        verifyNoInteractions(projectBaseMapper, projectContractMapper, projectOperationLogService);
    }

    @Test
    void testTransfer_success() {
        String reason = emojiReason(500);
        ProjectBaseDO project = project(100L, 10L, "partial_inbound");
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectContractMapper.selectByIdForUpdate(eq(20L))).thenReturn(activeContract(20L));
        when(projectBaseMapper.updateContractId(eq(100L), eq(20L))).thenReturn(1);

        projectContractBindingService.transfer(100L, 20L, "\u2003" + reason + "\u3000", 30L);

        verify(projectBaseMapper).updateContractId(eq(100L), eq(20L));
        ProjectOperationLogCreateReqDTO log = captureLog();
        InOrder order = inOrder(projectBaseMapper, projectContractMapper, projectOperationLogService);
        order.verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectContractMapper).selectByIdForUpdate(eq(20L));
        order.verify(projectBaseMapper).updateContractId(eq(100L), eq(20L));
        order.verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        assertEquals("contract_transfer", log.getActionType());
        assertEquals(reason, log.getReason());
        assertEquals(10L, log.getBeforeSnapshot().get("contractId"));
        assertEquals(20L, log.getAfterSnapshot().get("contractId"));
        assertLogContainsNoFinancialSnapshot(log);
        assertOrderFactsUnchanged(project, "partial_inbound");
    }

    @Test
    void testTransfer_rejectsTargetContractWithHiddenProjectAssociationBeforeWrite() {
        ProjectBaseDO project = project(100L, 10L, "opened");
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectContractMapper.selectByIdForUpdate(eq(20L))).thenReturn(activeContract(20L));
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder()
                                .id(200L).contractId(20L).build()),
                        Arrays.asList(ProjectBaseDO.builder().id(200L).contractId(20L).build(),
                                ProjectBaseDO.builder().id(201L).contractId(20L).build()));

        assertServiceException(() -> projectContractBindingService.transfer(100L, 20L, "调整合同", 30L),
                CONTRACT_NOT_EXISTS);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testTransfer_sameTargetIsIdempotent() {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, 10L, "opened"));

        projectContractBindingService.transfer(100L, 10L, "重复请求", 30L);

        verify(projectBaseMapper, never()).updateContractId(any(), any());
        verifyNoInteractions(projectContractMapper, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testBind_nonSingleAffectedRowsFailsBeforeLog(int actualRows) {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, null, "opened"));
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(activeContract(10L));
        when(projectBaseMapper.updateContractId(eq(100L), eq(10L))).thenReturn(actualRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractBindingService.bind(10L, 100L, 30L));

        assertEquals("Persistence write failed: operation=bindContract, actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUnbind_nonSingleAffectedRowsFailsBeforeLog(int actualRows) {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, 10L, "opened"));
        when(projectBaseMapper.updateContractId(eq(100L), isNull())).thenReturn(actualRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractBindingService.unbind(100L, "拆分合同", 30L));

        assertEquals("Persistence write failed: operation=unbindContract, actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testTransfer_nonSingleAffectedRowsFailsBeforeLog(int actualRows) {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project(100L, 10L, "opened"));
        when(projectContractMapper.selectByIdForUpdate(eq(20L))).thenReturn(activeContract(20L));
        when(projectBaseMapper.updateContractId(eq(100L), eq(20L))).thenReturn(actualRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractBindingService.transfer(100L, 20L, "调整合同", 30L));

        assertEquals("Persistence write failed: operation=transferContract, actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testGetProjectIdsByContractIds_groupsVisibleOrders() {
        List<Long> contractIds = Arrays.asList(10L, 20L);
        when(projectBaseMapper.selectListByContractIds(argThat(ids ->
                new ArrayList<>(ids).equals(contractIds)))).thenReturn(Arrays.asList(
                project(100L, 10L, "opened"), project(101L, 10L, "delivered"),
                project(102L, 20L, "warranty")));

        Map<Long, List<Long>> result = projectContractBindingService.getProjectIdsByContractIds(contractIds);

        assertEquals(Arrays.asList(100L, 101L), result.get(10L));
        assertEquals(Collections.singletonList(102L), result.get(20L));
    }

    @Test
    void testBindingServiceHasNoFinancialOrLifecycleDependencies() {
        List<String> prohibitedTypeFragments = Arrays.asList("Cost", "Receipt", "Stats", "Dashboard", "Lifecycle");
        for (Field field : ProjectContractBindingServiceImpl.class.getDeclaredFields()) {
            for (String fragment : prohibitedTypeFragments) {
                assertFalse(field.getType().getSimpleName().contains(fragment),
                        "Binding service must not depend on " + field.getType().getSimpleName());
            }
        }
    }

    private ProjectOperationLogCreateReqDTO captureLog() {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(captor.capture());
        return captor.getValue();
    }

    private void assertLogContainsNoFinancialSnapshot(ProjectOperationLogCreateReqDTO log) {
        List<String> forbiddenKeys = Arrays.asList("contractAmount", "totalCostAmount", "receivedAmount",
                "profitAmount", "profitRate");
        assertFalse(log.getBeforeSnapshot().keySet().stream().anyMatch(forbiddenKeys::contains));
        assertFalse(log.getAfterSnapshot().keySet().stream().anyMatch(forbiddenKeys::contains));
    }

    private void assertOrderFactsUnchanged(ProjectBaseDO project, String expectedStatus) {
        assertEquals(expectedStatus, project.getStatus());
        assertEquals(new BigDecimal("1000.00"), project.getContractAmount());
        assertEquals(new BigDecimal("200.00"), project.getTotalCostAmount());
        assertEquals(new BigDecimal("300.00"), project.getReceivedAmount());
        assertEquals(new BigDecimal("800.00"), project.getProfitAmount());
        assertEquals(new BigDecimal("0.8000"), project.getProfitRate());
    }

    private ProjectBaseDO project(Long id, Long contractId, String status) {
        return ProjectBaseDO.builder().id(id).contractId(contractId).status(status)
                .contractAmount(new BigDecimal("1000.00")).totalCostAmount(new BigDecimal("200.00"))
                .receivedAmount(new BigDecimal("300.00")).profitAmount(new BigDecimal("800.00"))
                .profitRate(new BigDecimal("0.8000")).build();
    }

    private ProjectContractDO activeContract(Long id) {
        return ProjectContractDO.builder().id(id).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build();
    }

    private String emojiReason(int count) {
        return String.join("", Collections.nCopies(count, "\uD83D\uDE00"));
    }

}
