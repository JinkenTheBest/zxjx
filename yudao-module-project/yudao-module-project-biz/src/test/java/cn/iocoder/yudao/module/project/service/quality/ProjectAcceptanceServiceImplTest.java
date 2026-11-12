package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;

import java.math.BigDecimal;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_FINAL_PROCESS_NOT_READY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_REINSPECTION_SOURCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectAcceptanceServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAcceptanceServiceImpl projectAcceptanceService;

    @Mock
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectAcceptanceCapacityQueryService projectAcceptanceCapacityQueryService;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectLifecycleService projectLifecycleService;
    @Mock
    private ProjectReworkService projectReworkService;
    @Mock
    private ProjectAcceptanceProgressService projectAcceptanceProgressService;
    @Mock
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @ParameterizedTest
    @ValueSource(strings = {"producing", "pending_acceptance"})
    void repairInitialEligibilityDoesNotRequireProcess(String status) {
        ProjectBaseDO project = acceptableProject();
        project.setProjectType("REPAIR");
        project.setStatus(status);
        when(projectBaseMapper.selectByIdForApplication(10L)).thenReturn(project);
        when(projectAcceptanceCapacityQueryService.getAcceptanceCapacity(10L))
                .thenReturn(capacity(10L, "pending", "100"));
        assertTrue(projectAcceptanceService.isAcceptanceEntryEligible(10L));
        verifyNoInteractions(projectProcessTaskMapper);
    }

    @Test
    void repairAcceptanceCreatesUnlinkedRecordAndReworkWithoutProcess() {
        ProjectBaseDO project = stubAcceptableProject();
        project.setProjectType("REPAIR");
        project.setStatus(ProjectMainStatusEnum.PRODUCING.getStatus());
        ProjectAcceptanceSaveReqVO req = batchReq("10", "7", "3");
        when(projectAcceptanceRecordMapper.insert(any(ProjectAcceptanceRecordDO.class))).thenReturn(1);
        projectAcceptanceService.createAcceptance(30L, req);
        ArgumentCaptor<ProjectAcceptanceRecordDO> record = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(record.capture());
        assertNull(record.getValue().getProcessTaskId());
        assertEquals(ProjectAcceptanceResultEnum.MIXED.getResult(), record.getValue().getResult());
        verify(projectReworkService).createFromAcceptance(record.getValue(), req);
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> transition =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        InOrder lifecycleOrder = inOrder(projectLifecycleService, projectFulfillmentProgressService);
        lifecycleOrder.verify(projectLifecycleService).transition(transition.capture());
        assertEquals(10L, transition.getValue().getProjectId());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), transition.getValue().getTargetStatus());
        assertEquals(30L, transition.getValue().getOperatorUserId());
        lifecycleOrder.verify(projectFulfillmentProgressService).reconcileAfterAcceptance(10L, 30L);
        verifyNoInteractions(projectProcessTaskMapper);
    }

    @Test
    void repairReinspectionEligibilityStillChecksSourceWithoutProcess() {
        ProjectBaseDO project = acceptableProject();
        project.setProjectType("REPAIR");
        when(projectBaseMapper.selectByIdForApplication(10L)).thenReturn(project);
        when(projectAcceptanceRecordMapper.selectById(100L)).thenReturn(initialUnqualified(100L, "10"));
        assertTrue(projectAcceptanceService.isReinspectionEntryEligible(10L, 200L, 100L));
        verify(projectReworkService).validateReinspectionSource(200L, 10L, 100L);
        verifyNoInteractions(projectProcessTaskMapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"opened", "reworking", "completed", "cancelled", "voided"})
    void repairIneligibleStatusesDoNotBypassLifecycle(String status) {
        ProjectBaseDO project = acceptableProject();
        project.setProjectType("REPAIR"); project.setStatus(status);
        when(projectBaseMapper.selectByIdForApplication(10L)).thenReturn(project);
        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));
        verifyNoInteractions(projectProcessTaskMapper, projectAcceptanceCapacityQueryService);
    }

    @Test
    void repairReinspectionCreatesRecordWithSourceAndNoProcess() {
        ProjectBaseDO project = stubAcceptableProject();
        project.setProjectType("REPAIR");
        ProjectAcceptanceSaveReqVO req = reinspectionReq("10", "10", "0", 100L, 200L);
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        when(projectReworkService.validateReinspectionSource(200L, 10L, 100L)).thenReturn(rework);
        when(projectAcceptanceRecordMapper.selectById(100L)).thenReturn(initialUnqualified(100L, "10"));
        when(projectAcceptanceRecordMapper.insert(any(ProjectAcceptanceRecordDO.class))).thenReturn(1);
        projectAcceptanceService.createAcceptance(30L, req);
        ArgumentCaptor<ProjectAcceptanceRecordDO> record = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(record.capture());
        assertNull(record.getValue().getProcessTaskId());
        assertEquals(100L, record.getValue().getSourceAcceptanceId());
        assertEquals(200L, record.getValue().getReworkId());
        verify(projectReworkService).completeReinspection(rework, record.getValue(), BigDecimal.ZERO, req);
        verifyNoInteractions(projectProcessTaskMapper);
    }

    @Test
    void testIsAcceptanceEntryEligible_finalFinishedTaskWithCapacityReturnsTrueWithoutWrites() {
        ProjectProcessTaskDO finalTask = finishedTask(30L, 10L);
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(finalTask);
        when(projectAcceptanceCapacityQueryService.getAcceptanceCapacity(eq(10L)))
                .thenReturn(capacity(10L, ProjectAcceptanceProgressEnum.PENDING.getProgress(), "60.0000"));

        assertTrue(projectAcceptanceService.isAcceptanceEntryEligible(10L));

        verify(projectProcessTaskMapper, never()).selectByIdAndOwnerUserId(any(), any());
        verify(projectBaseMapper).selectByIdForApplication(eq(10L));
        verify(projectProcessTaskMapper).selectFinalTaskByProjectIdForShareNowait(eq(10L));
        verify(projectAcceptanceCapacityQueryService).getAcceptanceCapacity(eq(10L));
        verifyNoInteractions(projectAcceptanceRecordMapper, projectCustomIndexService, projectReworkService,
                projectAcceptanceProgressService, projectFulfillmentProgressService, projectOperationLogService);
    }

    @Test
    void testIsAcceptanceEntryEligible_partialAcceptanceProgressWithCapacityReturnsTrue() {
        ProjectProcessTaskDO finalTask = finishedTask(30L, 10L);
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L)
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.PARTIAL.getProgress()).build());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(finalTask);
        when(projectAcceptanceCapacityQueryService.getAcceptanceCapacity(eq(10L)))
                .thenReturn(capacity(10L, ProjectAcceptanceProgressEnum.PARTIAL.getProgress(), "20.0000"));

        assertTrue(projectAcceptanceService.isAcceptanceEntryEligible(10L));
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_unfinishedFinalTaskReturnsFalse() {
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L)))
                .thenReturn(ProjectProcessTaskDO.builder().id(30L).projectId(10L)
                        .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());

        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));
        verify(projectAcceptanceCapacityQueryService, never()).getAcceptanceCapacity(any());
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_hiddenOrDeletedProjectReturnsFalseWithoutFinalLookup() {
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(null);

        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));

        verify(projectProcessTaskMapper, never()).selectFinalTaskByProjectIdForShareNowait(any());
        verifyNoInteractions(projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_projectStatusOrCompletedProgressReturnsFalse() {
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.PENDING.getProgress()).build());

        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));

        verify(projectProcessTaskMapper, never()).selectFinalTaskByProjectIdForShareNowait(any());
        verifyNoInteractions(projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_completedAcceptanceProgressReturnsFalse() {
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L)
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.COMPLETED.getProgress()).build());

        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));

        verify(projectProcessTaskMapper, never()).selectFinalTaskByProjectIdForShareNowait(any());
        verifyNoInteractions(projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_zeroCapacityReturnsFalse() {
        ProjectProcessTaskDO finalTask = finishedTask(30L, 10L);
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(finalTask);
        when(projectAcceptanceCapacityQueryService.getAcceptanceCapacity(eq(10L)))
                .thenReturn(capacity(10L, ProjectAcceptanceProgressEnum.PENDING.getProgress(), "0.0000"));

        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(10L));
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsReinspectionEntryEligibleUsesOutstandingReworkWhenInitialCapacityIsZero() {
        ProjectProcessTaskDO finalTask = finishedTask(30L, 10L);
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(finalTask);
        when(projectReworkService.validateReinspectionSource(eq(600L), eq(10L), eq(500L)))
                .thenReturn(ProjectReworkRecordDO.builder().id(600L)
                        .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus()).build());
        when(projectAcceptanceRecordMapper.selectById(eq(500L)))
                .thenReturn(ProjectAcceptanceRecordDO.builder().id(500L).projectId(10L)
                        .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                        .unqualifiedQty(new BigDecimal("10.0000")).build());

        assertTrue(projectAcceptanceService.isReinspectionEntryEligible(10L, 600L, 500L));

        verify(projectAcceptanceCapacityQueryService, never()).getAcceptanceCapacity(any());
        verifyNoInteractions(projectCustomIndexService, projectAcceptanceProgressService,
                projectFulfillmentProgressService, projectOperationLogService);
    }

    @Test
    void testIsAcceptanceEntryEligible_nullArgumentsReturnFalseWithoutQueries() {
        assertFalse(projectAcceptanceService.isAcceptanceEntryEligible(null));

        verifyNoInteractions(projectProcessTaskMapper, projectBaseMapper, projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_dependencyFailurePropagates() {
        RuntimeException projectFailure = new IllegalStateException("project lookup failed");
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenThrow(projectFailure);

        assertSame(projectFailure, assertThrows(IllegalStateException.class,
                () -> projectAcceptanceService.isAcceptanceEntryEligible(10L)));

        verifyNoInteractions(projectProcessTaskMapper, projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_lockConflictPropagates() {
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        PessimisticLockingFailureException lockFailure =
                new PessimisticLockingFailureException("final task locked");
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L)))
                .thenThrow(lockFailure);

        assertSame(lockFailure, assertThrows(PessimisticLockingFailureException.class,
                () -> projectAcceptanceService.isAcceptanceEntryEligible(10L)));

        verifyNoInteractions(projectAcceptanceCapacityQueryService);
        verifyNoAcceptanceWrites();
    }

    @Test
    void testIsAcceptanceEntryEligible_capacityFailurePropagates() {
        ProjectProcessTaskDO finalTask = finishedTask(30L, 10L);
        when(projectBaseMapper.selectByIdForApplication(eq(10L))).thenReturn(acceptableProject());
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(finalTask);
        IllegalStateException capacityFailure = new IllegalStateException("capacity lookup failed");
        when(projectAcceptanceCapacityQueryService.getAcceptanceCapacity(eq(10L))).thenThrow(capacityFailure);

        assertSame(capacityFailure, assertThrows(IllegalStateException.class,
                () -> projectAcceptanceService.isAcceptanceEntryEligible(10L)));
        verifyNoAcceptanceWrites();
    }

    @Test
    void testCreateAcceptance_initialMixedDerivesBatchAndFinalProcessWithoutMainTransition() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("50.0000", "40.0000", "10.0000");
        stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(100L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        Long id = projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> captor = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(captor.capture());
        ProjectAcceptanceRecordDO record = captor.getValue();
        assertAll(
                () -> assertEquals(100L, id),
                () -> assertEquals(30L, record.getProcessTaskId()),
                () -> assertEquals(ProjectAcceptanceTypeEnum.INITIAL.getType(), record.getAcceptanceType()),
                () -> assertBigDecimal("50.0000", record.getBatchQty()),
                () -> assertEquals(ProjectAcceptanceResultEnum.MIXED.getResult(), record.getResult()),
                () -> assertEquals(ProjectAcceptanceStatusEnum.MIXED.getStatus(), record.getStatus()));
        verify(projectBaseMapper).selectByIdForApplicationForUpdate(eq(10L));
        verify(projectReworkService).createFromAcceptance(eq(record), eq(reqVO));
        verify(projectFulfillmentProgressService).reconcileAfterAcceptance(eq(10L), eq(30L));
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
        assertSingleCompleteAcceptanceLog(record, reqVO);
    }

    @Test
    void testCreateAcceptance_initialFortyThenSixtyUsesAggregateCapacity() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("60.0000", "60.0000", "0.0000");
        ProjectBaseDO project = stubAcceptableProjectAndFinalTask();
        when(projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(10L)))
                .thenReturn(new BigDecimal("40.0000"));
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(102L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        Long id = projectAcceptanceService.createAcceptance(30L, reqVO);

        assertEquals(102L, id);
        ArgumentCaptor<ProjectAcceptanceRecordDO> captor = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(captor.capture());
        assertBigDecimal("60.0000", captor.getValue().getBatchQty());
        assertEquals(ProjectAcceptanceResultEnum.QUALIFIED.getResult(), captor.getValue().getResult());
        verify(projectAcceptanceProgressService).recalculateAcceptanceProgress(eq(project));
        verify(projectFulfillmentProgressService).reconcileAfterAcceptance(eq(10L), eq(30L));
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testCreateAcceptance_fulfillmentFailurePropagatesAfterProgressRecalculation() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("40.0000", "40.0000", "0.0000");
        ProjectBaseDO project = stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(103L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));
        org.mockito.Mockito.doThrow(exception(PROJECT_STATUS_PRECONDITION_FAILED))
                .when(projectFulfillmentProgressService).reconcileAfterAcceptance(eq(10L), eq(30L));

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);
        verify(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));
        verify(projectAcceptanceProgressService).recalculateAcceptanceProgress(eq(project));
        verify(projectFulfillmentProgressService).reconcileAfterAcceptance(eq(10L), eq(30L));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateAcceptance_initialCapacityOverflow() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("61.0000", "61.0000", "0.0000");
        stubAcceptableProjectAndFinalTask();
        when(projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(10L)))
                .thenReturn(new BigDecimal("40.0000"));

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_batchCompositionInvalid() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("10.0000", "6.0000", "5.0000");

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_BATCH_QUANTITY_INVALID);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_subScaleQuantityInvalidBeforeProjectLock() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("0.00001", "0.00001", "0");

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_BATCH_QUANTITY_INVALID);
        verify(projectBaseMapper, never()).selectByIdForApplicationForUpdate(any());
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_decimal18Scale4Boundaries() {
        ProjectAcceptanceSaveReqVO integerOverflow = batchReq(
                "100000000000000", "100000000000000", "0");
        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, integerOverflow),
                ACCEPTANCE_BATCH_QUANTITY_INVALID);

        ProjectAcceptanceSaveReqVO componentSubScale = batchReq("1.0000", "0.12345", "0.87655");
        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, componentSubScale),
                ACCEPTANCE_BATCH_QUANTITY_INVALID);
        verify(projectBaseMapper, never()).selectByIdForApplicationForUpdate(any());

        ProjectAcceptanceSaveReqVO maximumRepresentable = batchReq(
                "99999999999999.9999", "99999999999999.9999", "0");
        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, maximumRepresentable),
                PROJECT_NOT_EXISTS);
        verify(projectBaseMapper).selectByIdForApplicationForUpdate(eq(10L));
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_finalProcessLockConflictMapsToNotReady() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("40.0000", "40.0000", "0.0000");
        stubAcceptableProject();
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L)))
                .thenThrow(new PessimisticLockingFailureException("final task is being completed"));

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_FINAL_PROCESS_NOT_READY);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_finalProcessNotReady() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("40.0000", "40.0000", "0.0000");
        stubAcceptableProject();
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(
                ProjectProcessTaskDO.builder().id(30L).projectId(10L).sortNo(1)
                        .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_FINAL_PROCESS_NOT_READY);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_usesMapperResolvedHigherIdForEqualFinalSortNo() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("40.0000", "40.0000", "0.0000");
        stubAcceptableProject();
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(
                ProjectProcessTaskDO.builder().id(31L).projectId(10L).sortNo(2)
                        .status(ProjectProcessStatusEnum.FINISHED.getStatus()).build());
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(103L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> captor = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(captor.capture());
        assertEquals(31L, captor.getValue().getProcessTaskId());
    }

    @Test
    void testCreateAcceptance_initialRejectsSourceFields() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("40.0000", "40.0000", "0.0000");
        setFieldIfPresent(reqVO, "sourceAcceptanceId", 100L);
        setFieldIfPresent(reqVO, "reworkId", 200L);

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_reinspectionRequiresBothSourceFields() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("10.0000", "10.0000", "0.0000");
        setFieldIfPresent(reqVO, "acceptanceType", ProjectAcceptanceTypeEnum.REINSPECTION.getType());
        setFieldIfPresent(reqVO, "sourceAcceptanceId", 100L);
        setFieldIfPresent(reqVO, "reworkId", null);

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_firstReinspectionStoresDirectSourceAndLeavesFiveOutstanding() {
        ProjectAcceptanceSaveReqVO reqVO = reinspectionReq("10.0000", "5.0000", "5.0000", 100L, 200L);
        ProjectBaseDO project = stubAcceptableProjectAndFinalTask();
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        when(projectReworkService.validateReinspectionSource(eq(200L), eq(10L), eq(100L)))
                .thenReturn(rework);
        when(projectAcceptanceRecordMapper.selectById(eq(100L))).thenReturn(initialUnqualified(100L, "10.0000"));
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(300L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        Long id = projectAcceptanceService.createAcceptance(30L, reqVO);

        assertEquals(300L, id);
        ArgumentCaptor<ProjectAcceptanceRecordDO> captor = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(captor.capture());
        ProjectAcceptanceRecordDO record = captor.getValue();
        assertAll(
                () -> assertEquals(ProjectAcceptanceTypeEnum.REINSPECTION.getType(), record.getAcceptanceType()),
                () -> assertEquals(100L, record.getSourceAcceptanceId()),
                () -> assertEquals(200L, record.getReworkId()),
                () -> assertEquals(ProjectAcceptanceResultEnum.MIXED.getResult(), record.getResult()));
        verify(projectReworkService).completeReinspection(eq(rework), eq(record),
                eq(new BigDecimal("5.0000")), eq(reqVO));
        verify(projectAcceptanceProgressService).recalculateAcceptanceProgress(eq(project));
        assertSingleCompleteAcceptanceLog(record, reqVO);
    }

    @Test
    void testCreateAcceptance_secondReinspectionCreditsExactlyTenAcrossRecursiveChain() {
        ProjectAcceptanceSaveReqVO reqVO = reinspectionReq("5.0000", "5.0000", "0.0000", 300L, 201L);
        stubAcceptableProjectAndFinalTask();
        ProjectReworkRecordDO rework = pendingRecheck(201L, 300L, 2);
        when(projectReworkService.validateReinspectionSource(eq(201L), eq(10L), eq(300L)))
                .thenReturn(rework);
        when(projectAcceptanceRecordMapper.selectById(eq(300L))).thenReturn(ProjectAcceptanceRecordDO.builder()
                .id(300L).projectId(10L)
                .acceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .sourceAcceptanceId(100L).reworkId(200L)
                .batchQty(new BigDecimal("10.0000"))
                .qualifiedQty(new BigDecimal("5.0000"))
                .unqualifiedQty(new BigDecimal("5.0000"))
                .status(ProjectAcceptanceStatusEnum.MIXED.getStatus())
                .build());
        when(projectAcceptanceRecordMapper.selectById(eq(100L))).thenReturn(initialUnqualified(100L, "10.0000"));
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(301L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> captor = ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(captor.capture());
        verify(projectReworkService).completeReinspection(eq(rework), eq(captor.getValue()),
                eq(BigDecimal.ZERO.setScale(4)), eq(reqVO));
    }

    @Test
    void testCreateAcceptance_reinspectionCannotExceedRecursiveOutstanding() {
        ProjectAcceptanceSaveReqVO reqVO = reinspectionReq("6.0000", "6.0000", "0.0000", 300L, 201L);
        stubAcceptableProjectAndFinalTask();
        when(projectReworkService.validateReinspectionSource(eq(201L), eq(10L), eq(300L)))
                .thenReturn(pendingRecheck(201L, 300L, 2));
        when(projectAcceptanceRecordMapper.selectById(eq(300L))).thenReturn(ProjectAcceptanceRecordDO.builder()
                .id(300L).projectId(10L)
                .acceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .sourceAcceptanceId(100L)
                .reworkId(200L)
                .qualifiedQty(new BigDecimal("5.0000"))
                .unqualifiedQty(new BigDecimal("5.0000"))
                .status(ProjectAcceptanceStatusEnum.MIXED.getStatus())
                .build());
        when(projectAcceptanceRecordMapper.selectById(eq(100L))).thenReturn(initialUnqualified(100L, "10.0000"));

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_reinspectionRejectsSourceCycle() {
        ProjectAcceptanceSaveReqVO reqVO = reinspectionReq("1.0000", "1.0000", "0.0000", 300L, 201L);
        stubAcceptableProjectAndFinalTask();
        when(projectReworkService.validateReinspectionSource(eq(201L), eq(10L), eq(300L)))
                .thenReturn(pendingRecheck(201L, 300L, 2));
        when(projectAcceptanceRecordMapper.selectById(eq(300L))).thenReturn(ProjectAcceptanceRecordDO.builder()
                .id(300L).projectId(10L)
                .acceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .sourceAcceptanceId(300L)
                .reworkId(200L)
                .qualifiedQty(BigDecimal.ZERO)
                .unqualifiedQty(BigDecimal.ONE)
                .build());

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L, reqVO),
                ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
    }

    @Test
    void testCreateAcceptance_qualifiedBatchDoesNotAdvanceMainStatus() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setRemark(null);
        ProjectBaseDO project = stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(100L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        Long id = projectAcceptanceService.createAcceptance(30L, reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectAcceptanceRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        verify(projectAcceptanceRecordMapper).insert(recordCaptor.capture());
        ProjectAcceptanceRecordDO record = recordCaptor.getValue();
        assertEquals(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus(), record.getStatus());
        assertEquals(ProjectAcceptanceResultEnum.QUALIFIED.getResult(), record.getResult());
        assertEquals(30L, record.getInspectorUserId());
        assertBigDecimal("2.0000", record.getQualifiedQty());
        verify(projectCustomIndexService).refreshIndex(eq("project_acceptance_record"), eq(100L),
                eq(reqVO.getCustomData()));
        verify(projectAcceptanceProgressService).recalculateAcceptanceProgress(eq(project));
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
        verify(projectReworkService, never()).createFromAcceptance(any(ProjectAcceptanceRecordDO.class),
                any(ProjectAcceptanceSaveReqVO.class));
        assertSingleCompleteAcceptanceLog(record, reqVO);
    }

    @Test
    void testCreateAcceptance_unqualifiedBatchCreatesReworkWithoutMainTransition() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        String reason = String.join("", Collections.nCopies(500, "因"));
        String requirement = String.join("", Collections.nCopies(500, "改"));
        String remark = String.join("", Collections.nCopies(500, "验"));
        reqVO.setReworkNo("FX-001");
        reqVO.setReworkReason(reason);
        reqVO.setReworkRequirement(requirement);
        reqVO.setRemark(remark);
        ProjectBaseDO project = stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(101L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));
        when(projectReworkService.createFromAcceptance(any(ProjectAcceptanceRecordDO.class), eq(reqVO)))
                .thenReturn(201L);

        Long id = projectAcceptanceService.createAcceptance(30L, reqVO);

        assertEquals(101L, id);
        ArgumentCaptor<ProjectAcceptanceRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectAcceptanceRecordMapper, projectCustomIndexService, projectReworkService,
                projectAcceptanceProgressService, projectFulfillmentProgressService, projectOperationLogService);
        order.verify(projectAcceptanceRecordMapper).insert(recordCaptor.capture());
        ProjectAcceptanceRecordDO record = recordCaptor.getValue();
        order.verify(projectCustomIndexService).refreshIndex(eq("project_acceptance_record"), eq(101L),
                eq(reqVO.getCustomData()));
        order.verify(projectReworkService).createFromAcceptance(eq(record), eq(reqVO));
        order.verify(projectAcceptanceProgressService).recalculateAcceptanceProgress(eq(project));
        order.verify(projectFulfillmentProgressService).reconcileAfterAcceptance(eq(10L), eq(30L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        assertEquals(ProjectAcceptanceStatusEnum.UNQUALIFIED.getStatus(), record.getStatus());
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertAll(
                () -> assertEquals("project_acceptance_record", log.getObjectCode()),
                () -> assertEquals(101L, log.getBizId()),
                () -> assertEquals(10L, log.getProjectId()),
                () -> assertEquals("acceptance_create", log.getActionType()),
                () -> assertEquals("创建验收记录", log.getActionName()),
                () -> assertEquals(30L, log.getOperatorUserId()),
                () -> assertEquals(remark, log.getRemark()));
        assertEquals(Collections.singletonMap("acceptanceExists", false), log.getBeforeSnapshot());
        assertEquals(expectedAcceptanceSnapshot(record, reqVO), log.getAfterSnapshot());
    }

    @Test
    void testCreateAcceptance_auditTextsTrimAndAccept500SupplementaryCodePoints() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        String acceptedText = supplementaryEmoji(500);
        reqVO.setRemark(" " + acceptedText + " ");
        reqVO.setReworkReason(" " + acceptedText + " ");
        reqVO.setReworkRequirement(" " + acceptedText + " ");
        stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(104L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        ArgumentCaptor<ProjectAcceptanceSaveReqVO> reworkReqCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceSaveReqVO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectAcceptanceRecordMapper).insert(recordCaptor.capture());
        verify(projectReworkService).createFromAcceptance(eq(recordCaptor.getValue()), reworkReqCaptor.capture());
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verifyNoMoreInteractions(projectOperationLogService);
        ProjectAcceptanceSaveReqVO normalizedReworkReq = reworkReqCaptor.getValue();
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertAll(
                () -> assertEquals(acceptedText, recordCaptor.getValue().getRemark()),
                () -> assertEquals(acceptedText, normalizedReworkReq.getRemark()),
                () -> assertEquals(acceptedText, normalizedReworkReq.getReworkReason()),
                () -> assertEquals(acceptedText, normalizedReworkReq.getReworkRequirement()),
                () -> assertEquals(acceptedText, log.getRemark()),
                () -> assertEquals(acceptedText, log.getReason()),
                () -> assertEquals(acceptedText, log.getAfterSnapshot().get("remark")),
                () -> assertEquals(acceptedText, log.getAfterSnapshot().get("reworkReason")),
                () -> assertEquals(acceptedText, log.getAfterSnapshot().get("reworkRequirement")));
    }

    @Test
    void testCreateAcceptance_qualifiedClearsStaleReworkFieldsAfterValidation() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setRemark(" qualified remark ");
        reqVO.setReworkNo(" stale-rework-no ");
        reqVO.setReworkReason(" stale reason ");
        reqVO.setReworkRequirement(" stale requirement ");
        stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(105L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectAcceptanceRecordMapper).insert(recordCaptor.capture());
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verifyNoMoreInteractions(projectOperationLogService);
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertAll(
                () -> assertEquals("qualified remark", recordCaptor.getValue().getRemark()),
                () -> assertNull(reqVO.getReworkNo()),
                () -> assertNull(log.getReason()),
                () -> assertEquals("qualified remark", log.getAfterSnapshot().get("remark")),
                () -> assertNull(log.getAfterSnapshot().get("reworkReason")),
                () -> assertNull(log.getAfterSnapshot().get("reworkRequirement")));
    }

    @Test
    void testCreateAcceptance_qualifiedReasonOnlyDoesNotRequireRequirementAndClearsLogFields() {
        assertQualifiedStaleReworkFieldsAreCleared(" stale reason ", null, 107L);
    }

    @Test
    void testCreateAcceptance_qualifiedRequirementOnlyDoesNotRequireReasonAndClearsLogFields() {
        assertQualifiedStaleReworkFieldsAreCleared(" ", " stale requirement ", 108L);
    }

    @Test
    void testCreateAcceptance_snapshotCopiesMutableAttachmentsAndNestedCustomData() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        List<String> attachmentUrls = new ArrayList<>(Collections.singletonList("acceptance-a.png"));
        Map<String, Object> inspection = new LinkedHashMap<>();
        inspection.put("grade", "A");
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("inspection", inspection);
        Set<String> tags = new LinkedHashSet<>(Collections.singleton("before"));
        String[] samples = new String[] {"before"};
        customData.put("tags", tags);
        customData.put("samples", samples);
        reqVO.setAttachmentUrls(attachmentUrls);
        reqVO.setCustomData(customData);
        stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(106L);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verifyNoMoreInteractions(projectOperationLogService);
        Map<String, Object> snapshot = logCaptor.getValue().getAfterSnapshot();

        attachmentUrls.add("acceptance-b.png");
        inspection.put("grade", "B");
        customData.put("lateField", "lateValue");
        tags.add("mutated");
        samples[0] = "mutated";

        Map<String, Object> expectedInspection = new LinkedHashMap<>();
        expectedInspection.put("grade", "A");
        assertAll(
                () -> assertEquals(Collections.singletonList("acceptance-a.png"),
                        snapshot.get("attachmentUrls")),
                () -> assertEquals(expectedInspection,
                        ((Map<?, ?>) snapshot.get("customData")).get("inspection")),
                () -> assertTrue(((Map<?, ?>) snapshot.get("customData")).get("tags") instanceof Set),
                () -> assertEquals(Collections.singleton("before"),
                        ((Map<?, ?>) snapshot.get("customData")).get("tags")),
                () -> assertTrue(((Map<?, ?>) snapshot.get("customData")).get("samples").getClass().isArray()),
                () -> assertNotSame(samples, ((Map<?, ?>) snapshot.get("customData")).get("samples")),
                () -> assertEquals("before",
                        ((String[]) ((Map<?, ?>) snapshot.get("customData")).get("samples"))[0]));
    }

    @Test
    void testCreateAcceptance_cyclicSnapshotDataFailsBeforeFirstWrite() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        Map<String, Object> cyclicCustomData = new LinkedHashMap<>();
        cyclicCustomData.put("self", cyclicCustomData);
        reqVO.setCustomData(cyclicCustomData);
        stubAcceptableProjectAndFinalTask();

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectAcceptanceService.createAcceptance(30L, reqVO));

        assertTrue(error.getMessage().contains("Cyclic snapshot container"));
        verify(projectAcceptanceRecordMapper, never()).insert(any(ProjectAcceptanceRecordDO.class));
        verifyNoInteractions(projectCustomIndexService, projectReworkService,
                projectAcceptanceProgressService, projectFulfillmentProgressService,
                projectOperationLogService);
    }

    @Test
    void testCreateAcceptance_longRemarkFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setRemark(String.join("", Collections.nCopies(501, "验")));

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_longReworkReasonFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkReason(String.join("", Collections.nCopies(501, "因")));
        reqVO.setReworkRequirement("返修后复验");

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_longReworkRequirementFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkReason("尺寸不合格");
        reqVO.setReworkRequirement(String.join("", Collections.nCopies(501, "改")));

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_501SupplementaryRemarkFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setRemark(" " + supplementaryEmoji(501) + " ");

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_501SupplementaryReworkReasonFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkReason(" " + supplementaryEmoji(501) + " ");

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_501SupplementaryReworkRequirementFailsBeforeLookupOrSideEffects() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkRequirement(" " + supplementaryEmoji(501) + " ");

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_qualifiedLongStaleReworkReasonFailsBeforeClearingOrLookup() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setReworkReason(supplementaryEmoji(501));
        reqVO.setReworkRequirement("stale requirement");

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_qualifiedLongStaleReworkRequirementFailsBeforeClearingOrLookup() {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setReworkReason("stale reason");
        reqVO.setReworkRequirement(supplementaryEmoji(501));

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void testCreateAcceptance_unqualifiedRequiresReworkReasonBeforeLookupOrSideEffects(String invalidReason) {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkReason(invalidReason);

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void testCreateAcceptance_unqualifiedRequiresReworkRequirementBeforeLookupOrSideEffects(
            String invalidRequirement) {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        reqVO.setReworkRequirement(invalidRequirement);

        assertAcceptanceTextRejectedBeforeSideEffects(reqVO);
    }

    @Test
    void testCreateAcceptance_projectNotExists() {
        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L,
                batchReq("2.0000", "2.0000", "0.0000")), PROJECT_NOT_EXISTS);
    }

    @Test
    void testCreateAcceptance_notPendingAcceptance() {
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .acceptanceStatus("pending")
                .productQty(new BigDecimal("100.0000"))
                .build());

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L,
                batchReq("2.0000", "2.0000", "0.0000")), PROJECT_STATUS_PRECONDITION_FAILED);
    }

    @Test
    void testCreateAcceptance_acceptanceNoDuplicate() {
        stubAcceptableProjectAndFinalTask();
        when(projectAcceptanceRecordMapper.selectByAcceptanceNo(eq("YS-001")))
                .thenReturn(ProjectAcceptanceRecordDO.builder().id(100L).build());

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L,
                batchReq("2.0000", "2.0000", "0.0000")), ACCEPTANCE_RECORD_NO_DUPLICATE);
    }

    @Test
    void testCreateAcceptance_insertDuplicateMapsDomainError() {
        stubAcceptableProjectAndFinalTask();
        when(projectAcceptanceRecordMapper.insert(any(ProjectAcceptanceRecordDO.class)))
                .thenThrow(new DuplicateKeyException("uk_acceptance_no"));

        assertServiceException(() -> projectAcceptanceService.createAcceptance(30L,
                batchReq("2.0000", "2.0000", "0.0000")), ACCEPTANCE_RECORD_NO_DUPLICATE);
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verifyNoInteractions(projectReworkService, projectFulfillmentProgressService,
                projectOperationLogService);
        verify(projectAcceptanceProgressService, never()).recalculateAcceptanceProgress(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateAcceptance_insertUnexpectedRowCountFailsBeforeDownstreamSideEffects(int affectedRows) {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "0.0000", "2.0000");
        stubAcceptableProjectAndFinalTask();
        when(projectAcceptanceRecordMapper.insert(any(ProjectAcceptanceRecordDO.class))).thenReturn(affectedRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectAcceptanceService.createAcceptance(30L, reqVO));

        assertEquals("Failed to create acceptance record YS-001: expected 1 inserted row, actual rows="
                + affectedRows, error.getMessage());
        verify(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));
        verify(projectReworkService, never()).createFromAcceptance(any(ProjectAcceptanceRecordDO.class),
                any(ProjectAcceptanceSaveReqVO.class));
        verifyNoInteractions(projectCustomIndexService, projectAcceptanceProgressService,
                projectFulfillmentProgressService, projectOperationLogService);
    }

    @Test
    void testValidateAcceptanceRecord_notExists() {
        assertServiceException(() -> projectAcceptanceService.validateAcceptanceRecord(100L),
                ACCEPTANCE_RECORD_NOT_EXISTS);
    }

    @Test
    void testGetAcceptanceRecordPage() {
        ProjectAcceptancePageReqVO pageReqVO = new ProjectAcceptancePageReqVO();
        PageResult<ProjectAcceptanceRecordDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectAcceptanceRecordDO.builder().id(100L).build()), 1L);
        when(projectAcceptanceRecordMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectAcceptanceRecordDO> result = projectAcceptanceService.getAcceptanceRecordPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private ProjectAcceptanceSaveReqVO batchReq(String batchQty, String qualifiedQty, String unqualifiedQty) {
        ProjectAcceptanceSaveReqVO reqVO = new ProjectAcceptanceSaveReqVO();
        reqVO.setAcceptanceNo("YS-001");
        reqVO.setProjectId(10L);
        reqVO.setAcceptanceDate(LocalDate.of(2026, 7, 9));
        reqVO.setQualifiedQty(new BigDecimal(qualifiedQty));
        reqVO.setUnqualifiedQty(new BigDecimal(unqualifiedQty));
        reqVO.setRemark("验收记录");
        setFieldIfPresent(reqVO, "batchQty", new BigDecimal(batchQty));
        setFieldIfPresent(reqVO, "acceptanceType", ProjectAcceptanceTypeEnum.INITIAL.getType());
        if (new BigDecimal(unqualifiedQty).compareTo(BigDecimal.ZERO) > 0) {
            reqVO.setReworkReason("尺寸不合格");
            reqVO.setReworkRequirement("返修后复验");
        }
        return reqVO;
    }

    private ProjectAcceptanceSaveReqVO reinspectionReq(String batchQty, String qualifiedQty,
            String unqualifiedQty, Long sourceAcceptanceId, Long reworkId) {
        ProjectAcceptanceSaveReqVO reqVO = batchReq(batchQty, qualifiedQty, unqualifiedQty);
        reqVO.setAcceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType());
        reqVO.setSourceAcceptanceId(sourceAcceptanceId);
        reqVO.setReworkId(reworkId);
        return reqVO;
    }

    private void assertAcceptanceTextRejectedBeforeSideEffects(ProjectAcceptanceSaveReqVO reqVO) {
        assertThrows(ServiceException.class, () -> projectAcceptanceService.createAcceptance(30L, reqVO));
        verifyNoInteractions(projectBaseMapper, projectProcessTaskMapper, projectAcceptanceRecordMapper,
                projectCustomIndexService, projectReworkService, projectAcceptanceProgressService,
                projectFulfillmentProgressService, projectLifecycleService, projectOperationLogService);
    }

    private String supplementaryEmoji(int count) {
        return String.join("", Collections.nCopies(count, "\uD83D\uDEE0"));
    }

    private void assertQualifiedStaleReworkFieldsAreCleared(String reworkReason,
            String reworkRequirement, Long recordId) {
        ProjectAcceptanceSaveReqVO reqVO = batchReq("2.0000", "2.0000", "0.0000");
        reqVO.setReworkReason(reworkReason);
        reqVO.setReworkRequirement(reworkRequirement);
        stubAcceptableProjectAndFinalTask();
        doAnswer(invocation -> {
            ProjectAcceptanceRecordDO record = invocation.getArgument(0);
            record.setId(recordId);
            return 1;
        }).when(projectAcceptanceRecordMapper).insert(any(ProjectAcceptanceRecordDO.class));

        projectAcceptanceService.createAcceptance(30L, reqVO);

        ArgumentCaptor<ProjectAcceptanceRecordDO> recordCaptor =
                ArgumentCaptor.forClass(ProjectAcceptanceRecordDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectAcceptanceRecordMapper).insert(recordCaptor.capture());
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verifyNoMoreInteractions(projectOperationLogService);
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertAll(
                () -> assertEquals("验收记录", recordCaptor.getValue().getRemark()),
                () -> assertNull(log.getReason()),
                () -> assertNull(log.getAfterSnapshot().get("reworkReason")),
                () -> assertNull(log.getAfterSnapshot().get("reworkRequirement")));
    }

    private void assertSingleCompleteAcceptanceLog(ProjectAcceptanceRecordDO record,
            ProjectAcceptanceSaveReqVO reqVO) {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verifyNoMoreInteractions(projectOperationLogService);

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertAll(
                () -> assertEquals("project_acceptance_record", log.getObjectCode()),
                () -> assertEquals(record.getId(), log.getBizId()),
                () -> assertEquals(record.getProjectId(), log.getProjectId()),
                () -> assertEquals("acceptance_create", log.getActionType()),
                () -> assertEquals("创建验收记录", log.getActionName()),
                () -> assertEquals(30L, log.getOperatorUserId()),
                () -> assertEquals(reqVO.getRemark(), log.getRemark()),
                () -> assertEquals(Collections.singletonMap("acceptanceExists", false),
                        log.getBeforeSnapshot()),
                () -> assertEquals(expectedAcceptanceSnapshot(record, reqVO), log.getAfterSnapshot()));
    }

    private Map<String, Object> expectedAcceptanceSnapshot(ProjectAcceptanceRecordDO record,
            ProjectAcceptanceSaveReqVO reqVO) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("acceptanceExists", true);
        snapshot.put("id", record.getId());
        snapshot.put("acceptanceNo", record.getAcceptanceNo());
        snapshot.put("projectId", record.getProjectId());
        snapshot.put("processTaskId", record.getProcessTaskId());
        snapshot.put("acceptanceType", record.getAcceptanceType());
        snapshot.put("sourceAcceptanceId", record.getSourceAcceptanceId());
        snapshot.put("reworkId", record.getReworkId());
        snapshot.put("status", record.getStatus());
        snapshot.put("result", record.getResult());
        snapshot.put("acceptanceDate", record.getAcceptanceDate());
        snapshot.put("inspectorUserId", record.getInspectorUserId());
        snapshot.put("batchQty", record.getBatchQty());
        snapshot.put("qualifiedQty", record.getQualifiedQty());
        snapshot.put("unqualifiedQty", record.getUnqualifiedQty());
        snapshot.put("attachmentUrls", record.getAttachmentUrls());
        snapshot.put("customData", record.getCustomData());
        snapshot.put("remark", record.getRemark());
        snapshot.put("reworkReason", reqVO.getReworkReason());
        snapshot.put("reworkRequirement", reqVO.getReworkRequirement());
        return snapshot;
    }

    private ProjectAcceptanceRecordDO initialUnqualified(Long id, String unqualifiedQty) {
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .projectId(10L)
                .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                .batchQty(new BigDecimal(unqualifiedQty))
                .qualifiedQty(BigDecimal.ZERO.setScale(4))
                .unqualifiedQty(new BigDecimal(unqualifiedQty))
                .status(ProjectAcceptanceStatusEnum.UNQUALIFIED.getStatus())
                .build();
    }

    private ProjectReworkRecordDO pendingRecheck(Long id, Long acceptanceId, Integer roundNo) {
        return ProjectReworkRecordDO.builder()
                .id(id)
                .projectId(10L)
                .acceptanceId(acceptanceId)
                .roundNo(roundNo)
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                .build();
    }

    private ProjectBaseDO stubAcceptableProject() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus("pending")
                .productQty(new BigDecimal("100.0000"))
                .build();
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(10L))).thenReturn(project);
        return project;
    }

    private ProjectBaseDO acceptableProject() {
        return ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.PENDING.getProgress())
                .productQty(new BigDecimal("100.0000"))
                .build();
    }

    private ProjectProcessTaskDO finishedTask(Long taskId, Long projectId) {
        return ProjectProcessTaskDO.builder().id(taskId).projectId(projectId)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus()).build();
    }

    private ProjectAcceptanceCapacityDTO capacity(Long projectId, String acceptanceStatus,
                                                   String remainingQty) {
        return ProjectAcceptanceCapacityDTO.builder().projectId(projectId)
                .acceptanceStatus(acceptanceStatus)
                .remainingQty(new BigDecimal(remainingQty))
                .build();
    }

    private void verifyNoAcceptanceWrites() {
        verifyNoInteractions(projectAcceptanceRecordMapper, projectCustomIndexService, projectReworkService,
                projectAcceptanceProgressService, projectFulfillmentProgressService, projectOperationLogService);
    }

    private ProjectBaseDO stubAcceptableProjectAndFinalTask() {
        ProjectBaseDO project = stubAcceptableProject();
        when(projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(eq(10L))).thenReturn(
                ProjectProcessTaskDO.builder().id(30L).projectId(10L).sortNo(2)
                        .status(ProjectProcessStatusEnum.FINISHED.getStatus()).build());
        return project;
    }

    private void setFieldIfPresent(Object target, String fieldName, Object value) {
        Field field = findField(target.getClass(), fieldName);
        if (field == null) {
            return;
        }
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (IllegalAccessException ex) {
            throw new AssertionError(ex);
        }
    }

    private Field findField(Class<?> type, String fieldName) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
