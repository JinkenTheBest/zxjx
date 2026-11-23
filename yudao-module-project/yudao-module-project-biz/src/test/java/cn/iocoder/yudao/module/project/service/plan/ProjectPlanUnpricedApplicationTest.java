package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class ProjectPlanUnpricedApplicationTest extends BaseMockitoUnitTest {
    @org.mockito.Mock
    private cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate purchaseProcessGate;

    @InjectMocks private ProjectPlanApprovalServiceImpl service;
    @Mock private ProjectPlanApprovalMapper mapper;
    @Mock private ProjectPlanPurchaseItemService items;
    @Mock private ProjectCustomIndexService indexes;
    @Mock private ProjectOperationLogService logs;
    @Mock private cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi processes;
    @Mock private cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService config;
    @Mock private cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projects;
    @BeforeEach void policy() {
        ReflectionTestUtils.setField(service, "applicationActionPolicy", new ProjectApplicationActionPolicy());
    }
    @Test void ordinaryPlanWithoutConfigNeverCreatesProcess() {
        ProjectPlanApprovalDO plan = draft("draft", "1"); plan.setPlanType("material");
        when(config.getGeneralPlanApprovalProcessKey()).thenThrow(
                cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_KEY_EMPTY));
        assertThrows(ServiceException.class, () -> service.submitPlanApproval(1L, 1L, plan.getId(), null));
        verify(processes, never()).createProcessInstance(any(), any());
        verify(config, never()).getPlanApprovalProcessKey();
        verify(mapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }
    @Test void ordinaryPlanUsesOwnConfiguredFlow() {
        ProjectPlanApprovalDO plan = draft("draft", "1"); plan.setPlanType("material");
        when(config.getGeneralPlanApprovalProcessKey()).thenReturn("general-plan-flow");
        when(mapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);
        when(processes.createProcessInstance(eq(1L), any())).thenReturn("general-instance");
        service.submitPlanApproval(1L, 1L, plan.getId(), null);
        ArgumentCaptor<cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO> req =
                ArgumentCaptor.forClass(cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO.class);
        verify(processes).createProcessInstance(eq(1L), req.capture());
        assertEquals("general-plan-flow", req.getValue().getProcessDefinitionKey());
        verify(config, never()).getPlanApprovalProcessKey();
        verifyNoInteractions(purchaseProcessGate);
    }
    @ParameterizedTest @ValueSource(strings = {"0", "1", "-1"})
    void createRejectsSuppliedAmount(String amount) {
        ProjectPlanApprovalSaveReqVO req = request(); req.setAmount(new BigDecimal(amount));
        ServiceException error = assertThrows(ServiceException.class, () -> service.createPlanApproval(1L, 1L, req));
        assertTrue(error.getMessage().contains("申请阶段不能填写采购总额"));
        verify(mapper, never()).insert(any(ProjectPlanApprovalDO.class));
    }
    @ParameterizedTest @ValueSource(strings = {"0", "1"})
    void updateRejectsSuppliedAmount(String amount) {
        draft("draft", "1"); ProjectPlanApprovalSaveReqVO req = request(); req.setAmount(new BigDecimal(amount));
        assertThrows(ServiceException.class, () -> service.updatePlanApproval(1L, 1L, req));
        verify(mapper, never()).updateDraft(any());
    }
    @Test void updateClearsStaleDraftAmount() {
        ProjectPlanApprovalDO plan = draft("draft", "1"); plan.setAmount(new BigDecimal("99"));
        when(mapper.updateDraft(any())).thenReturn(1);
        service.updatePlanApproval(1L, 1L, request());
        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).updateDraft(saved.capture()); assertNull(saved.getValue().getAmount());
    }
    @Test void nonPurchaseDraftKeepsExistingAmountWhenOmitted() {
        ProjectPlanApprovalDO plan = draft("draft", "1"); plan.setPlanType("other"); plan.setAmount(new BigDecimal("99"));
        ProjectPlanApprovalSaveReqVO req = request(); req.setPlanType("other"); req.setProjectId(10L);
        when(projects.selectByIdForApplicationForUpdate(10L)).thenReturn(new cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO());
        when(mapper.updateDraft(any())).thenReturn(1);
        service.updatePlanApproval(1L, 1L, req);
        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).updateDraft(saved.capture()); assertEquals(new BigDecimal("99"), saved.getValue().getAmount());
    }
    @Test void createAndSubmitKeepAmountNullInDatabaseWriteAndProcessVariables() {
        when(mapper.insert(any(ProjectPlanApprovalDO.class))).thenAnswer(invocation -> {
            ProjectPlanApprovalDO row = invocation.getArgument(0); row.setId(100L); assertNull(row.getAmount()); return 1;
        });
        assertEquals(100L, service.createPlanApproval(1L, 1L, request()));
        ProjectPlanApprovalDO stored = draft("draft", "1");
        stored.setBudget(new BigDecimal("113.75"));
        stored.setBudgetTaxRate(new BigDecimal("13"));
        stored.setNetBudget(new BigDecimal("100.66371681"));
        when(config.getPlanApprovalProcessKey()).thenReturn("project_plan_approval");
        when(processes.createProcessInstance(eq(1L), any())).thenReturn("process-026");
        when(mapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);
        service.submitPlanApproval(1L, 1L, 100L, java.util.Collections.emptyMap());
        ArgumentCaptor<cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO> process =
                ArgumentCaptor.forClass(cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO.class);
        verify(processes).createProcessInstance(eq(1L), process.capture());
        assertNull(process.getValue().getVariables().get("amount"));
        assertEquals(new BigDecimal("113.75"), process.getValue().getVariables().get("budget"));
        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).updateById(saved.capture()); assertNull(saved.getValue().getAmount());
        assertEquals("processing", saved.getValue().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"expense", "material", "费用", "领料"})
    void ordinaryPlanCreationRejectsHistoricalTypes(String historicalType) {
        ProjectPlanApprovalSaveReqVO req = request();
        req.setPlanType(historicalType);

        ServiceException error = assertThrows(ServiceException.class, () -> service.createPlanApproval(1L, 1L, req));

        assertTrue(error.getMessage().contains("仅支持新增外协计划"));
        verifyNoInteractions(mapper, items, projects);
    }

    @Test
    void outsourcingPlanStoresOnlyBudgetWithoutTaxCalculation() {
        ProjectPlanApprovalSaveReqVO req = request();
        req.setPlanType("外协");
        req.setProjectId(10L);
        req.setAmount(new BigDecimal("113"));
        req.setTaxRate(new BigDecimal("13"));
        req.setBudget(new BigDecimal("106"));
        req.setBudgetTaxRate(new BigDecimal("6"));
        when(projects.selectByIdForApplicationForUpdate(10L))
                .thenReturn(new cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO());
        when(mapper.insert(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        service.createPlanApproval(1L, 1L, req);

        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).insert(saved.capture());
        assertNull(saved.getValue().getAmount());
        assertNull(saved.getValue().getTaxRate());
        assertNull(saved.getValue().getNetAmount());
        assertEquals(new BigDecimal("106"), saved.getValue().getBudget());
        assertNull(saved.getValue().getBudgetTaxRate());
        assertNull(saved.getValue().getNetBudget());
    }

    @Test
    void outsourcingDraftChangesBudgetWithoutChangingHistoricalTaxValues() {
        ProjectPlanApprovalDO stored = draft("draft", "1");
        stored.setPlanType("outsourcing");
        stored.setAmount(new BigDecimal("113.00"));
        stored.setTaxRate(new BigDecimal("13"));
        stored.setNetAmount(new BigDecimal("100.00000000"));
        stored.setBudget(new BigDecimal("106.00"));
        stored.setBudgetTaxRate(new BigDecimal("6"));
        stored.setNetBudget(new BigDecimal("100.00000000"));
        ProjectPlanApprovalSaveReqVO req = request();
        req.setPlanType("outsourcing");
        req.setProjectId(10L);
        req.setAmount(new BigDecimal("999"));
        req.setTaxRate(BigDecimal.ZERO);
        req.setBudget(new BigDecimal("149.63"));
        req.setBudgetTaxRate(BigDecimal.ZERO);
        when(projects.selectByIdForApplicationForUpdate(10L))
                .thenReturn(new cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO());
        when(mapper.updateDraft(any())).thenReturn(1);

        service.updatePlanApproval(1L, 1L, req);

        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).updateDraft(saved.capture());
        assertEquals(new BigDecimal("113.00"), saved.getValue().getAmount());
        assertEquals(new BigDecimal("13"), saved.getValue().getTaxRate());
        assertEquals(new BigDecimal("100.00000000"), saved.getValue().getNetAmount());
        assertEquals(new BigDecimal("149.63"), saved.getValue().getBudget());
        assertEquals(new BigDecimal("6"), saved.getValue().getBudgetTaxRate());
        assertEquals(new BigDecimal("100.00000000"), saved.getValue().getNetBudget());
    }

    @Test
    void purchaseStoresOnlyTheRawBudgetAndIgnoresOldClientRates() {
        ProjectPlanApprovalSaveReqVO req = request();
        req.setTaxRate(new BigDecimal("5"));
        req.setBudget(new BigDecimal("113"));
        req.setBudgetTaxRate(new BigDecimal("101.00000001"));
        when(mapper.insert(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        service.createPlanApproval(1L, 1L, req);

        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).insert(saved.capture());
        assertNull(saved.getValue().getAmount());
        assertNull(saved.getValue().getTaxRate());
        assertNull(saved.getValue().getNetAmount());
        assertEquals(new BigDecimal("113"), saved.getValue().getBudget());
        assertNull(saved.getValue().getBudgetTaxRate());
        assertNull(saved.getValue().getNetBudget());
    }

    @Test
    void purchaseDraftChangesRawBudgetAndPreservesHistoricalTaxColumns() {
        ProjectPlanApprovalDO stored = draft("draft", "1");
        stored.setBudget(new BigDecimal("113.00"));
        stored.setBudgetTaxRate(new BigDecimal("13"));
        stored.setNetBudget(new BigDecimal("100.00000000"));
        ProjectPlanApprovalSaveReqVO req = request();
        req.setBudget(new BigDecimal("149.63"));
        req.setBudgetTaxRate(BigDecimal.ZERO);
        when(mapper.updateDraft(any())).thenReturn(1);

        service.updatePlanApproval(1L, 1L, req);

        ArgumentCaptor<ProjectPlanApprovalDO> saved = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(mapper).updateDraft(saved.capture());
        assertEquals(new BigDecimal("149.63"), saved.getValue().getBudget());
        assertEquals(new BigDecimal("13"), saved.getValue().getBudgetTaxRate());
        assertEquals(new BigDecimal("100.00000000"), saved.getValue().getNetBudget());
    }
    @Test void missingPurchaseNodeRejectsBeforeProcessAndStatusWrite() {
        draft("draft", "1");
        when(config.getPlanApprovalProcessKey()).thenReturn("bound-process");
        doThrow(new IllegalStateException("采购申请发起失败：缺少采购权限节点"))
                .when(purchaseProcessGate).validateSubmit(eq(1L), any());
        assertThrows(IllegalStateException.class, () -> service.submitPlanApproval(1L, 1L, 100L, java.util.Collections.emptyMap()));
        verifyNoInteractions(processes); verify(mapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }
    @Test void submitRejectsStoredApplicationAmountBeforeStartingProcess() {
        ProjectPlanApprovalDO plan = draft("draft", "1"); plan.setAmount(BigDecimal.ZERO);
        assertThrows(ServiceException.class, () -> service.submitPlanApproval(1L, 1L, 100L, java.util.Collections.emptyMap()));
        verifyNoInteractions(processes); verify(mapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }
    @ParameterizedTest @ValueSource(strings = {"processing", "approved", "rejected", "withdrawn"})
    void wholeDocumentUpdateCannotPriceNonDraft(String status) {
        draft(status, "1");
        assertThrows(ServiceException.class, () -> service.updatePlanApproval(1L, 1L, request()));
        verify(mapper, never()).updateDraft(any()); verifyNoInteractions(items);
    }
    @Test void anotherApplicantCannotEditDraft() {
        draft("draft", "2");
        assertThrows(ServiceException.class, () -> service.updatePlanApproval(1L, 1L, request()));
        verify(mapper, never()).updateDraft(any()); verifyNoInteractions(items);
    }
    @Test void unpricedApprovalCannotBecomeApproved() {
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().id(100L).planType("purchase").status("processing").processInstanceId("process-026").build();
        when(mapper.selectByProcessInstanceIdForUpdate("process-026")).thenReturn(plan);
        ServiceException error = assertThrows(ServiceException.class, () -> service.approvePlanApproval("process-026", 1L, "通过"));
        assertTrue(error.getMessage().contains("采购审批") && error.getMessage().contains("定价"));
        verify(mapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    private ProjectPlanApprovalDO draft(String status, String creator) {
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().id(100L).planType("purchase").status(status).build();
        plan.setCreator(creator); when(mapper.selectByIdForUpdate(100L)).thenReturn(plan); return plan;
    }
    private ProjectPlanApprovalSaveReqVO request() {
        ProjectPlanApprovalSaveReqVO req = new ProjectPlanApprovalSaveReqVO(); req.setId(100L); req.setPlanNo("采购申请禁价测试"); req.setPlanType("purchase"); return req;
    }
}
