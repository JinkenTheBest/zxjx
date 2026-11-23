package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationAttachmentReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMobileApplicationAttachmentServiceTest extends BaseMockitoUnitTest {

    private static final String MATERIAL = "project_material_requisition";
    private static final long USER = 30L;
    private static final long BIZ = 100L;
    private static final String URL = "https://files.example.com/a.txt";

    @InjectMocks private ProjectMobileApplicationAttachmentService service;
    @Mock private ProjectCostApplyMapper costMapper;
    @Mock private ProjectMaterialRequisitionMapper materialMapper;
    @Mock private ProjectAttachmentRecordMapper attachmentMapper;
    @Mock private PermissionCommonApi permissionApi;
    @Mock private FileApi fileApi;
    @Mock private ProjectOperationLogService operationLogService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "actionPolicy", new ProjectApplicationActionPolicy());
    }

    @Test
    void createAllowsCompanyDraftAndUsesCanonicalFileMetadata() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        when(fileApi.findUploadedFile(URL, "a.txt", USER)).thenReturn(file());
        when(attachmentMapper.selectListByObjectCodeAndBizId(MATERIAL, BIZ)).thenReturn(Collections.emptyList());
        doAnswer(invocation -> {
            ProjectAttachmentRecordDO record = invocation.getArgument(0);
            record.setId(201L);
            return 1;
        }).when(attachmentMapper).insert(any(ProjectAttachmentRecordDO.class));

        assertEquals(201L, service.create(request(), USER));
        ArgumentCaptor<ProjectAttachmentRecordDO> captured = ArgumentCaptor.forClass(ProjectAttachmentRecordDO.class);
        verify(attachmentMapper).insert(captured.capture());
        assertNull(captured.getValue().getProjectId());
        assertEquals("text/plain", captured.getValue().getFileType());
        assertEquals(12L, captured.getValue().getFileSize());
        assertEquals(BIZ, captured.getValue().getBizId());
    }

    @Test
    void createRejectsAnotherPersonsDraft() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("31", "draft", true));
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verifyNoInteractions(fileApi, attachmentMapper);
    }

    @Test
    void createRejectsSubmittedAndObsoleteDraft() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(
                application("30", "submitted", true), application("30", "draft", false));
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verifyNoInteractions(fileApi, attachmentMapper);
    }

    @Test
    void retryOfSameFileReturnsExistingRecord() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        when(fileApi.findUploadedFile(URL, "a.txt", USER)).thenReturn(file());
        when(attachmentMapper.selectListByObjectCodeAndBizId(MATERIAL, BIZ)).thenReturn(
                Collections.singletonList(ProjectAttachmentRecordDO.builder().id(201L).fileUrl(URL).build()));

        assertEquals(201L, service.create(request(), USER));
        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void deletionRequiresOwnershipOfTheAssociatedApplication() {
        allowWrite();
        when(attachmentMapper.selectById(201L)).thenReturn(ProjectAttachmentRecordDO.builder()
                .id(201L).objectCode(MATERIAL).bizId(BIZ).build());
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("31", "draft", true));

        assertThrows(ServiceException.class, () -> service.delete(201L, USER));
        verify(attachmentMapper, never()).deleteById(anyLong());
        verifyNoInteractions(operationLogService);
    }

    @Test
    void administratorCanReadAnotherPersonsApplicationWithoutGettingWriteAccess() {
        when(permissionApi.hasAnyRoles(USER, "tenant_admin", "super_admin")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(USER, "project:material-requisition:query")).thenReturn(true);
        when(materialMapper.selectById(BIZ)).thenReturn(application("31", "submitted", true));
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder().id(201L).build();
        when(attachmentMapper.selectListByObjectCodeAndBizId(MATERIAL, BIZ))
                .thenReturn(Collections.singletonList(record));

        assertEquals(Collections.singletonList(record), service.list(MATERIAL, BIZ, USER));
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("31", "draft", true));
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void ordinaryUserCannotReadAnotherPersonsApplication() {
        when(materialMapper.selectById(BIZ)).thenReturn(application("31", "draft", true));
        assertThrows(ServiceException.class, () -> service.list(MATERIAL, BIZ, USER));
        verifyNoInteractions(attachmentMapper);
    }

    @Test
    void costApplicationRequiresItsOwnPermissionAndOwner() {
        ProjectMobileApplicationAttachmentReqVO request = request();
        request.setObjectCode("project_cost_apply");
        assertThrows(ServiceException.class, () -> service.create(request, USER));
        verifyNoInteractions(costMapper, fileApi, attachmentMapper);
        when(permissionApi.hasAnyPermissions(USER, "project:cost-apply:update"))
                .thenReturn(true);
        ProjectCostApplyDO other = ProjectCostApplyDO.builder().id(BIZ).applicantUserId(31L)
                .approvalStatus("draft").latestFlag(true).build();
        other.setCreator("31");
        when(costMapper.selectByIdForUpdate(BIZ)).thenReturn(other);
        assertThrows(ServiceException.class, () -> service.create(request, USER));
        verifyNoInteractions(fileApi, attachmentMapper);
    }

    @Test
    void missingFileCannotBeAssociated() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verifyNoInteractions(attachmentMapper);
    }

    @Test
    void filesUploadedByAnotherUserCannotBeAttached() {
        allowWrite();
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        when(fileApi.findUploadedFile(URL, "a.txt", USER)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verify(fileApi).findUploadedFile(URL, "a.txt", USER);
        verifyNoInteractions(attachmentMapper);
    }

    @Test
    void createPermissionAloneCannotModifyAnExistingDraft() {
        assertThrows(ServiceException.class, () -> service.create(request(), USER));
        verifyNoInteractions(materialMapper, fileApi, attachmentMapper);

        when(attachmentMapper.selectById(201L)).thenReturn(ProjectAttachmentRecordDO.builder()
                .id(201L).objectCode(MATERIAL).bizId(BIZ).build());
        assertThrows(ServiceException.class, () -> service.delete(201L, USER));
        verify(attachmentMapper, never()).deleteById(anyLong());
        verifyNoInteractions(materialMapper, operationLogService);
    }

    @Test
    void initialAttachmentUsesNewDraftOwnerAndUploadedFile() {
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        when(fileApi.findUploadedFile(URL, "a.txt", USER)).thenReturn(file());
        when(attachmentMapper.selectListByObjectCodeAndBizId(MATERIAL, BIZ)).thenReturn(Collections.emptyList());
        doAnswer(invocation -> {
            ProjectAttachmentRecordDO record = invocation.getArgument(0);
            record.setId(202L);
            return 1;
        }).when(attachmentMapper).insert(any(ProjectAttachmentRecordDO.class));
        assertEquals(202L, service.createForValidatedDraft(request(), USER));
        verify(fileApi).findUploadedFile(URL, "a.txt", USER);
        verifyNoInteractions(permissionApi);
    }

    @Test
    void initialAttachmentCannotAssociateAnotherUsersDraftOrMissingFile() {
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(
                application("31", "draft", true), application("30", "draft", true));
        assertThrows(ServiceException.class, () -> service.createForValidatedDraft(request(), USER));
        assertThrows(ServiceException.class, () -> service.createForValidatedDraft(request(), USER));
        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void ownerCanDeleteDraftAttachmentAndCreateAuditLog() {
        allowWrite();
        when(attachmentMapper.selectById(201L)).thenReturn(ProjectAttachmentRecordDO.builder()
                .id(201L).objectCode(MATERIAL).bizId(BIZ).fileName("a.txt").fileUrl(URL).build());
        when(materialMapper.selectByIdForUpdate(BIZ)).thenReturn(application("30", "draft", true));
        when(attachmentMapper.deleteById(201L)).thenReturn(1);
        service.delete(201L, USER);
        verify(attachmentMapper).deleteById(201L);
        verify(operationLogService).createOperationLog(any());
    }

    private void allowWrite() {
        when(permissionApi.hasAnyPermissions(USER, "project:material-requisition:update")).thenReturn(true);
    }

    private ProjectMaterialRequisitionDO application(String creator, String status, boolean latest) {
        ProjectMaterialRequisitionDO application = ProjectMaterialRequisitionDO.builder()
                .id(BIZ).applicantUserId(Long.valueOf(creator)).approvalStatus(status).latestFlag(latest).build();
        application.setCreator(creator);
        return application;
    }

    private ProjectMobileApplicationAttachmentReqVO request() {
        ProjectMobileApplicationAttachmentReqVO request = new ProjectMobileApplicationAttachmentReqVO();
        request.setObjectCode(MATERIAL);
        request.setBizId(BIZ);
        request.setFileName("a.txt");
        request.setFileUrl(URL);
        return request;
    }

    private FileValidationRespDTO file() {
        return FileValidationRespDTO.builder().name("a.txt").url(URL).type("text/plain").size(12L).build();
    }
}
