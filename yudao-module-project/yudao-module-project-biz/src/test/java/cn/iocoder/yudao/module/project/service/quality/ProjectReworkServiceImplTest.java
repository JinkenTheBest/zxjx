package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.ai.ProjectReworkSubmittedEvent;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_REINSPECTION_SOURCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_SOURCE_PROJECT_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectReworkServiceImplTest extends BaseMockitoUnitTest {

    @Test
    void testReinspectionCreationHasSingleAcceptanceServiceEntry() {
        assertFalse(java.util.Arrays.stream(ProjectReworkService.class.getDeclaredMethods())
                .anyMatch(method -> method.getName().equals("recheckRework")));
    }

    @Test
    void testImplementationHasNoAcceptanceMapperOrLifecycleDependency() {
        assertFalse(java.util.Arrays.stream(ProjectReworkServiceImpl.class.getDeclaredFields())
                .map(field -> field.getType().getSimpleName())
                .anyMatch(type -> type.equals("ProjectAcceptanceRecordMapper")
                        || type.equals("ProjectLifecycleService")));
    }

    @Test
    void testCreateFromAcceptance_roundStartsAtOneForEachBatch() {
        ProjectAcceptanceSaveReqVO firstReqVO = acceptanceReq();
        firstReqVO.setReworkNo("FX-BATCH-101");
        ProjectAcceptanceSaveReqVO secondReqVO = acceptanceReq();
        secondReqVO.setReworkNo("FX-BATCH-102");

        projectReworkService.createFromAcceptance(acceptanceRecord(101L), firstReqVO);
        projectReworkService.createFromAcceptance(acceptanceRecord(102L), secondReqVO);

        ArgumentCaptor<ProjectReworkRecordDO> captor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(projectReworkRecordMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        List<ProjectReworkRecordDO> inserted = captor.getAllValues();
        assertEquals(1, inserted.get(0).getRoundNo());
        assertEquals(1, inserted.get(1).getRoundNo());
    }

    @InjectMocks
    private ProjectReworkServiceImpl projectReworkService;

    @Mock
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ProjectStatsService projectStatsService;
    @Mock
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @BeforeEach
    void setUpSuccessfulWrites(org.junit.jupiter.api.TestInfo testInfo) {
        if (testInfo.getTestMethod().get().getName().contains("Finish")) {
            lenient().when(projectReworkRecordMapper.selectById(200L)).thenReturn(
                    ProjectReworkRecordDO.builder().id(200L).projectId(10L).build());
            lenient().when(projectBaseMapper.selectByIdForApplicationForUpdate(10L)).thenReturn(
                    cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder().id(10L).build());
        }
        lenient().when(projectReworkRecordMapper.insert(any(ProjectReworkRecordDO.class))).thenReturn(1);
        lenient().when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        lenient().when(projectOperationLogService.createOperationLog(any(ProjectOperationLogCreateReqDTO.class)))
                .thenReturn(1L);
    }

    @Test
    void testCreateFromAcceptance_firstRound() {
        ProjectAcceptanceRecordDO acceptance = acceptanceRecord(100L);
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-001");
        reqVO.setReworkReason("尺寸不合格");
        reqVO.setReworkRequirement("返修后复验");
        doAnswer(invocation -> {
            ProjectReworkRecordDO rework = invocation.getArgument(0);
            rework.setId(200L);
            return 1;
        }).when(projectReworkRecordMapper).insert(any(ProjectReworkRecordDO.class));

        Long id = projectReworkService.createFromAcceptance(acceptance, reqVO);

        assertEquals(200L, id);
        InOrder order = inOrder(projectReworkRecordMapper, projectCustomIndexService, applicationEventPublisher);
        ArgumentCaptor<ProjectReworkRecordDO> reworkCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        order.verify(projectReworkRecordMapper).insert(reworkCaptor.capture());
        ProjectReworkRecordDO rework = reworkCaptor.getValue();
        assertEquals(10L, rework.getProjectId());
        assertEquals(100L, rework.getAcceptanceId());
        assertEquals(1, rework.getRoundNo());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), rework.getStatus());
        assertEquals("尺寸不合格", rework.getReason());
        order.verify(projectCustomIndexService).refreshIndex(eq("project_rework_record"), eq(200L),
                eq(reqVO.getCustomData()));
        ArgumentCaptor<ProjectReworkSubmittedEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectReworkSubmittedEvent.class);
        order.verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(10L, eventCaptor.getValue().getProjectId());
        assertEquals(200L, eventCaptor.getValue().getReworkId());
    }

    @Test
    void testCreateFromAcceptance_blankReworkNoGeneratesFromAcceptanceAndRound() {
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo(" ");

        projectReworkService.createFromAcceptance(acceptanceRecord(105L), reqVO);

        ArgumentCaptor<ProjectReworkRecordDO> captor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(projectReworkRecordMapper).insert(captor.capture());
        assertEquals("RW-105-1", captor.getValue().getReworkNo());
        verify(projectReworkRecordMapper).selectByReworkNo(eq("RW-105-1"));
    }

    @Test
    void testCreateFromAcceptance_reworkNoDuplicate() {
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-001");
        when(projectReworkRecordMapper.selectByReworkNo(eq("FX-001")))
                .thenReturn(ProjectReworkRecordDO.builder().id(200L).build());

        assertServiceException(() -> projectReworkService.createFromAcceptance(acceptanceRecord(100L), reqVO),
                REWORK_RECORD_NO_DUPLICATE);
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectReworkSubmittedEvent.class));
    }

    @Test
    void testCreateFromAcceptance_insertDuplicateMapsDomainError() {
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-001");
        when(projectReworkRecordMapper.insert(any(ProjectReworkRecordDO.class)))
                .thenThrow(new DuplicateKeyException("uk_rework_no"));

        assertServiceException(() -> projectReworkService.createFromAcceptance(acceptanceRecord(100L), reqVO),
                REWORK_RECORD_NO_DUPLICATE);
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectReworkSubmittedEvent.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateFromAcceptance_insertUnexpectedRowsFailsBeforeIndexRefresh(int affectedRows) {
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-ROWS");
        when(projectReworkRecordMapper.insert(any(ProjectReworkRecordDO.class))).thenReturn(affectedRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectReworkService.createFromAcceptance(acceptanceRecord(100L), reqVO));

        assertEquals("Failed to create rework record FX-ROWS: expected 1 inserted row, actual rows="
                + affectedRows, error.getMessage());
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectReworkSubmittedEvent.class));
    }

    @Test
    void testValidateReinspectionSource_locksAndReturnsPendingRound() {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);

        ProjectReworkRecordDO result = projectReworkService.validateReinspectionSource(200L, 10L, 100L);

        assertSame(rework, result);
        verify(projectReworkRecordMapper).selectByIdForUpdate(eq(200L));
    }

    @Test
    void testValidateReinspectionSource_rejectsDirectSourceMismatch() {
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L)))
                .thenReturn(pendingRecheck(200L, 100L, 1));

        assertServiceException(() -> projectReworkService.validateReinspectionSource(200L, 10L, 999L),
                ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
    }

    @Test
    void testValidateReinspectionSource_rejectsCrossProjectRound() {
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(ProjectReworkRecordDO.builder()
                .id(200L).projectId(11L).acceptanceId(100L).roundNo(1)
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus()).build());

        assertServiceException(() -> projectReworkService.validateReinspectionSource(200L, 10L, 100L),
                ACCEPTANCE_SOURCE_PROJECT_MISMATCH);
    }

    @Test
    void testValidateReinspectionSource_rejectsTerminalRoundReuse() {
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(ProjectReworkRecordDO.builder()
                .id(200L).projectId(10L).acceptanceId(100L).roundNo(1)
                .status(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus()).build());

        assertServiceException(() -> projectReworkService.validateReinspectionSource(200L, 10L, 100L),
                REWORK_STATUS_INVALID);
    }

    @Test
    void testCompleteReinspection_unqualifiedCreatesPendingRectificationRound() {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "5.0000", "5.0000");
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo(null);

        projectReworkService.completeReinspection(rework, acceptance, new BigDecimal("5.0000"), reqVO);

        assertCompletedRoundAndNext(rework, acceptance, ProjectReworkStatusEnum.RECHECK_UNQUALIFIED,
                ProjectReworkStatusEnum.PENDING_RECTIFICATION, "RW-300-2");
    }

    @Test
    void testCompleteReinspection_qualifiedPartialCreatesPendingRecheckRound() {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "5.0000", "0.0000");
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-NEXT-2");

        projectReworkService.completeReinspection(rework, acceptance, new BigDecimal("5.0000"), reqVO);

        assertCompletedRoundAndNext(rework, acceptance, ProjectReworkStatusEnum.RECHECK_QUALIFIED,
                ProjectReworkStatusEnum.PENDING_RECHECK, "FX-NEXT-2");
    }

    @Test
    void testCompleteReinspection_nextRoundInsertDuplicateMapsDomainError() {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "5.0000", "0.0000");
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-NEXT-2");
        when(projectReworkRecordMapper.insert(any(ProjectReworkRecordDO.class)))
                .thenThrow(new DuplicateKeyException("uk_rework_no"));

        assertServiceException(() -> projectReworkService.completeReinspection(
                rework, acceptance, new BigDecimal("5.0000"), reqVO), REWORK_RECORD_NO_DUPLICATE);
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testCompleteReinspection_closedChainCreatesNoNextRound() {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "10.0000", "0.0000");

        projectReworkService.completeReinspection(rework, acceptance, BigDecimal.ZERO, acceptanceReq());

        ArgumentCaptor<ProjectReworkRecordDO> updateCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(projectReworkRecordMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals(300L, updateCaptor.getValue().getVerifyAcceptanceId());
        verify(projectReworkRecordMapper, never()).insert(any(ProjectReworkRecordDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCompleteReinspection_updateUnexpectedRowsFailsBeforeNextRoundSideEffects(int affectedRows) {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "5.0000", "5.0000");
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(affectedRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectReworkService.completeReinspection(
                        rework, acceptance, new BigDecimal("5.0000"), acceptanceReq()));

        assertEquals("Failed to complete reinspection for rework 200: expected 1 updated row, actual rows="
                + affectedRows, error.getMessage());
        verify(projectReworkRecordMapper, never()).insert(any(ProjectReworkRecordDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCompleteReinspection_nextRoundInsertUnexpectedRowsFailsBeforeIndexRefresh(int affectedRows) {
        ProjectReworkRecordDO rework = pendingRecheck(200L, 100L, 1);
        ProjectAcceptanceRecordDO acceptance = reinspectionRecord(300L, "5.0000", "5.0000");
        ProjectAcceptanceSaveReqVO reqVO = acceptanceReq();
        reqVO.setReworkNo("FX-NEXT-ROWS");
        when(projectReworkRecordMapper.insert(any(ProjectReworkRecordDO.class))).thenReturn(affectedRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectReworkService.completeReinspection(
                        rework, acceptance, new BigDecimal("5.0000"), reqVO));

        assertEquals("Failed to create rework record FX-NEXT-ROWS: expected 1 inserted row, actual rows="
                + affectedRows, error.getMessage());
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testFinishRework_movesOnlyBatchToPendingRecheckAndPreservesReportedCost() {
        Map<String, Object> existingCustomData = new HashMap<>();
        existingCustomData.put("source", "existing");
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .costAmount(new BigDecimal("88.50"))
                .feeDate(java.time.LocalDate.now().plusDays(2))
                .customData(existingCustomData)
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        Map<String, Object> mergedCustomData = new HashMap<>();
        mergedCustomData.put("source", "request");
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setFeeDate(rework.getFeeDate().plusDays(1));
        reqVO.setCustomData(mergedCustomData);
        reqVO.setAttachmentUrls(Collections.singletonList("finished.png"));
        reqVO.setRemark("返修完成");

        projectReworkService.finishRework(200L, 30L, reqVO);

        InOrder inOrder = inOrder(projectReworkRecordMapper, projectCustomIndexService,
                projectStatsService, projectOperationLogService);
        ArgumentCaptor<ProjectReworkRecordDO> reworkCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        inOrder.verify(projectReworkRecordMapper).updateById(reworkCaptor.capture());
        ProjectReworkRecordDO updated = reworkCaptor.getValue();
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), updated.getStatus());
        assertNull(updated.getCostAmount());
        assertNull(updated.getFeeDate());
        assertNotNull(updated.getFinishTime());
        assertSame(mergedCustomData, updated.getCustomData());
        assertEquals(Collections.singletonList("finished.png"), updated.getAttachmentUrls());
        inOrder.verify(projectCustomIndexService).refreshIndex(
                eq("project_rework_record"), eq(200L), same(mergedCustomData));
        inOrder.verify(projectStatsService).recalculateAll(eq(10L));
        verify(projectFulfillmentProgressService).reconcileAfterRework(eq(10L), eq(30L));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_rework_record", log.getObjectCode());
        assertEquals(200L, log.getBizId());
        assertEquals(10L, log.getProjectId());
        assertEquals("rework_finish", log.getActionType());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(),
                log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(),
                log.getAfterSnapshot().get("status"));
        assertEquals(rework.getCostAmount(), log.getAfterSnapshot().get("costAmount"));
        assertEquals(rework.getFeeDate(), log.getAfterSnapshot().get("feeDate"));
        assertEquals(Collections.singletonList("finished.png"), log.getAfterSnapshot().get("attachmentUrls"));
        assertEquals("返修完成", log.getRemark());
    }

    @Test
    void testFinishRework_remarkAtMaxLengthAllowed() {
        String remark = String.join("", Collections.nCopies(500, "\uD83D\uDD27"));
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setRemark("  " + remark + "  ");

        projectReworkService.finishRework(200L, 30L, reqVO);

        ArgumentCaptor<ProjectReworkRecordDO> reworkCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(projectReworkRecordMapper).updateById(reworkCaptor.capture());
        assertEquals(remark, reworkCaptor.getValue().getRemark());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(remark, logCaptor.getValue().getReason());
        assertEquals(remark, logCaptor.getValue().getRemark());
    }

    @Test
    void testFinishRework_longRemarkFailsBeforeLookup() {
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setRemark("  " + String.join("", Collections.nCopies(501, "\uD83D\uDD27")) + "  ");

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, reqVO));
        assertEquals(REWORK_STATUS_INVALID.getCode(), error.getCode());
        assertEquals("返工完成失败：返修完成备注不能超过 500 个字符", error.getMessage());

        verify(projectReworkRecordMapper, never()).selectByIdForUpdate(any());
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "0", "88.50"})
    void testFinishRework_anySuppliedCostFailsBeforeLookupAndSideEffects(String amount) {
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setCostAmount(new BigDecimal(amount));

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, reqVO));

        assertEquals(REWORK_STATUS_INVALID.getCode(), error.getCode());
        assertTrue(error.getMessage().startsWith("返工完成失败："));
        assertTrue(error.getMessage().contains("逐月"));
        verify(projectReworkRecordMapper, never()).selectByIdForUpdate(any());
        verify(projectReworkRecordMapper, never()).updateById(any(ProjectReworkRecordDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectStatsService, never()).recalculateAll(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_updateZeroFailsBeforeSideEffects() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(0);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));

        assertTrue(error.getMessage().startsWith("返工完成失败："));
        assertFalse(error.getMessage().contains("Failed to finish rework"));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_updateTwoRowsFailsBeforeSideEffects() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(2);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));

        assertTrue(error.getMessage().startsWith("返工完成失败："));
        assertFalse(error.getMessage().contains("Failed to finish rework"));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L})
    void testFinishRework_missingOperationAuditIdFailsExplicitly(Long auditId) {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        when(projectOperationLogService.createOperationLog(any(ProjectOperationLogCreateReqDTO.class)))
                .thenReturn(auditId);

        ServiceException actual = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));

        assertTrue(actual.getMessage().startsWith("返工完成失败："));
        verify(projectStatsService).recalculateAll(10L);
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_statsFailureDoesNotWriteSuccessLog() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        IllegalStateException expected = new IllegalStateException("project stats refresh failed");
        doThrow(expected).when(projectStatsService).recalculateAll(eq(10L));

        ServiceException actual = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));

        assertTrue(actual.getMessage().startsWith("返工完成失败："));
        assertFalse(actual.getMessage().contains(expected.getMessage()));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_logFailurePropagates() {
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        IllegalStateException expected = new IllegalStateException("operation log failed");
        doThrow(expected).when(projectOperationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        ServiceException actual = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));

        assertTrue(actual.getMessage().startsWith("返工完成失败："));
        assertFalse(actual.getMessage().contains(expected.getMessage()));
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_snapshotPreservesHighPrecisionAndImmutableLeaves() {
        BigDecimal highPrecision = new BigDecimal("12345678901234567890.123456789012345678901234567890");
        LocalDateTime timestamp = LocalDateTime.of(2026, 7, 17, 14, 30, 45, 123456789);
        Map<String, Object> customData = new HashMap<>();
        customData.put("amount", highPrecision);
        customData.put("timestamp", timestamp);
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setCustomData(customData);

        projectReworkService.finishRework(200L, 30L, reqVO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<?, ?> snapshotCustomData =
                (Map<?, ?>) logCaptor.getValue().getAfterSnapshot().get("customData");
        assertSame(highPrecision, snapshotCustomData.get("amount"));
        assertEquals(highPrecision.scale(), ((BigDecimal) snapshotCustomData.get("amount")).scale());
        assertSame(timestamp, snapshotCustomData.get("timestamp"));
    }

    @Test
    void testFinishRework_snapshotRecursivelyCopiesNestedContainers() {
        Map<String, Object> nestedMap = new HashMap<>();
        nestedMap.put("stage", "before");
        List<Object> nestedList = new ArrayList<>();
        nestedList.add(nestedMap);
        Set<String> nestedSet = new LinkedHashSet<>();
        nestedSet.add("before");
        String[] nestedArray = new String[] {"before"};
        Map<String, Object> customData = new HashMap<>();
        customData.put("list", nestedList);
        customData.put("set", nestedSet);
        customData.put("array", nestedArray);
        List<String> attachmentUrls = new ArrayList<>(Collections.singletonList("before.png"));
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setCustomData(customData);
        reqVO.setAttachmentUrls(attachmentUrls);

        projectReworkService.finishRework(200L, 30L, reqVO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<?, ?> snapshotCustomData =
                (Map<?, ?>) logCaptor.getValue().getAfterSnapshot().get("customData");
        nestedMap.put("stage", "mutated");
        nestedList.add("mutated");
        nestedSet.add("mutated");
        nestedArray[0] = "mutated";
        attachmentUrls.add("mutated.png");
        List<?> copiedList = (List<?>) snapshotCustomData.get("list");
        assertNotSame(nestedList, copiedList);
        assertEquals(1, copiedList.size());
        assertEquals("before", ((Map<?, ?>) copiedList.get(0)).get("stage"));
        assertTrue(snapshotCustomData.get("set") instanceof Set);
        assertEquals(Collections.singleton("before"), snapshotCustomData.get("set"));
        assertTrue(snapshotCustomData.get("array").getClass().isArray());
        assertEquals("before", ((String[]) snapshotCustomData.get("array"))[0]);
        assertEquals(Collections.singletonList("before.png"),
                logCaptor.getValue().getAfterSnapshot().get("attachmentUrls"));
    }

    @Test
    void testFinishRework_cyclicCustomDataFailsBeforeUpdate() {
        Map<String, Object> cyclicCustomData = new HashMap<>();
        cyclicCustomData.put("self", cyclicCustomData);
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setCustomData(cyclicCustomData);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, reqVO));

        assertTrue(error.getMessage().startsWith("返工完成失败："));
        assertFalse(error.getMessage().contains("Cyclic customData container"));
        verify(projectReworkRecordMapper, never()).updateById(any(ProjectReworkRecordDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_unsupportedMutableCustomDataFailsBeforeUpdate() {
        Map<String, Object> customData = new HashMap<>();
        customData.put("mutable", new StringBuilder("value"));
        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .id(200L)
                .projectId(10L)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(rework);
        ProjectReworkFinishReqVO reqVO = finishRequest();
        reqVO.setCustomData(customData);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, reqVO));

        assertTrue(error.getMessage().startsWith("返工完成失败："));
        assertFalse(error.getMessage().contains("java.lang.StringBuilder"));
        verify(projectReworkRecordMapper, never()).updateById(any(ProjectReworkRecordDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testFinishRework_statusInvalid() {
        when(projectReworkRecordMapper.selectByIdForUpdate(eq(200L))).thenReturn(ProjectReworkRecordDO.builder()
                .id(200L)
                .status(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus())
                .build());

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectReworkService.finishRework(200L, 30L, finishRequest()));
        assertEquals(REWORK_STATUS_INVALID.getCode(), error.getCode());
        assertEquals("返工完成失败：" + REWORK_STATUS_INVALID.getMsg(), error.getMessage());
    }

    private ProjectReworkFinishReqVO finishRequest() {
        return new ProjectReworkFinishReqVO();
    }

    @Test
    void testValidateReworkRecord_notExists() {
        assertServiceException(() -> projectReworkService.validateReworkRecord(200L), REWORK_RECORD_NOT_EXISTS);
    }

    @Test
    void testGetReworkRecordPage() {
        ProjectReworkPageReqVO pageReqVO = new ProjectReworkPageReqVO();
        PageResult<ProjectReworkRecordDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectReworkRecordDO.builder().id(200L).build()), 1L);
        when(projectReworkRecordMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectReworkRecordDO> result = projectReworkService.getReworkRecordPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private void assertCompletedRoundAndNext(ProjectReworkRecordDO sourceRework,
            ProjectAcceptanceRecordDO acceptance, ProjectReworkStatusEnum completedStatus,
            ProjectReworkStatusEnum nextStatus, String expectedReworkNo) {
        InOrder order = inOrder(projectReworkRecordMapper, projectCustomIndexService);
        ArgumentCaptor<ProjectReworkRecordDO> updateCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        order.verify(projectReworkRecordMapper).updateById(updateCaptor.capture());
        assertEquals(completedStatus.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals(acceptance.getId(), updateCaptor.getValue().getVerifyAcceptanceId());

        ArgumentCaptor<ProjectReworkRecordDO> insertCaptor = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        order.verify(projectReworkRecordMapper).insert(insertCaptor.capture());
        ProjectReworkRecordDO next = insertCaptor.getValue();
        assertEquals(sourceRework.getRoundNo() + 1, next.getRoundNo());
        assertEquals(acceptance.getId(), next.getAcceptanceId());
        assertEquals(nextStatus.getStatus(), next.getStatus());
        assertEquals(expectedReworkNo, next.getReworkNo());
        order.verify(projectCustomIndexService).refreshIndex(
                eq("project_rework_record"), eq(next.getId()),
                org.mockito.ArgumentMatchers.isNull());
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

    private ProjectAcceptanceRecordDO reinspectionRecord(Long id, String qualifiedQty, String unqualifiedQty) {
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .projectId(10L)
                .acceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .sourceAcceptanceId(100L)
                .reworkId(200L)
                .qualifiedQty(new BigDecimal(qualifiedQty))
                .unqualifiedQty(new BigDecimal(unqualifiedQty))
                .build();
    }

    private ProjectAcceptanceRecordDO acceptanceRecord(Long id) {
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .acceptanceNo("YS-" + id)
                .projectId(10L)
                .status(ProjectAcceptanceStatusEnum.UNQUALIFIED.getStatus())
                .result(ProjectAcceptanceResultEnum.UNQUALIFIED.getResult())
                .build();
    }

    private ProjectAcceptanceSaveReqVO acceptanceReq() {
        ProjectAcceptanceSaveReqVO reqVO = new ProjectAcceptanceSaveReqVO();
        reqVO.setAcceptanceNo("YS-001");
        reqVO.setProjectId(10L);
        reqVO.setBatchQty(new BigDecimal("1.0000"));
        reqVO.setAcceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType());
        reqVO.setQualifiedQty(BigDecimal.ZERO.setScale(4));
        reqVO.setUnqualifiedQty(new BigDecimal("1.0000"));
        reqVO.setRemark("初验不合格");
        reqVO.setReworkReason("初验不合格");
        reqVO.setReworkRequirement("继续返修");
        return reqVO;
    }

}
