package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectApplicationSubmittedEvent;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectMaterialRequisitionServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMaterialRequisitionServiceImpl projectMaterialRequisitionService;

    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Mock
    private ProjectMaterialMapper projectMaterialMapper;
    @Mock
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private BpmProcessInstanceApi processInstanceApi;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @BeforeEach
    void setUpProjectExists() {
        org.mockito.Mockito.lenient().when(projectBaseMapper.selectByIdForApplicationForUpdate(anyLong()))
                .thenReturn(ProjectBaseDO.builder().id(1L).build());
    }

    @Test
    void testCreateMaterialRequisition_success() {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-001");
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO requisition = invocation.getArgument(0);
            requisition.setId(100L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        Long requisitionId = projectMaterialRequisitionService.createMaterialRequisition(createReqVO);

        assertEquals(100L, requisitionId);
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).insert(requisitionCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
        assertEquals(1, requisitionCaptor.getValue().getVersionNo());
        assertEquals(Boolean.TRUE, requisitionCaptor.getValue().getLatestFlag());
        verify(projectCustomIndexService).refreshIndex(eq("project_material_requisition"), eq(100L),
                eq(createReqVO.getCustomData()));
        ArgumentCaptor<ProjectMaterialRequisitionItemDO> itemCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionItemDO.class);
        verify(projectMaterialRequisitionItemMapper).insert(itemCaptor.capture());
        assertEquals(100L, itemCaptor.getValue().getRequisitionId());
        assertBigDecimal("10.00", itemCaptor.getValue().getAmount());
    }

    @Test
    void testCancelMyMaterialRequisition_draftTransitionsAndLogs() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(300L)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(id).projectId(10L).approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                        .build());
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.cancelMyMaterialRequisition(300L, id, "  不再需要  ");

        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getApprovalStatus());
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        verifyNoInteractions(processInstanceApi, projectStockLedgerMapper);
    }

    @Test
    void testWithdrawMyMaterialRequisition_processingCancelsBpmAndTransitions() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(300L)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(id).projectId(10L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .processInstanceId("material-process").build());
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.withdrawMyMaterialRequisition(300L, id, "  改用其他物料  ");

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(300L), eq("material-process"), eq("改用其他物料"));
        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), updateCaptor.getValue().getApprovalStatus());
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        verifyNoInteractions(projectStockLedgerMapper);
    }

    @Test
    void testUpdateMyMaterialRequisition_preservesApplicantOwnership() {
        Long id = 100L;
        ProjectMaterialRequisitionDO existing = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(10L).applicantUserId(300L).applicantDeptId(40L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus()).versionNo(1).latestFlag(true).build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-UPDATED");
        updateReqVO.setId(id);
        updateReqVO.setApplicantUserId(999L);
        updateReqVO.setApplicantDeptId(888L);
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(300L)))
                .thenReturn(existing);
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(10L)))
                .thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectMaterialRequisitionMapper.selectByRequisitionNo(anyString())).thenReturn(null);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(0);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        projectMaterialRequisitionService.updateMyMaterialRequisition(300L, updateReqVO);

        ArgumentCaptor<ProjectMaterialRequisitionDO> captor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(captor.capture());
        assertEquals(300L, captor.getValue().getApplicantUserId());
        assertEquals(40L, captor.getValue().getApplicantDeptId());
    }

    @Test
    void testSubmitMaterialRequisition_whenAlreadyProcessingIsIdempotent() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("material-process").build());

        projectMaterialRequisitionService.submitMaterialRequisition(300L, id, null);

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectPlanApprovalGateService,
                applicationEventPublisher, projectOperationLogService);
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testCancelMaterialRequisition_nonDraftHasNoSideEffects() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(300L)))
                .thenReturn(ProjectMaterialRequisitionDO.builder().id(id)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .processInstanceId("material-process").build());

        assertServiceException(() -> projectMaterialRequisitionService.cancelMyMaterialRequisition(300L, id, "取消"),
                MATERIAL_REQUISITION_STATUS_INVALID);

        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(processInstanceApi, projectStockLedgerMapper, projectOperationLogService);
    }

    @Test
    void testWithdrawMaterialRequisition_bpmFailureHasNoBusinessSideEffects() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(300L)))
                .thenReturn(ProjectMaterialRequisitionDO.builder().id(id)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .processInstanceId("material-process").build());
        IllegalStateException failure = new IllegalStateException("BPM unavailable");
        doThrow(failure).when(processInstanceApi)
                .cancelProcessInstanceByAdmin(eq(300L), eq("material-process"), eq("撤回"));

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.withdrawMyMaterialRequisition(300L, id, "撤回"));
        assertSame(failure, actual);
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateMaterialRequisition_missingProjectStopsBeforeInsertAndIndex() {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-MISSING-PROJECT");
        createReqVO.setProjectId(901L);
        org.mockito.Mockito.when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectMaterialRequisitionService.createMaterialRequisition(createReqVO),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);

        verify(projectMaterialRequisitionMapper, never()).insert(any(ProjectMaterialRequisitionDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateMaterialRequisition_insertNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-INSERT-FAIL");
        when(projectMaterialRequisitionMapper.insert(any(ProjectMaterialRequisitionDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.createMaterialRequisition(createReqVO),
                "createMaterialRequisition.insertRequisition", actualRows, 1);

        verify(projectMaterialRequisitionItemMapper, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(projectMaterialMapper, projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateMaterialRequisition_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-BATCH-FAIL");
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO requisition = invocation.getArgument(0);
            requisition.setId(100L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.createMaterialRequisition(createReqVO),
                "createMaterialRequisition.insertItems", actualRows, 1);

        verify(projectMaterialRequisitionItemMapper).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testCreateMaterialRequisition_requisitionNoDuplicate() {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-DUP");
        when(projectMaterialRequisitionMapper.selectByRequisitionNo(eq("LL-DUP")))
                .thenReturn(new ProjectMaterialRequisitionDO());

        assertServiceException(() -> projectMaterialRequisitionService.createMaterialRequisition(createReqVO),
                MATERIAL_REQUISITION_NO_DUPLICATE);
    }

    @Test
    void testCreateMaterialRequisition_itemEmpty() {
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-EMPTY");
        createReqVO.setItems(Collections.emptyList());

        assertServiceException(() -> projectMaterialRequisitionService.createMaterialRequisition(createReqVO),
                MATERIAL_REQUISITION_ITEM_EMPTY);
    }

    @Test
    void testCreateMyMaterialRequisition_overwritesApplicantFromLoginContext() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectMaterialRequisitionSaveReqVO createReqVO = createReqVO("LL-MOBILE");
        createReqVO.setApplicantUserId(999L);
        createReqVO.setApplicantDeptId(888L);
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO requisition = invocation.getArgument(0);
            requisition.setId(100L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        Long requisitionId = projectMaterialRequisitionService.createMyMaterialRequisition(loginUserId, loginDeptId,
                createReqVO);

        assertEquals(100L, requisitionId);
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).insert(requisitionCaptor.capture());
        assertEquals(loginUserId, requisitionCaptor.getValue().getApplicantUserId());
        assertEquals(loginDeptId, requisitionCaptor.getValue().getApplicantDeptId());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
        verify(projectMaterialRequisitionItemMapper).insert(any(ProjectMaterialRequisitionItemDO.class));
    }

    @Test
    void testUpdateMaterialRequisition_successWhenDraft() {
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(100L).requisitionNo("LL-OLD").approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-NEW");
        updateReqVO.setId(dbRequisition.getId());
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(dbRequisition.getId()))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(dbRequisition.getId())))
                .thenReturn(Collections.singletonList(new ProjectMaterialRequisitionItemDO()));
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(dbRequisition.getId()))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));

        projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO);

        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        InOrder mapperOrder = inOrder(projectMaterialRequisitionMapper);
        mapperOrder.verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(100L));
        mapperOrder.verify(projectMaterialRequisitionMapper).selectByRequisitionNo(eq("LL-NEW"));
        mapperOrder.verify(projectMaterialRequisitionMapper).updateById(requisitionCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
        assertEquals(null, requisitionCaptor.getValue().getProcessInstanceId());
        verify(projectMaterialRequisitionItemMapper).deleteByRequisitionId(eq(100L));
        verify(projectMaterialRequisitionItemMapper).insert(any(ProjectMaterialRequisitionItemDO.class));
        verify(projectMaterialRequisitionMapper, never()).selectById(eq(100L));
        verify(projectCustomIndexService).refreshIndex(eq("project_material_requisition"), eq(100L),
                eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateMaterialRequisition_missingNewProjectStopsBeforeUpdateAndIndex() {
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(100L).projectId(200L).requisitionNo("LL-OLD")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus()).build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-NEW-PROJECT");
        updateReqVO.setId(100L);
        updateReqVO.setProjectId(901L);
        org.mockito.Mockito.when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(dbRequisition);
        org.mockito.Mockito.when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);

        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateMaterialRequisition_updateNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).requisitionNo("LL-OLD").approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-NEW");
        updateReqVO.setId(id);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO),
                "updateMaterialRequisition.updateRequisition", actualRows, 1);

        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectMaterialMapper, projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateMaterialRequisition_itemDeleteMismatchStopsBeforeInsertAndIndex(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).requisitionNo("LL-OLD").approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-NEW");
        updateReqVO.setId(id);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(new ProjectMaterialRequisitionItemDO()));
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO),
                "updateMaterialRequisition.deleteItems", actualRows, 1);

        verify(projectMaterialRequisitionItemMapper, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(projectMaterialMapper, projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateMaterialRequisition_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).requisitionNo("LL-OLD").approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-NEW");
        updateReqVO.setId(id);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(new ProjectMaterialRequisitionItemDO()));
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO),
                "updateMaterialRequisition.insertItems", actualRows, 1);

        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testUpdateMaterialRequisition_statusInvalid() {
        Long id = randomLongId();
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionSaveReqVO updateReqVO = createReqVO("LL-UPDATE");
        updateReqVO.setId(id);
        updateReqVO.setPlanApprovalId(99L);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);

        assertServiceException(() -> projectMaterialRequisitionService.updateMaterialRequisition(updateReqVO),
                MATERIAL_REQUISITION_STATUS_INVALID);
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testDeleteMaterialRequisition_successWhenDraft() {
        Long operatorUserId = 30L;
        Long id = randomLongId();
        Map<String, Object> customData = Collections.singletonMap("priority", "high");
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .rootApplyId(90L)
                .parentApplyId(91L)
                .versionNo(2)
                .latestFlag(true)
                .requisitionNo("LL-DELETE")
                .projectId(200L)
                .planApprovalId(210L)
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .reason("Repair use")
                .processInstanceId(null)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .aiRiskLevel("medium")
                .customData(customData)
                .build();
        ProjectMaterialRequisitionItemDO dbItem = ProjectMaterialRequisitionItemDO.builder()
                .id(300L)
                .requisitionId(id)
                .materialId(10L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .remark("Hydraulic oil")
                .build();
        List<ProjectMaterialRequisitionItemDO> dbItems = Collections.singletonList(dbItem);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id))).thenReturn(dbItems);
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(1);
        when(projectMaterialRequisitionMapper.deleteById(eq(id))).thenReturn(1);

        projectMaterialRequisitionService.deleteMaterialRequisition(operatorUserId, id);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectMaterialRequisitionMapper, projectMaterialRequisitionItemMapper,
                projectCustomIndexService, projectOperationLogService);
        order.verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        order.verify(projectMaterialRequisitionItemMapper).selectListByRequisitionId(eq(id));
        order.verify(projectMaterialRequisitionItemMapper).deleteByRequisitionId(eq(id));
        order.verify(projectMaterialRequisitionMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq("project_material_requisition"), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectMaterialRequisitionMapper, never()).selectById(eq(id));

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_material_requisition", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("material_requisition_delete", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(materialRequisitionSnapshot(dbRequisition, dbItems), log.getBeforeSnapshot());
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("deleted"));
    }

    @Test
    void testDeleteMaterialRequisition_lockedNonDraftRejectedWithoutWriteSideEffects() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("process-1")
                .build());

        assertServiceException(() -> projectMaterialRequisitionService.deleteMaterialRequisition(30L, id),
                MATERIAL_REQUISITION_STATUS_INVALID);

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        verify(projectMaterialRequisitionMapper, never()).selectById(eq(id));
        verify(projectMaterialRequisitionItemMapper, never()).selectListByRequisitionId(any());
        verify(projectMaterialRequisitionItemMapper, never()).deleteByRequisitionId(any());
        verify(projectMaterialRequisitionMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(anyString(), any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteMaterialRequisition_itemDeleteMismatchStopsBeforeMainDeleteAndLog(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectMaterialRequisitionItemDO.builder().id(300L).build()));
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.deleteMaterialRequisition(30L, id),
                "deleteMaterialRequisition.deleteItems", actualRows, 1);

        verify(projectMaterialRequisitionMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(anyString(), any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteMaterialRequisition_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build());
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialRequisitionItemMapper.deleteByRequisitionId(eq(id))).thenReturn(0);
        when(projectMaterialRequisitionMapper.deleteById(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.deleteMaterialRequisition(30L, id),
                "deleteMaterialRequisition.deleteRequisition", actualRows, 1);

        verify(projectCustomIndexService, never()).deleteIndex(anyString(), any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testApproveMaterialRequisition_successDeductsStockAndWritesLedger() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.approveMaterialRequisition(id);

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        verify(projectMaterialRequisitionMapper, never()).selectById(eq(id));
        ArgumentCaptor<ProjectMaterialDO> materialCaptor = ArgumentCaptor.forClass(ProjectMaterialDO.class);
        verify(projectMaterialMapper).updateById(materialCaptor.capture());
        assertBigDecimal("7.0000", materialCaptor.getValue().getCurrentStock());
        assertBigDecimal("7.0000", materialCaptor.getValue().getAvailableStock());
        ArgumentCaptor<ProjectStockLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(projectStockLedgerMapper).insert(ledgerCaptor.capture());
        assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION, ledgerCaptor.getValue().getBizType());
        assertEquals(id, ledgerCaptor.getValue().getBizId());
        assertEquals(item.getId(), ledgerCaptor.getValue().getBizItemId());
        assertEquals("project_material_requisition:100:300", ledgerCaptor.getValue().getIdempotencyKey());
        assertBigDecimal("-3.0000", ledgerCaptor.getValue().getChangeQty());
        assertBigDecimal("10.0000", ledgerCaptor.getValue().getBeforeQty());
        assertBigDecimal("7.0000", ledgerCaptor.getValue().getAfterQty());
        assertEquals("out", ledgerCaptor.getValue().getDirection());
        assertNotNull(ledgerCaptor.getValue().getCreateTime());
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(requisitionCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
    }

    @Test
    void testApproveMaterialRequisition_approvedWithoutLedgerStillDeductsStock() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.approveMaterialRequisition(id);

        verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(requisitionCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
    }

    @Test
    void testApproveMaterialRequisition_locksMaterialsInStableMaterialIdOrder() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO material20 = ProjectMaterialRequisitionItemDO.builder()
                .id(302L).requisitionId(id).materialId(20L).qty(BigDecimal.ONE).build();
        ProjectMaterialRequisitionItemDO material10 = ProjectMaterialRequisitionItemDO.builder()
                .id(301L).requisitionId(id).materialId(10L).qty(BigDecimal.ONE).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Arrays.asList(material20, material10));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.selectByIdForUpdate(eq(20L))).thenReturn(material(20L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.approveMaterialRequisition(id);

        InOrder lockOrder = inOrder(projectMaterialMapper);
        lockOrder.verify(projectMaterialMapper).selectByIdForUpdate(eq(10L));
        lockOrder.verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        lockOrder.verify(projectMaterialMapper).selectByIdForUpdate(eq(20L));
        lockOrder.verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApproveMaterialRequisition_materialUpdateNonSingleStopsBeforeLedgerAndFinalStatus(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.approveMaterialRequisition(id),
                "approveMaterialRequisition.updateMaterial", actualRows, 1);

        verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApproveMaterialRequisition_ledgerInsertNonSingleStopsBeforeFinalStatus(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.approveMaterialRequisition(id),
                "approveMaterialRequisition.insertStockLedger", actualRows, 1);

        verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApproveMaterialRequisition_finalStatusUpdateNonSingleThrows(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.approveMaterialRequisition(id),
                "approveMaterialRequisition.confirmStatus", actualRows, 1);

        verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testApproveMaterialRequisition_stockNotEnough() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L)
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("2.00")).amount(new BigDecimal("6.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());
        when(projectMaterialMapper.selectByIdForUpdate(eq(10L))).thenReturn(material(10L, "2.0000"));

        assertServiceException(() -> projectMaterialRequisitionService.approveMaterialRequisition(id),
                MATERIAL_STOCK_NOT_ENOUGH);
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testApproveMaterialRequisition_alreadyApprovedWithLedgerConvergesToConfirmed() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.singletonList(ProjectStockLedgerDO.builder()
                        .materialId(10L).bizItemId(300L).build()));
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.approveMaterialRequisition(id);

        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(requisitionCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), requisitionCaptor.getValue().getApprovalStatus());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApproveMaterialRequisition_existingLedgerStatusRepairUpdateNonSingleThrows(int actualRows) {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.singletonList(new ProjectStockLedgerDO()));
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.approveMaterialRequisition(id),
                "approveMaterialRequisition.repairStatus", actualRows, 1);

        verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectMaterialMapper);
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testApproveMaterialRequisition_partialExistingLedgersFailsBeforeAnyWrite() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build();
        ProjectMaterialRequisitionItemDO item10 = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L).build();
        ProjectMaterialRequisitionItemDO item20 = ProjectMaterialRequisitionItemDO.builder()
                .id(301L).requisitionId(id).materialId(20L).build();
        ProjectStockLedgerDO existingLedger = ProjectStockLedgerDO.builder()
                .materialId(10L).bizItemId(300L).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.singletonList(existingLedger));
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Arrays.asList(item10, item20));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.approveMaterialRequisition(id));

        assertTrue(failure.getMessage().contains("incomplete or inconsistent stock ledgers"));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testApproveMaterialRequisition_alreadyConfirmedWithLedgerKeepsConfirmed() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.singletonList(new ProjectStockLedgerDO()));
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));

        projectMaterialRequisitionService.approveMaterialRequisition(id);

        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testApproveMaterialRequisition_materialNotExists() {
        Long id = 100L;
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id).projectId(200L).approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus()).build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(300L).requisitionId(id).materialId(10L).qty(new BigDecimal("3.0000")).build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectStockLedgerMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(id)))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectMaterialRequisitionService.approveMaterialRequisition(id), MATERIAL_NOT_EXISTS);
    }

    @Test
    void testGetMaterialRequisitionPage() {
        ProjectMaterialRequisitionPageReqVO pageReqVO = new ProjectMaterialRequisitionPageReqVO();
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder().id(100L).build();
        PageResult<ProjectMaterialRequisitionDO> pageResult = new PageResult<>(Collections.singletonList(requisition), 1L);
        when(projectMaterialRequisitionMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectMaterialRequisitionDO> result =
                projectMaterialRequisitionService.getMaterialRequisitionPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testGetMyMaterialRequisitionPage_forcesLoginUser() {
        Long loginUserId = 30L;
        ProjectMaterialRequisitionPageReqVO pageReqVO = new ProjectMaterialRequisitionPageReqVO();
        pageReqVO.setApplicantUserId(999L);
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(100L)
                .applicantUserId(loginUserId)
                .build();
        PageResult<ProjectMaterialRequisitionDO> pageResult = new PageResult<>(Collections.singletonList(requisition),
                1L);
        when(projectMaterialRequisitionMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectMaterialRequisitionDO> result =
                projectMaterialRequisitionService.getMyMaterialRequisitionPage(loginUserId, pageReqVO);

        assertPojoEquals(pageResult, result);
        assertEquals(loginUserId, pageReqVO.getApplicantUserId());
    }

    @Test
    void testGetMyMaterialRequisition_notExistsWhenNotOwned() {
        assertServiceException(() -> projectMaterialRequisitionService.getMyMaterialRequisition(30L, 100L),
                MATERIAL_REQUISITION_NOT_EXISTS);
    }

    @Test
    void testSubmitMyMaterialRequisition_usesOwnedDraft() {
        Long loginUserId = 30L;
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-MOBILE")
                .projectId(20L)
                .applicantUserId(loginUserId)
                .applicantDeptId(40L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(200L)
                .requisitionId(id)
                .materialId(10L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId)))
                .thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("mobile_material_flow");
        when(processInstanceApi.createProcessInstance(eq(loginUserId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-mobile");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.submitMyMaterialRequisition(loginUserId, id, null);

        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals("process-mobile", updateCaptor.getValue().getProcessInstanceId());
        verify(projectMaterialRequisitionMapper).selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId));
        verify(projectMaterialRequisitionMapper, never()).selectByIdAndApplicantUserId(eq(id), eq(loginUserId));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService, times(1)).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_material_requisition", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(20L, log.getProjectId());
        assertEquals("material_requisition_submit", log.getActionType());
        assertEquals(loginUserId, log.getOperatorUserId());
        assertEquals(id, log.getBeforeSnapshot().get("id"));
        assertEquals("LL-MOBILE", log.getBeforeSnapshot().get("requisitionNo"));
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(),
                log.getBeforeSnapshot().get("approvalStatus"));
        assertTrue(log.getBeforeSnapshot().containsKey("processInstanceId"));
        assertEquals(null, log.getBeforeSnapshot().get("processInstanceId"));
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals("LL-MOBILE", log.getAfterSnapshot().get("requisitionNo"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("approvalStatus"));
        assertEquals("process-mobile", log.getAfterSnapshot().get("processInstanceId"));
    }

    @Test
    void testGetMaterialRequisitionVersionChain_usesRootIdFromAnyVersion() {
        ProjectMaterialRequisitionDO child = ProjectMaterialRequisitionDO.builder()
                .id(200L)
                .rootApplyId(100L)
                .parentApplyId(100L)
                .versionNo(2)
                .latestFlag(true)
                .build();
        ProjectMaterialRequisitionDO root = ProjectMaterialRequisitionDO.builder()
                .id(100L)
                .versionNo(1)
                .latestFlag(false)
                .build();
        when(projectMaterialRequisitionMapper.selectById(eq(200L))).thenReturn(child);
        when(projectMaterialRequisitionMapper.selectVersionChain(eq(100L))).thenReturn(Arrays.asList(child, root));

        List<ProjectMaterialRequisitionDO> result =
                projectMaterialRequisitionService.getMaterialRequisitionVersionChain(200L);

        assertEquals(2, result.size());
        assertEquals(200L, result.get(0).getId());
        assertEquals(100L, result.get(1).getId());
        verify(projectMaterialRequisitionMapper).selectVersionChain(eq(100L));
    }

    @Test
    void testGetMaterialRequisition_notExists() {
        Long id = randomLongId();

        assertServiceException(() -> projectMaterialRequisitionService.validateMaterialRequisition(id),
                MATERIAL_REQUISITION_NOT_EXISTS);
    }

    @Test
    void testGetMaterialRequisitionVersionChain_notExists() {
        Long id = randomLongId();

        assertServiceException(() -> projectMaterialRequisitionService.getMaterialRequisitionVersionChain(id),
                MATERIAL_REQUISITION_NOT_EXISTS);
    }

    @Test
    void testSubmitMaterialRequisition_nullBusinessReasonCreatesProcessAndMarksProcessing() {
        Long userId = 300L;
        Long id = 100L;
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(400L));
        List<String> customTags = new ArrayList<>(Collections.singletonList("urgent"));
        Map<String, Object> nestedCustomData = new LinkedHashMap<>();
        nestedCustomData.put("tags", customTags);
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("metadata", nestedCustomData);
        Map<String, Object> expectedNestedCustomData = new LinkedHashMap<>();
        expectedNestedCustomData.put("tags", Collections.singletonList("urgent"));
        Map<String, Object> expectedCustomData = new LinkedHashMap<>();
        expectedCustomData.put("metadata", expectedNestedCustomData);
        ProjectMaterialRequisitionDO dbRequisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .applicantDeptId(500L)
                .reason(null)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .versionNo(1)
                .latestFlag(true)
                .aiRiskLevel("low")
                .customData(customData)
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(600L)
                .requisitionId(id)
                .materialId(10L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(dbRequisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.submitMaterialRequisition(userId, id, assignees);

        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(userId), processCaptor.capture());
        assertEquals("custom_material_flow", processCaptor.getValue().getProcessDefinitionKey());
        assertEquals(String.valueOf(id), processCaptor.getValue().getBusinessKey());
        assertEquals(assignees, processCaptor.getValue().getStartUserSelectAssignees());
        assertEquals(id, processCaptor.getValue().getVariables().get("materialRequisitionId"));
        assertEquals(200L, processCaptor.getValue().getVariables().get("projectId"));
        assertEquals(1, processCaptor.getValue().getVariables().get("itemCount"));
        assertEquals(new BigDecimal("10.00"), processCaptor.getValue().getVariables().get("totalAmount"));
        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals("process-1", updateCaptor.getValue().getProcessInstanceId());
        ArgumentCaptor<ProjectApplicationSubmittedEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectApplicationSubmittedEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION, eventCaptor.getValue().getBizType());
        assertEquals(id, eventCaptor.getValue().getBizId());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(processInstanceApi, projectMaterialRequisitionMapper,
                projectOperationLogService);
        order.verify(processInstanceApi).createProcessInstance(eq(userId),
                any(BpmProcessInstanceCreateReqDTO.class));
        order.verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        customTags.add("mutated");
        nestedCustomData.put("owner", "changed");
        customData.put("newField", "changed");
        assertEquals("project_material_requisition", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("material_requisition_submit", log.getActionType());
        assertEquals(userId, log.getOperatorUserId());
        assertEquals(id, log.getBeforeSnapshot().get("id"));
        assertEquals("LL-001", log.getBeforeSnapshot().get("requisitionNo"));
        assertEquals(200L, log.getBeforeSnapshot().get("projectId"));
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(),
                log.getBeforeSnapshot().get("approvalStatus"));
        assertTrue(log.getBeforeSnapshot().containsKey("processInstanceId"));
        assertEquals(null, log.getBeforeSnapshot().get("processInstanceId"));
        assertTrue(log.getBeforeSnapshot().containsKey("reason"));
        assertEquals(null, log.getBeforeSnapshot().get("reason"));
        assertEquals(1, log.getBeforeSnapshot().get("versionNo"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("latestFlag"));
        assertEquals(expectedCustomData, log.getBeforeSnapshot().get("customData"));
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals("LL-001", log.getAfterSnapshot().get("requisitionNo"));
        assertEquals(200L, log.getAfterSnapshot().get("projectId"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("approvalStatus"));
        assertEquals("process-1", log.getAfterSnapshot().get("processInstanceId"));
        assertTrue(log.getAfterSnapshot().containsKey("reason"));
        assertEquals(null, log.getAfterSnapshot().get("reason"));
        assertEquals(1, log.getAfterSnapshot().get("versionNo"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("latestFlag"));
        assertEquals(expectedCustomData, log.getAfterSnapshot().get("customData"));
    }

    @Test
    void testSubmitMaterialRequisition_snapshotPreservesBigDecimalAndTimeLeaves() {
        Long userId = 300L;
        Long id = 100L;
        BigDecimal preciseAmount = new BigDecimal("12345678901234567890.12345678901234567890");
        LocalDateTime timestamp = LocalDateTime.of(2026, 7, 17, 14, 30, 45, 123456789);
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("amount", preciseAmount);
        customData.put("timestamp", timestamp);
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .customData(customData)
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(600L)
                .requisitionId(id)
                .materialId(10L)
                .qty(BigDecimal.ONE)
                .amount(BigDecimal.ONE)
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.submitMaterialRequisition(userId, id, null);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<?, ?> beforeCustomData = (Map<?, ?>) logCaptor.getValue().getBeforeSnapshot().get("customData");
        Map<?, ?> afterCustomData = (Map<?, ?>) logCaptor.getValue().getAfterSnapshot().get("customData");
        assertSame(preciseAmount, beforeCustomData.get("amount"));
        assertSame(timestamp, beforeCustomData.get("timestamp"));
        assertSame(preciseAmount, afterCustomData.get("amount"));
        assertSame(timestamp, afterCustomData.get("timestamp"));
    }

    @Test
    void testSubmitMaterialRequisition_longBusinessReasonStaysInSnapshotNotLogReason() {
        Long userId = 300L;
        Long id = 100L;
        String businessReason = businessReason(501);
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .applicantDeptId(500L)
                .reason(businessReason)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(600L)
                .requisitionId(id)
                .materialId(10L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectMaterialRequisitionService.submitMaterialRequisition(userId, id, null);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(null, log.getReason());
        assertEquals(businessReason, log.getBeforeSnapshot().get("reason"));
        assertEquals(businessReason, log.getAfterSnapshot().get("reason"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testSubmitMaterialRequisition_statusUpdateNonSingleFailsBeforeEventAndSuccessLog(int actualRows) {
        Long userId = 300L;
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(600L)
                .requisitionId(id)
                .materialId(10L)
                .qty(BigDecimal.ONE)
                .amount(BigDecimal.ONE)
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.submitMaterialRequisition(userId, id, null),
                "submitMaterialRequisition.updateStatus", actualRows, 1);

        verify(processInstanceApi).createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(applicationEventPublisher, projectOperationLogService);
    }

    @Test
    void testSubmitMaterialRequisition_operationLogFailurePropagates() {
        Long userId = 300L;
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(600L)
                .requisitionId(id)
                .materialId(10L)
                .qty(BigDecimal.ONE)
                .amount(BigDecimal.ONE)
                .build();
        IllegalStateException logFailure = new IllegalStateException("operation log unavailable");
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        doThrow(logFailure).when(projectOperationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.submitMaterialRequisition(userId, id, null));

        assertSame(logFailure, actual);
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitMaterialRequisition_businessReasonOver1000FailsBeforeDetailQueryAndSideEffects() {
        Long userId = 300L;
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .reason(businessReason(1001))
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);

        assertThrows(IllegalArgumentException.class,
                () -> projectMaterialRequisitionService.submitMaterialRequisition(userId, id, null));

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        verifyNoMoreInteractions(projectMaterialRequisitionMapper);
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectPlanApprovalGateService,
                processInstanceApi, projectApplicationProcessConfigService, applicationEventPublisher,
                projectOperationLogService);
    }

    @Test
    void testSubmitMaterialRequisition_invalidPlanFailsBeforeSideEffects() {
        Long id = 100L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(200L)
                .planApprovalId(300L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectMaterialRequisitionItemDO.builder()
                        .requisitionId(id)
                        .materialId(10L)
                        .qty(BigDecimal.ONE)
                        .build()));
        doThrow(exception(PLAN_APPROVAL_STATUS_INVALID)).when(projectPlanApprovalGateService)
                .validateApprovedPlan(eq(200L), eq(300L));

        assertServiceException(() -> projectMaterialRequisitionService.submitMaterialRequisition(400L, id, null),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
    }

    @Test
    void testSubmitMaterialRequisition_lockedDuplicateFailsBeforeSideEffects() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build());

        assertServiceException(() -> projectMaterialRequisitionService.submitMaterialRequisition(300L, id, null),
                MATERIAL_REQUISITION_STATUS_INVALID);

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(id));
        verify(projectMaterialRequisitionMapper, never()).selectById(eq(id));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectPlanApprovalGateService,
                processInstanceApi, projectApplicationProcessConfigService, applicationEventPublisher,
                projectOperationLogService);
    }

    @Test
    void testSubmitMaterialRequisition_submittedVersionCannotStartSecondProcess() {
        Long id = 100L;
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .processInstanceId("process-old")
                .build());

        assertServiceException(() -> projectMaterialRequisitionService.submitMaterialRequisition(300L, id, null),
                MATERIAL_REQUISITION_STATUS_INVALID);
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testChangeMaterialRequisition_processingCreatesNewVersionAndCancelsOldProcess() {
        Long userId = 300L;
        Long oldId = 100L;
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(400L));
        List<String> sourceTags = new ArrayList<>(Collections.singletonList("normal"));
        Map<String, Object> sourceNestedCustomData = new LinkedHashMap<>();
        sourceNestedCustomData.put("tags", sourceTags);
        Map<String, Object> sourceCustomData = new LinkedHashMap<>();
        sourceCustomData.put("metadata", sourceNestedCustomData);
        Map<String, Object> expectedSourceNestedCustomData = new LinkedHashMap<>();
        expectedSourceNestedCustomData.put("tags", Collections.singletonList("normal"));
        Map<String, Object> expectedSourceCustomData = new LinkedHashMap<>();
        expectedSourceCustomData.put("metadata", expectedSourceNestedCustomData);
        List<String> successorTags = new ArrayList<>(Collections.singletonList("high"));
        Map<String, Object> successorNestedCustomData = new LinkedHashMap<>();
        successorNestedCustomData.put("tags", successorTags);
        Map<String, Object> successorCustomData = new LinkedHashMap<>();
        successorCustomData.put("metadata", successorNestedCustomData);
        Map<String, Object> expectedSuccessorNestedCustomData = new LinkedHashMap<>();
        expectedSuccessorNestedCustomData.put("tags", Collections.singletonList("high"));
        Map<String, Object> expectedSuccessorCustomData = new LinkedHashMap<>();
        expectedSuccessorCustomData.put("metadata", expectedSuccessorNestedCustomData);
        ProjectMaterialRequisitionDO oldRequisition = ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .rootApplyId(oldId)
                .parentApplyId(null)
                .requisitionNo("LL-001")
                .projectId(200L)
                .planApprovalId(250L)
                .applicantUserId(userId)
                .applicantDeptId(500L)
                .reason("Original repair use")
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .aiRiskLevel("low")
                .customData(sourceCustomData)
                .build();
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        changeReqVO.setPlanApprovalId(300L);
        changeReqVO.setAiRiskLevel("high");
        changeReqVO.setCustomData(successorCustomData);
        changeReqVO.getItems().get(0).setRemark("Urgent replacement");
        changeReqVO.setStartUserSelectAssignees(assignees);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldRequisition);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        Long newId = projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO);

        assertEquals(200L, newId);
        ArgumentCaptor<ProjectMaterialRequisitionDO> insertCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).insert(insertCaptor.capture());
        assertEquals("LL-002", insertCaptor.getValue().getRequisitionNo());
        assertEquals(oldId, insertCaptor.getValue().getRootApplyId());
        assertEquals(oldId, insertCaptor.getValue().getParentApplyId());
        assertEquals(2, insertCaptor.getValue().getVersionNo());
        assertEquals(Boolean.TRUE, insertCaptor.getValue().getLatestFlag());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), insertCaptor.getValue().getApprovalStatus());
        assertEquals(300L, insertCaptor.getValue().getPlanApprovalId());
        verify(projectCustomIndexService).refreshIndex(eq("project_material_requisition"), eq(200L),
                eq(changeReqVO.getCustomData()));

        ArgumentCaptor<ProjectMaterialRequisitionItemDO> itemCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionItemDO.class);
        verify(projectMaterialRequisitionItemMapper).insert(itemCaptor.capture());
        assertEquals(200L, itemCaptor.getValue().getRequisitionId());
        assertEquals(10L, itemCaptor.getValue().getMaterialId());

        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper, times(2)).updateById(updateCaptor.capture());
        ProjectMaterialRequisitionDO oldUpdate = updateCaptor.getAllValues().get(0);
        assertEquals(oldId, oldUpdate.getId());
        assertEquals(ProjectApprovalStatusEnum.SUPERSEDED.getStatus(), oldUpdate.getApprovalStatus());
        assertEquals(Boolean.FALSE, oldUpdate.getLatestFlag());
        assertEquals("old-process", oldUpdate.getProcessInstanceId());
        ProjectMaterialRequisitionDO newUpdate = updateCaptor.getAllValues().get(1);
        assertEquals(200L, newUpdate.getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), newUpdate.getApprovalStatus());
        assertEquals("new-process", newUpdate.getProcessInstanceId());

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(userId), eq("old-process"), anyString());
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(userId), processCaptor.capture());
        assertEquals("custom_material_flow", processCaptor.getValue().getProcessDefinitionKey());
        assertEquals("200", processCaptor.getValue().getBusinessKey());
        assertEquals(200L, processCaptor.getValue().getVariables().get("materialRequisitionId"));
        assertEquals(assignees, processCaptor.getValue().getStartUserSelectAssignees());
        ArgumentCaptor<ProjectApplicationSubmittedEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectApplicationSubmittedEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION, eventCaptor.getValue().getBizType());
        assertEquals(200L, eventCaptor.getValue().getBizId());
        verify(projectPlanApprovalGateService).validateApprovedPlan(eq(200L), eq(300L));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectMaterialRequisitionMapper, projectOperationLogService);
        order.verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        order.verify(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        order.verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectOperationLogService, times(1))
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        sourceTags.add("mutated");
        sourceNestedCustomData.put("owner", "changed");
        sourceCustomData.put("newField", "changed");
        successorTags.add("mutated");
        successorNestedCustomData.put("owner", "changed");
        successorCustomData.put("newField", "changed");
        assertEquals("project_material_requisition", log.getObjectCode());
        assertEquals(oldId, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("material_requisition_change", log.getActionType());
        assertEquals(userId, log.getOperatorUserId());
        assertEquals(oldId, log.getBeforeSnapshot().get("sourceId"));
        assertEquals(oldId, log.getBeforeSnapshot().get("sourceRootApplyId"));
        assertEquals(null, log.getBeforeSnapshot().get("sourceParentApplyId"));
        assertEquals("LL-001", log.getBeforeSnapshot().get("sourceRequisitionNo"));
        assertEquals(200L, log.getBeforeSnapshot().get("sourceProjectId"));
        assertEquals(250L, log.getBeforeSnapshot().get("sourcePlanApprovalId"));
        assertEquals(userId, log.getBeforeSnapshot().get("sourceApplicantUserId"));
        assertEquals(500L, log.getBeforeSnapshot().get("sourceApplicantDeptId"));
        assertEquals("Original repair use", log.getBeforeSnapshot().get("sourceReason"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getBeforeSnapshot().get("sourceApprovalStatus"));
        assertEquals("old-process", log.getBeforeSnapshot().get("sourceProcessInstanceId"));
        assertEquals(1, log.getBeforeSnapshot().get("sourceVersionNo"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("sourceLatestFlag"));
        assertEquals("low", log.getBeforeSnapshot().get("sourceAiRiskLevel"));
        assertEquals(expectedSourceCustomData, log.getBeforeSnapshot().get("sourceCustomData"));

        assertEquals(oldId, log.getAfterSnapshot().get("sourceId"));
        assertEquals("LL-001", log.getAfterSnapshot().get("sourceRequisitionNo"));
        assertEquals("Original repair use", log.getAfterSnapshot().get("sourceReason"));
        assertEquals(ProjectApprovalStatusEnum.SUPERSEDED.getStatus(),
                log.getAfterSnapshot().get("sourceApprovalStatus"));
        assertEquals("old-process", log.getAfterSnapshot().get("sourceProcessInstanceId"));
        assertEquals(1, log.getAfterSnapshot().get("sourceVersionNo"));
        assertEquals(Boolean.FALSE, log.getAfterSnapshot().get("sourceLatestFlag"));
        assertEquals(expectedSourceCustomData, log.getAfterSnapshot().get("sourceCustomData"));

        assertEquals(200L, log.getAfterSnapshot().get("successorId"));
        assertEquals(oldId, log.getAfterSnapshot().get("successorRootApplyId"));
        assertEquals(oldId, log.getAfterSnapshot().get("successorParentApplyId"));
        assertEquals("LL-002", log.getAfterSnapshot().get("successorRequisitionNo"));
        assertEquals(200L, log.getAfterSnapshot().get("successorProjectId"));
        assertEquals(300L, log.getAfterSnapshot().get("successorPlanApprovalId"));
        assertEquals(userId, log.getAfterSnapshot().get("successorApplicantUserId"));
        assertEquals(500L, log.getAfterSnapshot().get("successorApplicantDeptId"));
        assertEquals("Changed repair use", log.getAfterSnapshot().get("successorReason"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("successorApprovalStatus"));
        assertEquals("new-process", log.getAfterSnapshot().get("successorProcessInstanceId"));
        assertEquals(2, log.getAfterSnapshot().get("successorVersionNo"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("successorLatestFlag"));
        assertEquals("high", log.getAfterSnapshot().get("successorAiRiskLevel"));
        assertEquals(expectedSuccessorCustomData, log.getAfterSnapshot().get("successorCustomData"));
        assertEquals(Collections.singletonList(materialRequisitionItemSnapshot(itemCaptor.getValue())),
                log.getAfterSnapshot().get("successorItems"));
    }

    @Test
    void testChangeMaterialRequisition_longBusinessReasonStaysInSnapshotNotLogReason() {
        Long userId = 300L;
        Long oldId = 100L;
        String businessReason = businessReason(1000);
        ProjectMaterialRequisitionDO oldRequisition = ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build();
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        changeReqVO.setReason(businessReason);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldRequisition);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        Long newId = projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO);

        assertEquals(200L, newId);
        ArgumentCaptor<ProjectMaterialRequisitionDO> requisitionCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectMaterialRequisitionMapper).insert(requisitionCaptor.capture());
        assertEquals(businessReason, requisitionCaptor.getValue().getReason());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(null, log.getReason());
        assertEquals(businessReason, log.getAfterSnapshot().get("successorReason"));
    }

    @Test
    void testChangeMaterialRequisition_businessReasonOver1000FailsBeforeMainRecordQuery() {
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(100L);
        changeReqVO.setReason(businessReason(1001));

        assertThrows(IllegalArgumentException.class,
                () -> projectMaterialRequisitionService.changeMaterialRequisition(300L, changeReqVO));

        verifyNoInteractions(projectMaterialRequisitionMapper, projectMaterialRequisitionItemMapper,
                projectPlanApprovalGateService, processInstanceApi, applicationEventPublisher,
                projectOperationLogService);
    }

    @Test
    void testChangeMaterialRequisition_nullBusinessReasonPassesBoundaryValidation() {
        Long oldId = 100L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        changeReqVO.setReason(null);

        assertServiceException(() -> projectMaterialRequisitionService.changeMaterialRequisition(300L, changeReqVO),
                MATERIAL_REQUISITION_NOT_EXISTS);

        verify(projectMaterialRequisitionMapper).selectByIdForUpdate(eq(oldId));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeMaterialRequisition_oldStatusUpdateNonSingleStopsBeforeFurtherSideEffects(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectMaterialRequisitionDO oldRequisition = ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build();
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldRequisition);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO),
                "changeMaterialRequisition.supersedeSource", actualRows, 1);

        verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        verify(projectMaterialRequisitionMapper, never()).insert(any(ProjectMaterialRequisitionDO.class));
        verify(projectMaterialRequisitionItemMapper, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectPlanApprovalGateService,
                projectApplicationProcessConfigService, applicationEventPublisher, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeMaterialRequisition_successorInsertNonSingleStopsBeforeExternalSideEffects(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build());
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionMapper.insert(any(ProjectMaterialRequisitionDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO),
                "changeMaterialRequisition.insertSuccessor", actualRows, 1);

        verify(projectMaterialRequisitionItemMapper, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectPlanApprovalGateService,
                projectApplicationProcessConfigService, applicationEventPublisher, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeMaterialRequisition_successorItemInsertNonSingleStopsBeforeExternalSideEffects(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build());
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO),
                "changeMaterialRequisition.insertItems", actualRows, 1);

        verify(projectMaterialRequisitionItemMapper).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectPlanApprovalGateService,
                projectApplicationProcessConfigService, applicationEventPublisher, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeMaterialRequisition_successorStatusUpdateNonSingleStopsBeforeEventAndSuccessLog(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .projectId(200L)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build());
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(1, actualRows);
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");

        assertPersistenceFailure(() -> projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO),
                "changeMaterialRequisition.updateSuccessorStatus", actualRows, 1);

        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testChangeMaterialRequisition_processCreationFailureDoesNotWriteSuccessLog() {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectMaterialRequisitionDO oldRequisition = ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .requisitionNo("LL-001")
                .projectId(200L)
                .applicantUserId(userId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build();
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldRequisition);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doAnswer(invocation -> {
            ProjectMaterialRequisitionDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectMaterialRequisitionMapper).insert(any(ProjectMaterialRequisitionDO.class));
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("custom_material_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenThrow(new IllegalStateException("BPM unavailable"));
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(projectMaterialRequisitionItemMapper.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);

        assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.changeMaterialRequisition(userId, changeReqVO));

        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testChangeMaterialRequisition_approvedStatusInvalidUntilBusinessDecision() {
        Long oldId = 100L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = changeReqVO("LL-002");
        changeReqVO.setId(oldId);
        when(projectMaterialRequisitionMapper.selectByIdForUpdate(eq(oldId))).thenReturn(ProjectMaterialRequisitionDO.builder()
                .id(oldId)
                .approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .processInstanceId("old-process")
                .build());

        assertServiceException(() -> projectMaterialRequisitionService.changeMaterialRequisition(300L, changeReqVO),
                MATERIAL_REQUISITION_STATUS_INVALID);
        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectMaterialRequisitionMapper, never()).insert(any(ProjectMaterialRequisitionDO.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    private static Map<String, Object> materialRequisitionSnapshot(ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", requisition.getId());
        snapshot.put("rootApplyId", requisition.getRootApplyId());
        snapshot.put("parentApplyId", requisition.getParentApplyId());
        snapshot.put("versionNo", requisition.getVersionNo());
        snapshot.put("latestFlag", requisition.getLatestFlag());
        snapshot.put("requisitionNo", requisition.getRequisitionNo());
        snapshot.put("projectId", requisition.getProjectId());
        snapshot.put("planApprovalId", requisition.getPlanApprovalId());
        snapshot.put("applicantUserId", requisition.getApplicantUserId());
        snapshot.put("applicantDeptId", requisition.getApplicantDeptId());
        snapshot.put("reason", requisition.getReason());
        snapshot.put("processInstanceId", requisition.getProcessInstanceId());
        snapshot.put("approvalStatus", requisition.getApprovalStatus());
        snapshot.put("aiRiskLevel", requisition.getAiRiskLevel());
        snapshot.put("customData", requisition.getCustomData());
        snapshot.put("items", items.stream()
                .map(ProjectMaterialRequisitionServiceImplTest::materialRequisitionItemSnapshot)
                .collect(Collectors.toList()));
        return snapshot;
    }

    private static Map<String, Object> materialRequisitionItemSnapshot(ProjectMaterialRequisitionItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("requisitionId", item.getRequisitionId());
        snapshot.put("materialId", item.getMaterialId());
        snapshot.put("qty", item.getQty());
        snapshot.put("unitPrice", item.getUnitPrice());
        snapshot.put("amount", item.getAmount());
        snapshot.put("remark", item.getRemark());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private static void assertPersistenceFailure(Runnable action, String operation,
            int actualRows, int expectedRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows, failure.getMessage());
    }

    private static String businessReason(int codePointCount) {
        String codePoint = new String(Character.toChars(0x1F527));
        StringBuilder reason = new StringBuilder(codePoint.length() * codePointCount);
        for (int i = 0; i < codePointCount; i++) {
            reason.append(codePoint);
        }
        return reason.toString();
    }

    private ProjectMaterialRequisitionChangeReqVO changeReqVO(String requisitionNo) {
        ProjectMaterialRequisitionChangeReqVO reqVO = new ProjectMaterialRequisitionChangeReqVO();
        reqVO.setRequisitionNo(requisitionNo);
        reqVO.setProjectId(200L);
        reqVO.setApplicantUserId(300L);
        reqVO.setApplicantDeptId(500L);
        reqVO.setReason("Changed repair use");
        ProjectMaterialRequisitionChangeReqVO.Item item = new ProjectMaterialRequisitionChangeReqVO.Item();
        item.setMaterialId(10L);
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectMaterialRequisitionSaveReqVO createReqVO(String requisitionNo) {
        ProjectMaterialRequisitionSaveReqVO reqVO = new ProjectMaterialRequisitionSaveReqVO();
        reqVO.setRequisitionNo(requisitionNo);
        reqVO.setProjectId(200L);
        reqVO.setApplicantUserId(300L);
        reqVO.setApplicantDeptId(400L);
        reqVO.setReason("repair use");
        ProjectMaterialRequisitionSaveReqVO.Item item = new ProjectMaterialRequisitionSaveReqVO.Item();
        item.setMaterialId(10L);
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectMaterialDO material(Long id, String stock) {
        return ProjectMaterialDO.builder()
                .id(id)
                .currentStock(new BigDecimal(stock))
                .availableStock(new BigDecimal(stock))
                .referencePrice(new BigDecimal("5.00"))
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
