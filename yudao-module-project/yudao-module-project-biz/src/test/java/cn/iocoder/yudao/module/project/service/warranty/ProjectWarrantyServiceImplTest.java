package cn.iocoder.yudao.module.project.service.warranty;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warranty.ProjectWarrantyMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WARRANTY_NOT_EXISTS;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectWarrantyServiceImplTest {

    @Mock
    private ProjectWarrantyMapper projectWarrantyMapper;
    @Mock
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectAttachmentRecordMapper projectAttachmentRecordMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @InjectMocks
    private ProjectWarrantyServiceImpl projectWarrantyService;

    @BeforeEach
    void allowExistingActionFixtures() {
        lenient().when(projectAttachmentRecordMapper.selectListByProjectIdAndFileUrls(any(), anyList()))
                .thenAnswer(invocation -> ((java.util.List<String>) invocation.getArgument(1)).stream()
                        .map(fileUrl -> ProjectAttachmentRecordDO.builder().fileUrl(fileUrl).build())
                        .collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void createUsesSignoffSourceAndPersistsIndependentWarrantyCase() {
        when(projectDeliverySignoffMapper.selectById(200L)).thenReturn(signoff());
        when(projectBaseMapper.selectByIdForUpdate(100L)).thenReturn(ProjectBaseDO.builder()
                .id(100L).projectType(ProjectTypeEnum.REPAIR.getType())
                .status(ProjectMainStatusEnum.WARRANTY.getStatus()).build());
        when(projectWarrantyMapper.selectBySignoffIdForUpdate(200L)).thenReturn(null);
        when(projectWarrantyMapper.insert(any(ProjectWarrantyDO.class))).thenAnswer(invocation -> {
            ProjectWarrantyDO warranty = invocation.getArgument(0);
            warranty.setId(300L);
            return 1;
        });

        Long id = projectWarrantyService.createWarranty(30L, createRequest());

        assertEquals(300L, id);
        ArgumentCaptor<ProjectWarrantyDO> captor = ArgumentCaptor.forClass(ProjectWarrantyDO.class);
        verify(projectWarrantyMapper).insert(captor.capture());
        ProjectWarrantyDO saved = captor.getValue();
        assertEquals(200L, saved.getSignoffId());
        assertEquals(100L, saved.getProjectId());
        assertEquals("ACTIVE", saved.getWarrantyStatus());
        assertEquals("NONE", saved.getAfterSaleStatus());
        assertEquals(Collections.emptyList(), saved.getHistory());
    }

    @Test
    void createRejectsSignedRepairBatchBeforeProjectCompletesDeliveryAndSignoff() {
        when(projectDeliverySignoffMapper.selectById(200L)).thenReturn(signoff());
        when(projectBaseMapper.selectByIdForUpdate(100L)).thenReturn(ProjectBaseDO.builder()
                .id(100L).projectType(ProjectTypeEnum.REPAIR.getType())
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus()).build());

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectWarrantyService.createWarranty(30L, createRequest()));
        assertEquals(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), error.getCode());
        assertEquals("新增质保记录失败：维修项目须整项目发齐并签齐", error.getMessage());

        verify(projectWarrantyMapper, never()).insert(any(ProjectWarrantyDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any());
    }

    @Test
    void createWarrantyLogsReadableNonNullSnapshots() {
        when(projectDeliverySignoffMapper.selectById(200L)).thenReturn(signoff());
        when(projectBaseMapper.selectByIdForUpdate(100L)).thenReturn(ProjectBaseDO.builder().id(100L).build());
        when(projectWarrantyMapper.selectBySignoffIdForUpdate(200L)).thenReturn(null);
        when(projectWarrantyMapper.insert(any(ProjectWarrantyDO.class))).thenAnswer(invocation -> {
            invocation.<ProjectWarrantyDO>getArgument(0).setId(300L);
            return 1;
        });

        projectWarrantyService.createWarranty(30L, createRequest());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(captor.capture());
        ProjectOperationLogCreateReqDTO log = captor.getValue();
        assertEquals("project_warranty", log.getObjectCode());
        assertEquals(300L, log.getBizId());
        assertEquals(100L, log.getProjectId());
        assertEquals(30L, log.getOperatorUserId());
        assertNotNull(log.getBeforeSnapshot());
        assertNotNull(log.getAfterSnapshot());
    }

    @Test
    void pendingSignoffCannotCreateWarrantyCase() {
        assertCreateRejectedForSignoffStatus(ProjectDeliverySignoffStatusEnum.PENDING.getStatus());
    }

    @Test
    void voidedSignoffCannotCreateWarrantyCase() {
        assertCreateRejectedForSignoffStatus(ProjectDeliverySignoffStatusEnum.VOIDED.getStatus());
    }

    @Test
    void pagePassesAllSupportedFiltersAndPaginationToMapper() {
        ProjectWarrantyPageReqVO request = new ProjectWarrantyPageReqVO();
        request.setProjectId(100L);
        request.setSignoffId(200L);
        request.setWarrantyStatus("ACTIVE");
        request.setAfterSaleStatus("NONE");
        request.setPageNo(2);
        request.setPageSize(20);
        PageResult<ProjectWarrantyDO> expected = new PageResult<>(Collections.singletonList(activeWarranty()), 1L);
        when(projectWarrantyMapper.selectPage(request)).thenReturn(expected);

        PageResult<ProjectWarrantyDO> actual = projectWarrantyService.getWarrantyPage(request);

        assertSame(expected, actual);
        verify(projectWarrantyMapper).selectPage(request);
    }

    @Test
    void openAndHandlePersistStateAndRetainHistory() {
        ProjectWarrantyDO warranty = activeWarranty();
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(warranty);
        List<ProjectWarrantyDO> updates = new ArrayList<>();
        when(projectWarrantyMapper.updateById(any(ProjectWarrantyDO.class))).thenAnswer(invocation -> {
            updates.add(invocation.getArgument(0));
            return 1;
        });

        projectWarrantyService.openCase(30L, action(300L, 31L, "设备无法启动", "file:1"));

        verify(projectWarrantyMapper).updateById(any(ProjectWarrantyDO.class));
        ProjectWarrantyDO opened = updates.get(0);
        assertEquals("OPEN", opened.getAfterSaleStatus());
        assertEquals(1, opened.getHistory().size());
        assertEquals("设备无法启动", opened.getProblem());

        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(opened);
        projectWarrantyService.startHandling(32L, action(300L, null, "已定位故障", "file:2"));

        verify(projectWarrantyMapper, org.mockito.Mockito.times(2)).updateById(any(ProjectWarrantyDO.class));
        assertEquals("PROCESSING", updates.get(1).getAfterSaleStatus());
    }

    @Test
    void missingOrCrossTenantSourceHasNoWrite() {
        when(projectDeliverySignoffMapper.selectById(eq(200L))).thenReturn(null);

        assertThrows(RuntimeException.class,
                () -> projectWarrantyService.createWarranty(30L, createRequest()));

        verify(projectWarrantyMapper, never()).insert(any(ProjectWarrantyDO.class));
        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void invalidStateHasNoWrite() {
        ProjectWarrantyDO warranty = activeWarranty();
        warranty.setAfterSaleStatus("OPEN");
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(warranty);

        assertThrows(RuntimeException.class,
                () -> projectWarrantyService.openCase(30L, action(300L, 31L, "重复问题")));

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void invisibleReadOrMutationFailsClosedBeforeAnyWriteOrAttachmentLookup() {
        when(projectWarrantyMapper.selectById(300L)).thenReturn(null);

        assertServiceException(() -> projectWarrantyService.getWarranty(300L), WARRANTY_NOT_EXISTS);

        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(null);
        assertServiceException(() -> projectWarrantyService.openCase(30L,
                action(300L, 31L, "设备无法启动", "hidden-project-file")), WARRANTY_NOT_EXISTS);

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        org.mockito.Mockito.verifyNoInteractions(projectAttachmentRecordMapper);
        verifyNoOperationLog();
    }

    @Test
    void mutationOperationLogUsesTrustedOperatorArgument() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectWarrantyMapper.updateById(any(ProjectWarrantyDO.class))).thenReturn(1);

        projectWarrantyService.openCase(30L, action(300L, 31L, "设备无法启动"));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(captor.capture());
        assertEquals(30L, captor.getValue().getOperatorUserId());
    }

    @Test
    void operationLogFailureIsPropagated() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectWarrantyMapper.updateById(any(ProjectWarrantyDO.class))).thenReturn(1);
        doThrow(new IllegalStateException("log failed"))
                .when(projectOperationLogService).createOperationLog(any());

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectWarrantyService.openCase(30L, action(300L, 31L, "设备无法启动")));

        assertEquals("log failed", failure.getMessage());
        verify(projectWarrantyMapper).updateById(any(ProjectWarrantyDO.class));
    }

    @Test
    void closePersistsTerminalStateAndRetainsHistory() {
        ProjectWarrantyDO warranty = activeWarranty();
        warranty.setAfterSaleStatus("RESOLVED");
        warranty.setHistory(Arrays.asList(
                history("OPEN_CASE", 30L, "设备无法启动"),
                history("START_HANDLING", 32L, "已定位故障"),
                history("RESOLVE_CASE", 32L, "已更换电源模块")));
        warranty.setHandlingRecords(Arrays.asList(
                handling(32L, "已定位故障"), handling(32L, "已更换电源模块")));
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(warranty);
        when(projectWarrantyMapper.updateById(any(ProjectWarrantyDO.class))).thenReturn(1);

        projectWarrantyService.close(30L, action(300L, null, null));

        ArgumentCaptor<ProjectWarrantyDO> captor = ArgumentCaptor.forClass(ProjectWarrantyDO.class);
        verify(projectWarrantyMapper).updateById(captor.capture());
        assertEquals("CLOSED", captor.getValue().getAfterSaleStatus());
        assertEquals(4, captor.getValue().getHistory().size());
        assertEquals("CLOSE_CASE", captor.getValue().getHistory().get(3).get("action"));
    }

    private ProjectWarrantyCreateReqVO createRequest() {
        ProjectWarrantyCreateReqVO request = new ProjectWarrantyCreateReqVO();
        request.setSignoffId(200L);
        return request;
    }

    private ProjectWarrantyActionReqVO action(Long warrantyId, Long responsibleUserId, String content,
            String... attachmentRefs) {
        ProjectWarrantyActionReqVO request = new ProjectWarrantyActionReqVO();
        request.setWarrantyId(warrantyId);
        request.setResponsibleUserId(responsibleUserId);
        request.setContent(content);
        request.setAttachmentRefs(Arrays.asList(attachmentRefs));
        return request;
    }

    private ProjectWarrantyActionReqVO action(Long warrantyId, Long responsibleUserId, String content) {
        return action(warrantyId, responsibleUserId, content, new String[0]);
    }

    private ProjectDeliverySignoffDO signoff() {
        return ProjectDeliverySignoffDO.builder().id(200L).projectId(100L)
                .status(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                .warrantyStartDate(LocalDate.of(2026, 8, 1))
                .warrantyEndDate(LocalDate.of(2027, 7, 31)).build();
    }

    private void assertCreateRejectedForSignoffStatus(String status) {
        ProjectDeliverySignoffDO source = signoff();
        source.setStatus(status);
        when(projectDeliverySignoffMapper.selectById(200L)).thenReturn(source);

        assertServiceException(() -> projectWarrantyService.createWarranty(30L, createRequest()),
                DELIVERY_SIGNOFF_STATUS_INVALID);

        verify(projectWarrantyMapper, never()).selectBySignoffIdForUpdate(any());
        verify(projectWarrantyMapper, never()).insert(any(ProjectWarrantyDO.class));
        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void crossProjectAttachmentReferenceCannotBePersisted() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectAttachmentRecordMapper.selectListByProjectIdAndFileUrls(
                eq(100L), eq(Collections.singletonList("other-project-file"))))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectWarrantyService.openCase(30L,
                        action(300L, 31L, "设备无法启动", "other-project-file")), ATTACHMENT_FILE_INVALID);

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void startHandlingRejectsAttachmentReferenceBeforeStateChange() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectAttachmentRecordMapper.selectListByProjectIdAndFileUrls(
                eq(100L), eq(Collections.singletonList("other-project-file"))))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectWarrantyService.startHandling(30L,
                        action(300L, null, "开始处理", "other-project-file")), ATTACHMENT_FILE_INVALID);

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void resolveRejectsAttachmentReferenceBeforeStateChange() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectAttachmentRecordMapper.selectListByProjectIdAndFileUrls(
                eq(100L), eq(Collections.singletonList("other-project-file"))))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectWarrantyService.resolve(30L,
                        action(300L, null, "解决问题", "other-project-file")), ATTACHMENT_FILE_INVALID);

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    @Test
    void closeRejectsAttachmentReferenceBeforeStateChange() {
        when(projectWarrantyMapper.selectByIdForUpdate(300L)).thenReturn(activeWarranty());
        when(projectAttachmentRecordMapper.selectListByProjectIdAndFileUrls(
                eq(100L), eq(Collections.singletonList("other-project-file"))))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectWarrantyService.close(30L,
                        action(300L, null, null, "other-project-file")), ATTACHMENT_FILE_INVALID);

        verify(projectWarrantyMapper, never()).updateById(any(ProjectWarrantyDO.class));
        verifyNoOperationLog();
    }

    private ProjectWarrantyDO activeWarranty() {
        return ProjectWarrantyDO.builder().id(300L).signoffId(200L).projectId(100L)
                .warrantyStartDate(LocalDate.of(2026, 8, 1))
                .warrantyEndDate(LocalDate.of(2027, 7, 31))
                .warrantyStatus("ACTIVE").afterSaleStatus("NONE")
                .attachmentRefs(Collections.emptyList())
                .handlingRecords(Collections.emptyList()).history(Collections.emptyList())
                .build();
    }

    private Map<String, Object> history(String action, Long operatorUserId, String content) {
        Map<String, Object> history = new java.util.LinkedHashMap<>();
        history.put("action", action);
        history.put("operatorUserId", operatorUserId);
        history.put("at", "2026-08-25T10:00:00");
        history.put("content", content);
        return history;
    }

    private Map<String, Object> handling(Long operatorUserId, String content) {
        Map<String, Object> handling = new java.util.LinkedHashMap<>();
        handling.put("operatorUserId", operatorUserId);
        handling.put("content", content);
        handling.put("attachmentRefs", Collections.emptyList());
        handling.put("at", "2026-08-25T10:00:00");
        return handling;
    }

    private void verifyNoOperationLog() {
        verify(projectOperationLogService, never()).createOperationLog(any());
    }
}
