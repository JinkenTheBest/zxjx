package cn.iocoder.yudao.module.project.service.technical;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_INCOMPLETE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectTechnicalPrepareServiceImplTest extends BaseMockitoUnitTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ProjectTechnicalPrepareDO.class);
    }

    @InjectMocks
    private ProjectTechnicalPrepareServiceImpl projectTechnicalPrepareService;

    @Mock
    private ProjectTechnicalPrepareMapper projectTechnicalPrepareMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectLifecycleService projectLifecycleService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @ParameterizedTest
    @ValueSource(strings = {"opened", "technical_preparing", "producing", "pending_acceptance", "completed"})
    void repairSaveNeverTransitionsProject(String status) {
        when(projectBaseMapper.selectByIdForUpdate(10L)).thenReturn(ProjectBaseDO.builder()
                .id(10L).projectType("REPAIR").status(status).build());
        doAnswer(invocation -> {
            ProjectTechnicalPrepareDO prepare = invocation.getArgument(0);
            prepare.setId(100L);
            return 1;
        }).when(projectTechnicalPrepareMapper).insert(any(ProjectTechnicalPrepareDO.class));
        assertEquals(100L, projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO()));
        verifyNoInteractions(projectLifecycleService);
        assertEquals("technical_prepare", captureOperationLog().getActionType());
    }
    @Test
    void testCreateTechnicalPrepare_success() {
        ProjectTechnicalPrepareSaveReqVO createReqVO = saveReqVO();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.OPENED.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectTechnicalPrepareDO technicalPrepare = invocation.getArgument(0);
            technicalPrepare.setId(100L);
            return 1;
        }).when(projectTechnicalPrepareMapper).insert(any(ProjectTechnicalPrepareDO.class));

        Long id = projectTechnicalPrepareService.createTechnicalPrepare(30L, createReqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectTechnicalPrepareDO> prepareCaptor =
                ArgumentCaptor.forClass(ProjectTechnicalPrepareDO.class);
        verify(projectTechnicalPrepareMapper).insert(prepareCaptor.capture());
        assertEquals("JS-001", prepareCaptor.getValue().getPrepareNo());
        assertEquals(10L, prepareCaptor.getValue().getProjectId());
        assertEquals(ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus(), prepareCaptor.getValue().getStatus());
        assertEquals(30L, prepareCaptor.getValue().getConfirmUserId());
        assertNotNull(prepareCaptor.getValue().getConfirmTime());
        assertEquals(41L, prepareCaptor.getValue().getTechnicalOwnerUserId());
        assertEquals("https://example.com/drawing.pdf", prepareCaptor.getValue().getDrawingUrl());
        assertEquals("图纸说明", prepareCaptor.getValue().getDrawingDescription());
        assertEquals("按图纸工艺执行", prepareCaptor.getValue().getProcessRequirement());
        assertEquals("技术交底完成", prepareCaptor.getValue().getTechnicalRequirement());
        assertEquals("断电挂牌", prepareCaptor.getValue().getSafetyRequirement());
        assertEquals(Collections.singletonMap("source", "manual"), prepareCaptor.getValue().getCustomData());
        assertEquals("技术准备", prepareCaptor.getValue().getRemark());
        verify(projectBaseMapper).selectByIdForUpdate(eq(10L));
        verify(projectCustomIndexService).refreshIndex(eq("project_technical_prepare"), eq(100L),
                eq(createReqVO.getCustomData()));
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> lifecycleCaptor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService, times(2)).transition(lifecycleCaptor.capture());
        assertEquals(ProjectMainStatusEnum.TECHNICAL_PREPARING.getStatus(),
                lifecycleCaptor.getAllValues().get(0).getTargetStatus());
        assertEquals("technical_confirmed", lifecycleCaptor.getAllValues().get(1).getTargetStatus());
        lifecycleCaptor.getAllValues().forEach(transition -> {
            assertEquals(10L, transition.getProjectId());
            assertEquals(30L, transition.getOperatorUserId());
        });
        ProjectOperationLogCreateReqDTO log = captureOperationLog();
        assertEquals("technical_prepare", log.getActionType());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBizId());
        assertEquals(10L, log.getProjectId());
        assertTrue(log.getBeforeSnapshot().isEmpty());
        assertEquals("confirmed", log.getAfterSnapshot().get("status"));
        assertEquals(30L, log.getAfterSnapshot().get("confirmUserId"));
        assertEquals(prepareCaptor.getValue().getConfirmTime(), log.getAfterSnapshot().get("confirmTime"));
    }

    @Test
    void testCreateTechnicalPrepare_projectNotExists() {
        assertServiceException(() -> projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO()),
                PROJECT_NOT_EXISTS);
    }

    @Test
    void testCreateTechnicalPrepare_uploadedProjectRejectedBeforeWrites() {
        mockProject(ProjectMainStatusEnum.TECHNICAL_CONFIRMED);
        when(projectTechnicalPrepareMapper.selectUploadedByProjectIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectTechnicalPrepareDO.builder().projectId(10L).build()));
        ServiceException error = assertThrows(ServiceException.class,
                () -> projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO()));
        assertEquals("该项目已上传技术准备，请编辑已有记录", error.getMessage());
        verify(projectTechnicalPrepareMapper, never()).insert(any(ProjectTechnicalPrepareDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testGetUploadedProjectIds_onlyQueriesVisibleProjects() {
        java.util.List<Long> requested = java.util.Arrays.asList(10L, 20L);
        when(projectBaseMapper.selectBatchIds(requested))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).build()));
        when(projectTechnicalPrepareMapper.selectUploadedByProjectIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectTechnicalPrepareDO.builder().projectId(10L).build()));
        assertEquals(Collections.singletonList(10L), projectTechnicalPrepareService.getUploadedProjectIds(requested));
        verify(projectTechnicalPrepareMapper, never()).selectUploadedByProjectIds(requested);
    }

    @Test
    void testGetUploadedProjectIds_emptyScopeDoesNotQueryAllRecords() {
        assertTrue(projectTechnicalPrepareService.getUploadedProjectIds(Collections.singletonList(20L)).isEmpty());
        verifyNoInteractions(projectTechnicalPrepareMapper);
    }

    @Test
    void testCreateTechnicalPrepare_prepareNoDuplicate() {
        ProjectTechnicalPrepareSaveReqVO createReqVO = saveReqVO();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectTechnicalPrepareMapper.selectByPrepareNo(eq("JS-001")))
                .thenReturn(ProjectTechnicalPrepareDO.builder().id(20L).build());

        assertServiceException(() -> projectTechnicalPrepareService.createTechnicalPrepare(30L, createReqVO),
                TECHNICAL_PREPARE_NO_DUPLICATE);
    }

    @Test
    void testCreateTechnicalPrepare_nullOperatorFailsBeforeQueryAndInsert() {
        assertThrows(IllegalArgumentException.class,
                () -> projectTechnicalPrepareService.createTechnicalPrepare(null, saveReqVO()));

        verifyNoInteractions(projectBaseMapper, projectTechnicalPrepareMapper, projectCustomIndexService,
                projectLifecycleService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateTechnicalPrepare_unexpectedInsertRowsFailsBeforeSideEffects(int affectedRows) {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectTechnicalPrepareDO prepare = invocation.getArgument(0);
            prepare.setId(100L);
            return affectedRows;
        }).when(projectTechnicalPrepareMapper).insert(any(ProjectTechnicalPrepareDO.class));

        assertThrows(IllegalStateException.class,
                () -> projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO()));

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @ParameterizedTest
    @EnumSource(value = ProjectMainStatusEnum.class, names = {"DRAFT", "OPENED", "TECHNICAL_PREPARING"},
            mode = EnumSource.Mode.EXCLUDE)
    void testCreateTechnicalPrepare_laterStagesDoNotRegress(ProjectMainStatusEnum status) {
        mockProject(status);
        mockInsert();
        projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO());
        verifyNoInteractions(projectLifecycleService);
        assertEquals("confirmed", captureOperationLog().getAfterSnapshot().get("status"));
    }

    @Test
    void testCreateTechnicalPrepare_preparingAdvancesToConfirmed() {
        mockProject(ProjectMainStatusEnum.TECHNICAL_PREPARING);
        mockInsert();
        projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO());
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        assertEquals("technical_confirmed", captor.getValue().getTargetStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "invalid"})
    void testCreateTechnicalPrepare_invalidProjectStageRejected(String status) {
        when(projectBaseMapper.selectByIdForUpdate(10L))
                .thenReturn(ProjectBaseDO.builder().id(10L).status(status).build());
        mockInsert();
        assertServiceException(() -> projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO()),
                PROJECT_STATUS_PRECONDITION_FAILED);
        verifyNoInteractions(projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateTechnicalPrepare_lifecycleFailurePropagates() {
        mockProject(ProjectMainStatusEnum.OPENED);
        mockInsert();
        RuntimeException failure = new RuntimeException("lifecycle failed");
        doThrow(failure).when(projectLifecycleService).transition(any(ProjectLifecycleTransitionReqDTO.class));
        assertSame(failure, assertThrows(RuntimeException.class,
                () -> projectTechnicalPrepareService.createTechnicalPrepare(30L, saveReqVO())));
        verifyNoInteractions(projectOperationLogService);
    }

    @ParameterizedTest
    @EnumSource(ProjectTechnicalPrepareStatusEnum.class)
    void testUpdateTechnicalPrepare_allRecordStatusesSaveAsConfirmed(ProjectTechnicalPrepareStatusEnum status) {
        ProjectTechnicalPrepareDO previous = mockExisting(status);
        mockProject(ProjectMainStatusEnum.OPENED);
        mockSuccessfulUpdate();
        ProjectTechnicalPrepareSaveReqVO request = updateReqVO();
        request.setPrepareNo("JS-002");
        updateAsLoggedIn(request);

        ArgumentCaptor<ProjectTechnicalPrepareDO> captor = ArgumentCaptor.forClass(ProjectTechnicalPrepareDO.class);
        verify(projectTechnicalPrepareMapper).update(captor.capture(), any(LambdaUpdateWrapper.class));
        ProjectTechnicalPrepareDO saved = captor.getValue();
        assertEquals("JS-002", saved.getPrepareNo());
        assertEquals("confirmed", saved.getStatus());
        assertEquals(30L, saved.getConfirmUserId());
        assertNotNull(saved.getConfirmTime());
        assertEquals("", saved.getReturnReason());
        assertEquals(41L, saved.getTechnicalOwnerUserId());
        assertEquals(request.getDrawingUrl(), saved.getDrawingUrl());
        assertEquals(request.getDrawingDescription(), saved.getDrawingDescription());
        assertEquals(request.getProcessRequirement(), saved.getProcessRequirement());
        assertEquals(request.getTechnicalRequirement(), saved.getTechnicalRequirement());
        assertEquals(request.getSafetyRequirement(), saved.getSafetyRequirement());
        assertEquals(request.getCustomData(), saved.getCustomData());
        assertEquals(request.getRemark(), saved.getRemark());
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> transitions =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService, times(2)).transition(transitions.capture());
        assertEquals("technical_preparing", transitions.getAllValues().get(0).getTargetStatus());
        assertEquals("technical_confirmed", transitions.getAllValues().get(1).getTargetStatus());
        verify(projectCustomIndexService).refreshIndex("project_technical_prepare", 100L, request.getCustomData());
        ProjectOperationLogCreateReqDTO log = captureOperationLog();
        assertEquals("project_technical_prepare", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals(10L, log.getProjectId());
        assertEquals("technical_update", log.getActionType());
        assertEquals("编辑技术准备", log.getActionName());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(status.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(previous.getReturnReason(), log.getBeforeSnapshot().get("returnReason"));
        assertEquals("原技术备注", log.getBeforeSnapshot().get("remark"));
        assertEquals("confirmed", log.getAfterSnapshot().get("status"));
        assertEquals("", log.getAfterSnapshot().get("returnReason"));
        assertEquals(30L, log.getAfterSnapshot().get("confirmUserId"));
        assertEquals(saved.getConfirmTime(), log.getAfterSnapshot().get("confirmTime"));
        assertEquals(request.getCustomData(), log.getAfterSnapshot().get("customData"));
        assertEquals(request.getRemark(), log.getAfterSnapshot().get("remark"));
    }

    @ParameterizedTest
    @EnumSource(value = ProjectMainStatusEnum.class, names = {"DRAFT", "OPENED", "TECHNICAL_PREPARING"},
            mode = EnumSource.Mode.EXCLUDE)
    void testUpdateTechnicalPrepare_laterStagesDoNotRegress(ProjectMainStatusEnum status) {
        mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(status);
        mockSuccessfulUpdate();
        updateAsLoggedIn(updateReqVO());
        verifyNoInteractions(projectLifecycleService);
        assertEquals("confirmed", captureOperationLog().getAfterSnapshot().get("status"));
    }

    @Test
    void testUpdateTechnicalPrepare_emptyFieldsClearOwnerAndDrawings() {
        mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(ProjectMainStatusEnum.TECHNICAL_CONFIRMED);
        mockSuccessfulUpdate();
        ProjectTechnicalPrepareSaveReqVO request = updateReqVO();
        request.setTechnicalOwnerUserId(null);
        request.setDrawingFiles(Collections.emptyList());
        request.setDrawingDescription("");
        request.setProcessRequirement("");
        request.setTechnicalRequirement("");
        request.setSafetyRequirement("");
        request.setRemark("");
        request.setCustomData(Collections.emptyMap());
        updateAsLoggedIn(request);

        ArgumentCaptor<ProjectTechnicalPrepareDO> entity = ArgumentCaptor.forClass(ProjectTechnicalPrepareDO.class);
        ArgumentCaptor<LambdaUpdateWrapper> wrapper = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(projectTechnicalPrepareMapper).update(entity.capture(), wrapper.capture());
        assertNull(entity.getValue().getTechnicalOwnerUserId());
        assertEquals("", entity.getValue().getDrawingUrl());
        assertEquals(Collections.emptyList(), entity.getValue().getDrawingFiles());
        assertEquals("", entity.getValue().getDrawingDescription());
        assertEquals("", entity.getValue().getProcessRequirement());
        assertEquals("", entity.getValue().getTechnicalRequirement());
        assertEquals("", entity.getValue().getSafetyRequirement());
        assertEquals("", entity.getValue().getRemark());
        assertTrue(wrapper.getValue().getSqlSet().contains("technical_owner_user_id="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().containsValue(null));
        assertTrue(wrapper.getValue().getSqlSegment().contains("id ="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().containsValue(100L));
        ProjectOperationLogCreateReqDTO log = captureOperationLog();
        assertEquals(41L, log.getBeforeSnapshot().get("technicalOwnerUserId"));
        assertNull(log.getAfterSnapshot().get("technicalOwnerUserId"));
        assertEquals("", log.getAfterSnapshot().get("drawingUrl"));
        assertEquals(Collections.emptyList(), log.getAfterSnapshot().get("drawingFiles"));
        assertEquals(Collections.emptyMap(), log.getAfterSnapshot().get("customData"));
    }

    @Test
    void testUpdateTechnicalPrepare_projectChangeRejectedBeforeWrites() {
        mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(ProjectMainStatusEnum.PRODUCING);
        ProjectTechnicalPrepareSaveReqVO request = updateReqVO();
        request.setProjectId(901L);
        ServiceException error = assertThrows(ServiceException.class, () -> updateAsLoggedIn(request));
        assertEquals(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), error.getCode());
        assertEquals("技术准备所属项目不能修改", error.getMessage());
        verify(projectBaseMapper, never()).selectByIdForUpdate(901L);
        verify(projectTechnicalPrepareMapper, never()).update(any(), any());
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateTechnicalPrepare_duplicateNumberRejected() {
        mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(ProjectMainStatusEnum.PRODUCING);
        when(projectTechnicalPrepareMapper.selectByPrepareNo("JS-001"))
                .thenReturn(ProjectTechnicalPrepareDO.builder().id(200L).build());
        assertServiceException(() -> updateAsLoggedIn(updateReqVO()), TECHNICAL_PREPARE_NO_DUPLICATE);
        verify(projectTechnicalPrepareMapper, never()).update(any(), any());
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateTechnicalPrepare_ownNumberAllowed() {
        ProjectTechnicalPrepareDO existing = mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(ProjectMainStatusEnum.TECHNICAL_CONFIRMED);
        mockSuccessfulUpdate();
        when(projectTechnicalPrepareMapper.selectByPrepareNo("JS-001")).thenReturn(existing);
        updateAsLoggedIn(updateReqVO());
        verify(projectTechnicalPrepareMapper).update(any(ProjectTechnicalPrepareDO.class), any());
    }

    @Test
    void testUpdateTechnicalPrepare_notExists() {
        assertServiceException(() -> updateAsLoggedIn(updateReqVO()), TECHNICAL_PREPARE_NOT_EXISTS);
        verifyNoInteractions(projectBaseMapper, projectCustomIndexService, projectLifecycleService,
                projectOperationLogService);
    }

    @Test
    void testUpdateTechnicalPrepare_missingLockedRecordRejected() {
        when(projectTechnicalPrepareMapper.selectById(100L))
                .thenReturn(technicalPrepare(ProjectTechnicalPrepareStatusEnum.PENDING, "原技术备注"));
        mockProject(ProjectMainStatusEnum.OPENED);
        assertServiceException(() -> updateAsLoggedIn(updateReqVO()), TECHNICAL_PREPARE_NOT_EXISTS);
        verify(projectTechnicalPrepareMapper, never()).update(any(), any());
    }

    @Test
    void testUpdateTechnicalPrepare_projectNotExists() {
        when(projectTechnicalPrepareMapper.selectById(100L))
                .thenReturn(technicalPrepare(ProjectTechnicalPrepareStatusEnum.PENDING, "原技术备注"));
        assertServiceException(() -> updateAsLoggedIn(updateReqVO()), PROJECT_NOT_EXISTS);
        verify(projectTechnicalPrepareMapper, never()).update(any(), any());
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateTechnicalPrepare_nullOperatorRejectedBeforeQuery() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(null);
            assertThrows(IllegalArgumentException.class,
                    () -> projectTechnicalPrepareService.updateTechnicalPrepare(updateReqVO()));
        }
        verifyNoInteractions(projectTechnicalPrepareMapper, projectBaseMapper, projectCustomIndexService,
                projectLifecycleService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateTechnicalPrepare_unexpectedRowsFailBeforeSideEffects(int affectedRows) {
        mockExisting(ProjectTechnicalPrepareStatusEnum.PENDING);
        mockProject(ProjectMainStatusEnum.OPENED);
        when(projectTechnicalPrepareMapper.update(any(ProjectTechnicalPrepareDO.class), any()))
                .thenReturn(affectedRows);
        assertThrows(IllegalStateException.class, () -> updateAsLoggedIn(updateReqVO()));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateTechnicalPrepare_operationLogFailurePropagates() {
        mockExisting(ProjectTechnicalPrepareStatusEnum.CONFIRMED);
        mockProject(ProjectMainStatusEnum.TECHNICAL_CONFIRMED);
        mockSuccessfulUpdate();
        RuntimeException failure = new RuntimeException("technical update log failed");
        doThrow(failure).when(projectOperationLogService).createOperationLog(any());
        assertSame(failure, assertThrows(RuntimeException.class, () -> updateAsLoggedIn(updateReqVO())));
    }

    @Test
    void testLegacyActions_rejectedClearlyWithoutSideEffects() {
        ServiceException confirm = assertThrows(ServiceException.class,
                () -> projectTechnicalPrepareService.confirmTechnicalPrepare(30L, 100L, null));
        ServiceException returned = assertThrows(ServiceException.class,
                () -> projectTechnicalPrepareService.returnTechnicalPrepare(30L, 100L, "资料不全"));
        ServiceException voided = assertThrows(ServiceException.class,
                () -> projectTechnicalPrepareService.voidTechnicalPrepare(30L, 100L, "重复创建"));
        assertEquals(TECHNICAL_PREPARE_STATUS_INVALID.getCode(), confirm.getCode());
        assertEquals(TECHNICAL_PREPARE_STATUS_INVALID.getCode(), returned.getCode());
        assertEquals(TECHNICAL_PREPARE_STATUS_INVALID.getCode(), voided.getCode());
        assertEquals("技术准备保存即生效，无需单独确认", confirm.getMessage());
        assertEquals("技术准备不再支持退回，请直接编辑保存", returned.getMessage());
        assertEquals("技术准备不再支持作废，请直接编辑保存", voided.getMessage());
        verifyNoInteractions(projectTechnicalPrepareMapper, projectBaseMapper, projectCustomIndexService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testValidateProjectTechnicalConfirmed_success() {
        when(projectTechnicalPrepareMapper.selectConfirmedByProjectId(10L))
                .thenReturn(technicalPrepare(ProjectTechnicalPrepareStatusEnum.CONFIRMED, "技术准备"));
        projectTechnicalPrepareService.validateProjectTechnicalConfirmed(10L);
    }

    @Test
    void testValidateProjectTechnicalConfirmed_failed() {
        assertServiceException(() -> projectTechnicalPrepareService.validateProjectTechnicalConfirmed(10L),
                TECHNICAL_PREPARE_INCOMPLETE);
    }

    @Test
    void testGetTechnicalPrepare_notExists() {
        assertServiceException(() -> projectTechnicalPrepareService.validateTechnicalPrepare(100L),
                TECHNICAL_PREPARE_NOT_EXISTS);
    }

    @Test
    void testGetTechnicalPreparePage() {
        ProjectTechnicalPreparePageReqVO pageReqVO = new ProjectTechnicalPreparePageReqVO();
        ProjectTechnicalPrepareDO prepare = ProjectTechnicalPrepareDO.builder().id(100L).prepareNo("JS-001").build();
        PageResult<ProjectTechnicalPrepareDO> pageResult = new PageResult<>(Collections.singletonList(prepare), 1L);
        when(projectTechnicalPrepareMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);
        assertPojoEquals(pageResult, projectTechnicalPrepareService.getTechnicalPreparePage(pageReqVO));
    }

    private void mockProject(ProjectMainStatusEnum status) {
        when(projectBaseMapper.selectByIdForUpdate(10L))
                .thenReturn(ProjectBaseDO.builder().id(10L).status(status.getStatus()).build());
    }

    @Test
    void latestRequiresVisibleProjectBeforeReadingAttachments() {
        assertServiceException(() -> projectTechnicalPrepareService.getLatestByProject(11L), PROJECT_NOT_EXISTS);
        verifyNoInteractions(projectTechnicalPrepareMapper);
    }

    @Test
    void latestReadsCurrentVersionAndAbsentPreparationIsNull() {
        when(projectBaseMapper.selectById(10L)).thenReturn(ProjectBaseDO.builder().id(10L).build());
        ProjectTechnicalPrepareDO first = ProjectTechnicalPrepareDO.builder().id(100L).projectId(10L).drawingUrl("V1").build();
        ProjectTechnicalPrepareDO updated = ProjectTechnicalPrepareDO.builder().id(100L).projectId(10L).drawingUrl("V2").build();
        when(projectTechnicalPrepareMapper.selectConfirmedByProjectId(10L)).thenReturn(first, updated, null);
        assertEquals("V1", projectTechnicalPrepareService.getLatestByProject(10L).getDrawingUrl());
        assertEquals("V2", projectTechnicalPrepareService.getLatestByProject(10L).getDrawingUrl());
        assertNull(projectTechnicalPrepareService.getLatestByProject(10L));
        verify(projectBaseMapper, times(3)).selectById(10L);
    }

    private void mockInsert() {
        doAnswer(invocation -> {
            ProjectTechnicalPrepareDO prepare = invocation.getArgument(0);
            prepare.setId(100L);
            return 1;
        }).when(projectTechnicalPrepareMapper).insert(any(ProjectTechnicalPrepareDO.class));
    }

    private ProjectTechnicalPrepareDO mockExisting(ProjectTechnicalPrepareStatusEnum status) {
        ProjectTechnicalPrepareDO existing = technicalPrepare(status, "原技术备注");
        existing.setReturnReason("原退回原因");
        when(projectTechnicalPrepareMapper.selectById(100L)).thenReturn(existing);
        when(projectTechnicalPrepareMapper.selectByIdForUpdate(100L)).thenReturn(existing);
        return existing;
    }

    private void mockSuccessfulUpdate() {
        doAnswer(invocation -> {
            ProjectTechnicalPrepareDO saved = invocation.getArgument(0);
            // 模拟保存后重查；保留锁定前对象，让审计前后快照可独立断言。
            when(projectTechnicalPrepareMapper.selectById(100L)).thenReturn(saved);
            return 1;
        }).when(projectTechnicalPrepareMapper).update(any(ProjectTechnicalPrepareDO.class), any());
    }

    private void updateAsLoggedIn(ProjectTechnicalPrepareSaveReqVO request) {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            projectTechnicalPrepareService.updateTechnicalPrepare(request);
        }
    }

    private ProjectTechnicalPrepareSaveReqVO updateReqVO() {
        ProjectTechnicalPrepareSaveReqVO request = saveReqVO();
        request.setId(100L);
        return request;
    }

    private ProjectTechnicalPrepareSaveReqVO saveReqVO() {
        ProjectTechnicalPrepareSaveReqVO reqVO = new ProjectTechnicalPrepareSaveReqVO();
        reqVO.setPrepareNo("JS-001");
        reqVO.setProjectId(10L);
        reqVO.setTechnicalOwnerUserId(41L);
        reqVO.setDrawingUrl("https://example.com/drawing.pdf");
        reqVO.setDrawingDescription("图纸说明");
        reqVO.setProcessRequirement("按图纸工艺执行");
        reqVO.setTechnicalRequirement("技术交底完成");
        reqVO.setSafetyRequirement("断电挂牌");
        reqVO.setCustomData(Collections.singletonMap("source", "manual"));
        reqVO.setRemark("技术准备");
        return reqVO;
    }

    private ProjectTechnicalPrepareDO technicalPrepare(ProjectTechnicalPrepareStatusEnum status, String remark) {
        return ProjectTechnicalPrepareDO.builder().id(100L).prepareNo("JS-001").projectId(10L)
                .status(status.getStatus()).technicalOwnerUserId(41L).drawingDescription("图纸说明")
                .drawingUrl("https://example.com/old.pdf").remark(remark).build();
    }

    private ProjectOperationLogCreateReqDTO captureOperationLog() {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(captor.capture());
        return captor.getValue();
    }
}
