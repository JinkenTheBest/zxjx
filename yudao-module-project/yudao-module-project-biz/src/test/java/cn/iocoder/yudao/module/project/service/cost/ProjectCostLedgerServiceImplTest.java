package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_LEDGER_SOURCE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectCostLedgerServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostLedgerServiceImpl projectCostLedgerService;

    @Mock
    private ProjectCostLedgerMapper projectCostLedgerMapper;

    @Mock private cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projectBaseMapper;

    @org.junit.jupiter.api.AfterEach void clearTenant() { cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); }

    @org.junit.jupiter.api.BeforeEach void existingProject() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        org.mockito.Mockito.lenient().when(projectBaseMapper.selectByIdForUpdate(20L)).thenReturn(
                cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder().id(20L).build());
    }

    @Test void projectMustBeAccessibleBeforeLegacyCostWriteIncludingNullProject() {
        org.mockito.Mockito.when(projectBaseMapper.selectByIdForUpdate(20L)).thenReturn(null);
        assertServiceException(() -> projectCostLedgerService.createFromCostApply(ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).approvalStatus("confirmed").build()),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);
        cn.iocoder.yudao.framework.common.exception.ServiceException failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectCostLedgerService.createForNewlyApprovedMaterialRequisition(ProjectMaterialRequisitionDO.builder().id(30L).approvalStatus("confirmed").build(),
                        new BigDecimal("0.00"), LocalDate.of(2026, 7, 5), 30L));
        assertEquals("领料审批失败：来源单据、项目归属、状态或实际出库日期无效", failure.getMessage());
        verify(projectCostLedgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testCreateFromCostApply_success() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).costType("expense").amount(new BigDecimal("128.50"))
                .occurDate(LocalDate.of(2026, 7, 1)).description("repair freight")
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build();
        doAnswer(invocation -> {
            ProjectCostLedgerDO ledger = invocation.getArgument(0);
            ledger.setId(100L);
            return 1;
        }).when(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));

        Long ledgerId = projectCostLedgerService.createFromCostApply(costApply);

        assertEquals(100L, ledgerId);
        ArgumentCaptor<ProjectCostLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(projectCostLedgerMapper).insert(ledgerCaptor.capture());
        ProjectCostLedgerDO ledger = ledgerCaptor.getValue();
        assertEquals(ProjectBizTypeConstants.COST_APPLY, ledger.getSourceType());
        assertEquals(10L, ledger.getSourceId());
        assertEquals(20L, ledger.getProjectId());
        assertEquals("expense", ledger.getCostType());
        assertBigDecimal("128.50", ledger.getAmount());
        assertEquals(LocalDate.of(2026, 7, 1), ledger.getOccurDate());
        assertEquals("repair freight", ledger.getRemark());
    }

    @ParameterizedTest
    @ValueSource(strings = {"88.49557522", "0.00000000"})
    void testCreateFromCostApply_prefersNonNullEffectiveAmount(String netAmount) {
        ProjectCostApplyDO request = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).costType("expense").amount(new BigDecimal("100.00"))
                .taxRate(new BigDecimal("13")).netAmount(new BigDecimal(netAmount))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build();
        doAnswer(invocation -> {
            ProjectCostLedgerDO ledger = invocation.getArgument(0);
            ledger.setId(100L);
            return 1;
        }).when(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));

        assertEquals(100L, projectCostLedgerService.createFromCostApply(request));

        ArgumentCaptor<ProjectCostLedgerDO> captor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(projectCostLedgerMapper).insert(captor.capture());
        assertBigDecimal(netAmount, captor.getValue().getAmount());
        assertBigDecimal("100.00", request.getAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateFromCostApply_nonSingleInsertFailsLoudly(int actualRows) {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
        when(projectCostLedgerMapper.insert(any(ProjectCostLedgerDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostLedgerService.createFromCostApply(costApply),
                "createFromCostApply.insert", actualRows);
    }

    @Test
    void testCreateFromCostApply_idempotent() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();
        when(projectCostLedgerMapper.selectBySource(eq(ProjectBizTypeConstants.COST_APPLY), eq(10L)))
                .thenReturn(ProjectCostLedgerDO.builder().id(101L).build());

        Long ledgerId = projectCostLedgerService.createFromCostApply(costApply);

        assertEquals(101L, ledgerId);
        verify(projectCostLedgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testCreateFromCostApply_sourceUniqueConflictConvergesToExistingLedger() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).costType("expense").amount(new BigDecimal("128.50"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build();
        ProjectCostLedgerDO existing = ProjectCostLedgerDO.builder().id(102L)
                .projectId(20L).sourceType(ProjectBizTypeConstants.COST_APPLY).sourceId(10L)
                .costType("expense").amount(new BigDecimal("128.50"))
                .occurDate(LocalDate.of(2026, 7, 1)).build();
        when(projectCostLedgerMapper.selectBySource(eq(ProjectBizTypeConstants.COST_APPLY), eq(10L)))
                .thenReturn(null, existing);
        doThrow(new DuplicateKeyException("uk_cost_ledger_source"))
                .when(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));

        Long ledgerId = projectCostLedgerService.createFromCostApply(costApply);

        assertEquals(102L, ledgerId);
        verify(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testCreateFromCostApply_statusInvalid() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();

        assertServiceException(() -> projectCostLedgerService.createFromCostApply(costApply),
                COST_LEDGER_SOURCE_STATUS_INVALID);
    }

    @Test
    void testCreateFromCostApply_approvedStatusInvalid() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(20L).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();

        assertServiceException(() -> projectCostLedgerService.createFromCostApply(costApply),
                COST_LEDGER_SOURCE_STATUS_INVALID);
    }

    @Test
    void testCreateFromMaterialRequisition_success() {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L).projectId(20L).approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build();
        requisition.setCreateTime(LocalDateTime.of(2026, 7, 2, 9, 30));
        doAnswer(invocation -> {
            ProjectCostLedgerDO ledger = invocation.getArgument(0);
            ledger.setId(102L);
            when(projectCostLedgerMapper.lockMaterialRequisitionById(1L,102L)).thenReturn(ledger);
            return 1;
        }).when(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));

        Long ledgerId = projectCostLedgerService.createForNewlyApprovedMaterialRequisition(requisition,
                new BigDecimal("12.50"), LocalDate.of(2026, 7, 5), 30L);

        assertEquals(102L, ledgerId);
        ArgumentCaptor<ProjectCostLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(projectCostLedgerMapper).insert(ledgerCaptor.capture());
        ProjectCostLedgerDO ledger = ledgerCaptor.getValue();
        assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION, ledger.getSourceType());
        assertEquals(30L, ledger.getSourceId());
        assertEquals(20L, ledger.getProjectId());
        assertEquals("material", ledger.getCostType());
        assertBigDecimal("12.50", ledger.getAmount());
        assertEquals(LocalDate.of(2026, 7, 5), ledger.getOccurDate());
        assertEquals(30L, ledger.getSourceDocumentId());
        assertEquals("30", ledger.getCreator());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateFromMaterialRequisition_nonSingleInsertFailsLoudly(int actualRows) {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L).projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
        when(projectCostLedgerMapper.insert(any(ProjectCostLedgerDO.class))).thenReturn(actualRows);

        cn.iocoder.yudao.framework.common.exception.ServiceException failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectCostLedgerService.createForNewlyApprovedMaterialRequisition(requisition, new BigDecimal("0.00"), LocalDate.of(2026, 7, 5), 30L));
        assertEquals("领料审批失败：项目材料成本写入未完成", failure.getMessage());
    }

    @Test
    void testCreateFromMaterialRequisition_approvedStatusInvalid() {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L).projectId(20L).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();

        cn.iocoder.yudao.framework.common.exception.ServiceException failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectCostLedgerService.createForNewlyApprovedMaterialRequisition(requisition, new BigDecimal("6.00"), LocalDate.of(2026, 7, 5), 30L));
        assertEquals("领料审批失败：来源单据、项目归属、状态或实际出库日期无效", failure.getMessage());
    }

    @Test
    void testCreateFromRework_success() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(40L)
                .projectId(20L)
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                .costAmount(new BigDecimal("88.50"))
                .reason("尺寸返修")
                .build();
        rework.setFinishTime(LocalDateTime.of(2026, 7, 9, 10, 30));
        rework.setFeeDate(LocalDate.now().plusDays(3));
        doAnswer(invocation -> {
            ProjectCostLedgerDO ledger = invocation.getArgument(0);
            ledger.setId(103L);
            return 1;
        }).when(projectCostLedgerMapper).insert(any(ProjectCostLedgerDO.class));

        Long ledgerId = projectCostLedgerService.createFromRework(rework);

        assertEquals(103L, ledgerId);
        ArgumentCaptor<ProjectCostLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(projectCostLedgerMapper).insert(ledgerCaptor.capture());
        ProjectCostLedgerDO ledger = ledgerCaptor.getValue();
        assertEquals(ProjectBizTypeConstants.REWORK_RECORD, ledger.getSourceType());
        assertEquals(40L, ledger.getSourceId());
        assertEquals(20L, ledger.getProjectId());
        assertEquals("labor", ledger.getCostType());
        assertBigDecimal("88.50", ledger.getAmount());
        assertEquals(LocalDate.now().plusDays(3), ledger.getOccurDate());
        assertEquals("尺寸返修", ledger.getRemark());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateFromRework_nonSingleInsertFailsLoudly(int actualRows) {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(40L)
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                .build();
        when(projectCostLedgerMapper.insert(any(ProjectCostLedgerDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostLedgerService.createFromRework(rework),
                "createFromRework.insert", actualRows);
    }

    @Test
    void testCreateFromRework_idempotent() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(40L)
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                .build();
        when(projectCostLedgerMapper.selectBySource(eq(ProjectBizTypeConstants.REWORK_RECORD), eq(40L)))
                .thenReturn(ProjectCostLedgerDO.builder().id(104L).build());

        Long ledgerId = projectCostLedgerService.createFromRework(rework);

        assertEquals(104L, ledgerId);
        verify(projectCostLedgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testCreateFromRework_statusInvalid() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(40L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();

        assertServiceException(() -> projectCostLedgerService.createFromRework(rework),
                COST_LEDGER_SOURCE_STATUS_INVALID);
    }

    @Test
    void testGetCostLedgerPage_delegatesMapper() {
        ProjectCostLedgerPageReqVO pageReqVO = new ProjectCostLedgerPageReqVO();
        PageResult<ProjectCostLedgerDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectCostLedgerDO.builder().id(100L).build()), 1L);
        when(projectCostLedgerMapper.selectPage(eq(pageReqVO), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(pageResult);

        PageResult<ProjectCostLedgerDO> result = projectCostLedgerService.getCostLedgerPage(pageReqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectCostLedgerMapper).selectPage(eq(pageReqVO), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void assertPersistenceFailure(Executable executable, String operation, int actualRows) {
        IllegalStateException error = assertThrows(IllegalStateException.class, executable);
        assertEquals("Persistence write failed: operation=" + operation + ", actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
    }

}
