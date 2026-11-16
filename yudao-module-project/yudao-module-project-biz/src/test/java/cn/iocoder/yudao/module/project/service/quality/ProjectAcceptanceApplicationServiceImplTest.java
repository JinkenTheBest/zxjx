package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAcceptanceApplicationServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAcceptanceApplicationServiceImpl service;

    @Mock
    private ProjectAcceptanceApplicationMapper applicationMapper;
    @Mock
    private ProjectAcceptanceService acceptanceService;
    @Mock
    private ProjectReworkService reworkService;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private ProjectOperationLogService operationLogService;

    @Mock private cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projectMapper;
    @Mock private ProjectAcceptanceApplicationCapacityService capacityService;
    @Mock private ProjectRepairInitialSubmissionService repairInitialSubmissionService;

    @org.junit.jupiter.api.BeforeEach
    void currentProjectAndApplicationSnapshot() {
        org.mockito.Mockito.lenient().when(projectMapper.selectByIdForApplicationForUpdate(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder()
                        .id(100L).projectType("REPAIR").productQty(new BigDecimal("100")).build());
        org.mockito.Mockito.lenient().when(applicationMapper.selectById(org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(call -> applicationMapper.selectByIdForUpdate(call.getArgument(0)));
    }

    @Test
    void createApplicationStoresOnlyApplicationFieldsAndDoesNotRegisterResult() {
        when(applicationMapper.selectByRequestIdForUpdate(eq(30L), eq("request-1"))).thenReturn(null);
        when(acceptanceService.isAcceptanceEntryEligible(eq(100L))).thenReturn(true);
        doAnswer(invocation -> {
            ProjectAcceptanceApplicationDO application = invocation.getArgument(0);
            application.setId(300L);
            return 1;
        }).when(applicationMapper).insert(any(ProjectAcceptanceApplicationDO.class));

        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L);
        request.setRequestId("request-1");
        request.setBatchQty(new BigDecimal("10.0000"));
        request.setAttachmentUrls(Collections.singletonList("/project/attachment/1"));
        request.setRemark("待验收");

        assertEquals(300L, service.createApplication(30L, request));

        ArgumentCaptor<ProjectAcceptanceApplicationDO> captor =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationDO.class);
        verify(applicationMapper).insert(captor.capture());
        ProjectAcceptanceApplicationDO application = captor.getValue();
        assertEquals(100L, application.getProjectId());
        assertNull(application.getProcessTaskId());
        assertEquals(30L, application.getApplicantUserId());
        assertEquals(1, application.getRoundNo());
        assertEquals(ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus(), application.getStatus());
        assertNotNull(application.getApplyTime());
        verify(operationLogService).createOperationLog(any());
        verify(acceptanceService, never()).createAcceptance(any(), any());
        verifyNoInteractions(reworkService, reworkRecordMapper);
    }

    @Test
    void duplicateRequestIdReturnsOriginalApplicationWithoutWrites() {
        when(applicationMapper.selectByRequestIdForUpdate(eq(30L), eq("request-1")))
                .thenReturn(application(300L, ProjectAcceptanceApplicationStatusEnum.DRAFT.getStatus()));

        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L);
        request.setRequestId(" request-1 ");
        request.setBatchQty(new BigDecimal("10.0000"));

        assertEquals(300L, service.createApplication(30L, request));
        verify(applicationMapper, never()).insert((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(acceptanceService, reworkService, reworkRecordMapper,
                operationLogService);
    }

    @Test
    void ineligibleProjectDoesNotCreateApplication() {
        when(applicationMapper.selectByRequestIdForUpdate(eq(30L), eq("request-2"))).thenReturn(null);
        when(acceptanceService.isAcceptanceEntryEligible(eq(100L))).thenReturn(false);

        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L);
        request.setRequestId("request-2");
        request.setBatchQty(BigDecimal.ONE);

        assertThrows(RuntimeException.class, () -> service.createApplication(30L, request));
        verify(applicationMapper, never()).insert((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(reworkService, reworkRecordMapper, operationLogService);
    }

    @Test
    void submitApplicationMovesDraftToSubmittedAndIsIdempotencyGuardedByRowLock() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.DRAFT.getStatus());
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(applicationMapper.updateById(any(ProjectAcceptanceApplicationDO.class))).thenReturn(1);

        service.submitApplication(30L, 300L);

        ArgumentCaptor<ProjectAcceptanceApplicationDO> captor =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationDO.class);
        verify(applicationMapper).updateById(captor.capture());
        assertEquals(ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus(),
                captor.getValue().getStatus());
        verify(operationLogService).createOperationLog(any());
    }

    @Test
    void processQualifiedApplicationCreatesResultThenWaitsForInbound() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus());
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(acceptanceService.createAcceptance(eq(40L), any())).thenReturn(500L);
        when(applicationMapper.updateById(any(ProjectAcceptanceApplicationDO.class))).thenReturn(1);

        ProjectAcceptanceApplicationProcessReqVO request = processRequest(300L,
                new BigDecimal("10.0000"), new BigDecimal("10.0000"), BigDecimal.ZERO);
        service.processApplication(40L, request);

        ArgumentCaptor<ProjectAcceptanceApplicationDO> captor =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationDO.class);
        verify(applicationMapper).updateById(captor.capture());
        assertEquals(ProjectAcceptanceApplicationStatusEnum.WAIT_INBOUND.getStatus(),
                captor.getValue().getStatus());
        assertEquals(500L, captor.getValue().getAcceptanceRecordId());
        assertEquals("qualified", captor.getValue().getResult());
        verify(operationLogService).createOperationLog(any());
    }

    @Test
    void processUnqualifiedApplicationAssociatesReworkAndKeepsProblemAndFullRework() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.PROCESSING.getStatus());
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(acceptanceService.createAcceptance(eq(40L), any())).thenReturn(501L);
        when(reworkRecordMapper.selectByAcceptanceId(eq(501L)))
                .thenReturn(ProjectReworkRecordDO.builder().id(600L).acceptanceId(501L).build());
        when(applicationMapper.updateById(any(ProjectAcceptanceApplicationDO.class))).thenReturn(1);

        ProjectAcceptanceApplicationProcessReqVO request = processRequest(300L,
                new BigDecimal("10.0000"), BigDecimal.ZERO, new BigDecimal("10.0000"));
        request.setProblemDesc("尺寸不合格");
        request.setReworkRequirement("重新加工后复验");
        request.setFullRework(true);
        service.processApplication(40L, request);

        ArgumentCaptor<ProjectAcceptanceApplicationDO> captor =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationDO.class);
        verify(applicationMapper).updateById(captor.capture());
        assertEquals(ProjectAcceptanceApplicationStatusEnum.REWORK_PENDING.getStatus(),
                captor.getValue().getStatus());
        assertEquals(600L, captor.getValue().getReworkId());
        assertEquals("尺寸不合格", captor.getValue().getProblemDesc());
        assertEquals(true, captor.getValue().getFullRework());
    }

    @Test
    void processWholeOrderReworkCanonicalizesQuantitiesBeforeCreatingAcceptance() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus());
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(acceptanceService.createAcceptance(eq(40L), any())).thenReturn(501L);
        when(reworkRecordMapper.selectByAcceptanceId(eq(501L)))
                .thenReturn(ProjectReworkRecordDO.builder().id(600L).acceptanceId(501L).build());
        when(applicationMapper.updateById(any(ProjectAcceptanceApplicationDO.class))).thenReturn(1);

        ProjectAcceptanceApplicationProcessReqVO request = processRequest(300L,
                new BigDecimal("10.0000"), new BigDecimal("8.0000"), new BigDecimal("2.0000"));
        request.setProblemDesc("整单需要重做");
        request.setReworkRequirement("整单返修后复验");
        request.setFullRework(true);

        service.processApplication(40L, request);

        ArgumentCaptor<ProjectAcceptanceSaveReqVO> acceptanceCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceSaveReqVO.class);
        verify(acceptanceService).createAcceptance(eq(40L), acceptanceCaptor.capture());
        assertEquals(BigDecimal.ZERO, acceptanceCaptor.getValue().getQualifiedQty());
        assertEquals(new BigDecimal("10.0000"), acceptanceCaptor.getValue().getUnqualifiedQty());

        ArgumentCaptor<ProjectAcceptanceApplicationDO> applicationCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationDO.class);
        verify(applicationMapper).updateById(applicationCaptor.capture());
        assertEquals(BigDecimal.ZERO, applicationCaptor.getValue().getQualifiedQty());
        assertEquals(new BigDecimal("10.0000"), applicationCaptor.getValue().getUnqualifiedQty());
        assertEquals("unqualified", applicationCaptor.getValue().getResult());
        assertEquals(ProjectAcceptanceApplicationStatusEnum.REWORK_PENDING.getStatus(),
                applicationCaptor.getValue().getStatus());
    }

    @Test
    void processFailureDoesNotUpdateApplicationOrWriteSuccessLog() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus());
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(acceptanceService.createAcceptance(eq(40L), any()))
                .thenThrow(new IllegalStateException("acceptance failed"));

        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.processApplication(40L, processRequest(300L,
                        new BigDecimal("10.0000"), new BigDecimal("10.0000"), BigDecimal.ZERO)));

        verify(applicationMapper, never()).updateById((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(operationLogService, reworkRecordMapper);
    }

    @Test
    void invalidApplicationStateHasNoBusinessSideEffects() {
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application(300L,
                ProjectAcceptanceApplicationStatusEnum.WAIT_INBOUND.getStatus()));

        assertThrows(RuntimeException.class, () -> service.submitApplication(30L, 300L));
        verify(applicationMapper, never()).updateById((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(operationLogService, acceptanceService, reworkService, reworkRecordMapper);
    }

    @Test
    void invalidProcessQuantitiesHaveNoResultOrApplicationWrites() {
        ProjectAcceptanceApplicationProcessReqVO request = processRequest(300L,
                new BigDecimal("10.0000"), new BigDecimal("9.0000"), BigDecimal.ZERO);

        assertThrows(RuntimeException.class, () -> service.processApplication(40L, request));
        verify(applicationMapper, never()).updateById((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(acceptanceService, reworkService, reworkRecordMapper, operationLogService);
    }

    @Test
    void blankRequestIdIsRejectedWithoutWrites() {
        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L); request.setBatchQty(BigDecimal.ONE); request.setRequestId("   ");
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.createApplication(30L, request));
        verify(applicationMapper, never()).insert(any(ProjectAcceptanceApplicationDO.class));
    }

    @Test
    void reinspectionUsesOutstandingReworkWhenInitialCapacityIsZero() {
        when(acceptanceService.isReinspectionEntryEligible(eq(100L), eq(600L), eq(500L)))
                .thenReturn(true);
        when(reworkService.validateReinspectionSource(eq(600L), eq(100L), eq(500L)))
                .thenReturn(ProjectReworkRecordDO.builder().id(600L).acceptanceId(500L).roundNo(1).build());
        doAnswer(invocation -> {
            ProjectAcceptanceApplicationDO application = invocation.getArgument(0);
            application.setId(302L);
            return 1;
        }).when(applicationMapper).insert(any(ProjectAcceptanceApplicationDO.class));

        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L);
        when(acceptanceService.validateAcceptanceRecord(500L)).thenReturn(
                cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO.builder().unqualifiedQty(BigDecimal.ONE).build());
        request.setRequestId("reinspection-1");
        request.setSourceAcceptanceId(500L);
        request.setReworkId(600L);
        request.setBatchQty(BigDecimal.ONE);

        assertEquals(302L, service.createApplication(30L, request));
        verify(acceptanceService, never()).isAcceptanceEntryEligible(any());
    }

    @Test
    void activeReinspectionPreventsAnotherApplicationForTheSameRound() {
        when(acceptanceService.isReinspectionEntryEligible(100L, 600L, 500L)).thenReturn(true);
        when(reworkService.validateReinspectionSource(600L, 100L, 500L)).thenReturn(
                ProjectReworkRecordDO.builder().id(600L).acceptanceId(500L).roundNo(1).build());
        when(applicationMapper.existsPendingReinspectionForUpdate(100L, 600L, 500L)).thenReturn(true);
        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(100L);
        request.setRequestId("second-reinspection");
        request.setSourceAcceptanceId(500L);
        request.setReworkId(600L);
        request.setBatchQty(BigDecimal.ONE);

        RuntimeException failure = assertThrows(RuntimeException.class, () -> service.createApplication(30L, request));
        assertTrue(failure.getMessage().contains("该返工已有待检验或处理中的复验申请"));
        verify(applicationMapper, never()).insert(any(ProjectAcceptanceApplicationDO.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void processingCannotChangeSubmittedBatchQuantity() {
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application(300L,
                ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus()));

        assertThrows(RuntimeException.class, () -> service.processApplication(40L,
                processRequest(300L, new BigDecimal("9.0000"), new BigDecimal("9.0000"), BigDecimal.ZERO)));

        verify(acceptanceService, never()).createAcceptance(any(), any());
        verify(applicationMapper, never()).updateById((ProjectAcceptanceApplicationDO) any());
        verifyNoInteractions(operationLogService, reworkRecordMapper);
    }

    @Test
    void processOperationLogAfterSnapshotKeepsFullDefensiveApplicationHistory() {
        ProjectAcceptanceApplicationDO application = application(300L,
                ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus());
        application.setAttachmentUrls(new java.util.ArrayList<>(Collections.singletonList("/a/1")));
        application.setCustomData(new java.util.LinkedHashMap<>(Collections.singletonMap("source", "apply")));
        when(applicationMapper.selectByIdForUpdate(eq(300L))).thenReturn(application);
        when(acceptanceService.createAcceptance(eq(40L), any())).thenReturn(500L);
        when(applicationMapper.updateById(any(ProjectAcceptanceApplicationDO.class))).thenReturn(1);

        ProjectAcceptanceApplicationProcessReqVO request = processRequest(300L,
                new BigDecimal("10.0000"), new BigDecimal("10.0000"), BigDecimal.ZERO);
        request.setProblemDesc("尺寸复核通过");
        request.setFullRework(false);
        request.setAttachmentUrls(new java.util.ArrayList<>(Collections.singletonList("/a/2")));
        request.setCustomData(new java.util.LinkedHashMap<>(Collections.singletonMap("source", "process")));
        request.setRemark("处理备注");

        service.processApplication(40L, request);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(captor.capture());
        ProjectOperationLogCreateReqDTO log = captor.getValue();
        assertEquals("acceptance_application_process", log.getActionType());
        assertEquals("处理验收申请", log.getActionName());
        assertEquals("尺寸复核通过", log.getReason());
        assertEquals("/a/2", ((java.util.List<?>) log.getAfterSnapshot().get("attachmentUrls")).get(0));
        assertEquals("process", ((java.util.Map<?, ?>) log.getAfterSnapshot().get("customData")).get("source"));
        assertEquals(40L, log.getAfterSnapshot().get("inspectorUserId"));
        assertNotNull(log.getAfterSnapshot().get("inspectTime"));
        assertEquals("qualified", log.getAfterSnapshot().get("result"));
        assertEquals(new BigDecimal("10.0000"), log.getAfterSnapshot().get("batchQty"));
        assertEquals(new BigDecimal("10.0000"), log.getAfterSnapshot().get("qualifiedQty"));
        assertEquals(BigDecimal.ZERO, log.getAfterSnapshot().get("unqualifiedQty"));
        assertEquals("尺寸复核通过", log.getAfterSnapshot().get("problemDesc"));
        assertEquals(false, log.getAfterSnapshot().get("fullRework"));
        assertEquals(500L, log.getAfterSnapshot().get("acceptanceRecordId"));
        assertTrue(log.getAfterSnapshot().containsKey("reworkId"));

        request.getAttachmentUrls().set(0, "/mutated");
        request.getCustomData().put("source", "mutated");
        assertEquals("/a/2", ((java.util.List<?>) log.getAfterSnapshot().get("attachmentUrls")).get(0));
        assertEquals("process", ((java.util.Map<?, ?>) log.getAfterSnapshot().get("customData")).get("source"));
    }

    private ProjectAcceptanceApplicationDO application(Long id, String status) {
        return ProjectAcceptanceApplicationDO.builder()
                .id(id).acceptanceNo("YS-APPLICATION-001").projectId(100L).processTaskId(200L)
                .acceptanceType("initial").applicantUserId(30L).status(status).roundNo(1).batchQty(new BigDecimal("10.0000"))
                .build();
    }

    private ProjectAcceptanceApplicationProcessReqVO processRequest(Long id, BigDecimal batchQty,
            BigDecimal qualifiedQty, BigDecimal unqualifiedQty) {
        ProjectAcceptanceApplicationProcessReqVO request = new ProjectAcceptanceApplicationProcessReqVO();
        request.setId(id);
        request.setBatchQty(batchQty);
        request.setQualifiedQty(qualifiedQty);
        request.setUnqualifiedQty(unqualifiedQty);
        return request;
    }

}
