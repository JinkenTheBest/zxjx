package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentObjectAdapter;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import javax.validation.ConstraintViolation;
import javax.validation.Valid;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.lang.reflect.Parameter;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_BIZ_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_OBJECT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAttachmentRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAttachmentRecordServiceImpl service;

    @Mock
    private ProjectAttachmentRecordMapper attachmentMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Mock
    private FileApi fileApi;
    @Mock
    private ProjectAttachmentObjectAdapter projectAdapter;

    @BeforeEach
    void setUpAdapters() {
        when(projectAdapter.getObjectCode()).thenReturn("project_base");
        ReflectionTestUtils.setField(service, "objectAdapters", Collections.singletonList(projectAdapter));
        service.initObjectAdapters();
    }

    @Test
    void testCreate_resolvesVisibleProjectAndStoresMetadata() {
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        String normalizedRemark = repeat("\uD83D\uDE00", 500);
        reqVO.setRemark("\u3000" + normalizedRemark + "\u3000");
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(20L);
        when(projectBaseMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(fileApi.validateFile(eq(reqVO.getFileUrl()), eq(reqVO.getFileName()),
                eq(reqVO.getFileType()), eq(reqVO.getFileSize()))).thenReturn(
                FileValidationRespDTO.builder().id(900L).name("canonical.jpg")
                        .url("https://files.example.com/canonical.jpg")
                        .type("image/jpeg").size(1024L).build());
        doAnswer(invocation -> {
            ProjectAttachmentRecordDO record = invocation.getArgument(0);
            record.setId(100L);
            return 1;
        }).when(attachmentMapper).insert(any(ProjectAttachmentRecordDO.class));

        Long id = service.create(reqVO, 30L);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectAttachmentRecordDO> captor = ArgumentCaptor.forClass(ProjectAttachmentRecordDO.class);
        verify(attachmentMapper).insert(captor.capture());
        assertEquals("project_base", captor.getValue().getObjectCode());
        assertEquals(20L, captor.getValue().getBizId());
        assertEquals(20L, captor.getValue().getProjectId());
        assertEquals("canonical.jpg", captor.getValue().getFileName());
        assertEquals("https://files.example.com/canonical.jpg", captor.getValue().getFileUrl());
        assertEquals(30L, captor.getValue().getUploadUserId());
        assertEquals(normalizedRemark, captor.getValue().getRemark());
        verify(projectBaseMapper).selectByIdForUpdate(eq(20L));
    }

    @Test
    void testCreate_501SupplementaryCodePointsFailsWithInvalidParamBeforeCollaborators() {
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        reqVO.setRemark("\u3000" + repeat("\uD83D\uDE00", 501) + "\u3000");

        assertInvalidParam(() -> service.create(reqVO, 30L), "备注不能超过 500 个字符");

        verify(projectAdapter, never()).findProjectId(any());
        verifyNoInteractions(projectBaseMapper, fileApi, attachmentMapper, operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreate_nonSingleInsertRowsFailsLoudly(int actualRows) {
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(20L);
        when(projectBaseMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(fileApi.validateFile(eq(reqVO.getFileUrl()), eq(reqVO.getFileName()),
                eq(reqVO.getFileType()), eq(reqVO.getFileSize()))).thenReturn(
                FileValidationRespDTO.builder().id(900L).name("canonical.jpg")
                        .url("https://files.example.com/canonical.jpg")
                        .type("image/jpeg").size(1024L).build());
        when(attachmentMapper.insert(any(ProjectAttachmentRecordDO.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.create(reqVO, 30L));

        assertEquals("附件记录写入影响行数异常: actualRows=" + actualRows, failure.getMessage());
    }

    @Test
    void testCreate_rejectsUnsupportedObject() {
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        reqVO.setObjectCode("project_contract");

        assertServiceException(() -> service.create(reqVO, 30L), ATTACHMENT_OBJECT_INVALID);

        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void testCreate_rejectsMissingBusinessRecord() {
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(null);

        assertServiceException(() -> service.create(validReqVO(), 30L), ATTACHMENT_BIZ_RECORD_NOT_EXISTS);

        verify(projectBaseMapper, never()).selectByIdForUpdate(any());
        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void testCreate_rejectsInvisibleProject() {
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(20L);

        assertServiceException(() -> service.create(validReqVO(), 30L), PROJECT_NOT_EXISTS);

        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void testCreate_rejectsFileOutsideInfrastructureOrForgedMetadata() {
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(20L);
        when(projectBaseMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(fileApi.validateFile(eq(reqVO.getFileUrl()), eq(reqVO.getFileName()),
                eq(reqVO.getFileType()), eq(reqVO.getFileSize()))).thenReturn(null);

        assertServiceException(() -> service.create(reqVO, 30L), ATTACHMENT_FILE_INVALID);

        verify(attachmentMapper, never()).insert(any(ProjectAttachmentRecordDO.class));
    }

    @Test
    void testCreate_serviceContractCascadesRequestValidation() throws NoSuchMethodException {
        boolean cascadesValidation = ProjectAttachmentRecordService.class
                .getMethod("create", ProjectAttachmentRecordSaveReqVO.class, Long.class)
                .getParameters()[0]
                .isAnnotationPresent(Valid.class);

        assertTrue(cascadesValidation);
    }

    @Test
    void testDelete_blankReasonFailsBeforeLookup() {
        assertServiceException(() -> service.delete(100L, 30L, "\u3000"), ATTACHMENT_REASON_REQUIRED);

        verify(attachmentMapper, never()).selectById(any());
        verify(attachmentMapper, never()).deleteById(any(Long.class));
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDelete_serviceContractKeepsNotBlankWithoutUtf16SizeConstraint() throws NoSuchMethodException {
        Parameter reasonParameter = ProjectAttachmentRecordService.class
                .getMethod("delete", Long.class, Long.class, String.class)
                .getParameters()[2];

        assertTrue(reasonParameter.isAnnotationPresent(NotBlank.class));
        assertFalse(reasonParameter.isAnnotationPresent(Size.class));
    }

    @Test
    void testDelete_500SupplementaryCodePointsUsesNormalizedFullReason() {
        String normalizedReason = repeat("\uD83D\uDE00", 500);
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .id(100L).objectCode("project_base").bizId(20L).projectId(20L)
                .fileName("验收照片.jpg").fileUrl("https://files.example.com/acceptance.jpg")
                .build();
        when(attachmentMapper.selectById(eq(100L))).thenReturn(record);
        when(attachmentMapper.deleteById(eq(100L))).thenReturn(1);

        service.delete(100L, 30L, "\u3000" + normalizedReason + "\u3000");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(captor.capture());
        assertEquals(normalizedReason, captor.getValue().getReason());
    }

    @Test
    void testDelete_501SupplementaryCodePointsFailsBeforePersistence() {
        String reason = "\u3000" + repeat("\uD83D\uDE00", 501) + "\u3000";

        assertInvalidParam(() -> service.delete(100L, 30L, reason), "删除原因不能超过 500 个字符");

        verifyNoInteractions(attachmentMapper, operationLogService);
    }

    @Test
    void testDelete_crossTenantOrMissingRecordRejected() {
        assertServiceException(() -> service.delete(100L, 30L, "录入错误"), ATTACHMENT_RECORD_NOT_EXISTS);

        verify(attachmentMapper, never()).deleteById(any(Long.class));
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDelete_logicallyDeletesAssociationAndLogsReason() {
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .id(100L).objectCode("project_base").bizId(20L).projectId(20L)
                .fileName("验收照片.jpg").fileUrl("https://files.example.com/acceptance.jpg")
                .build();
        when(attachmentMapper.selectById(eq(100L))).thenReturn(record);
        when(attachmentMapper.deleteById(eq(100L))).thenReturn(1);

        service.delete(100L, 30L, "录入错误");

        verify(attachmentMapper).deleteById(eq(100L));
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(captor.capture());
        assertEquals("attachment_delete", captor.getValue().getActionType());
        assertEquals("录入错误", captor.getValue().getReason());
        assertEquals(30L, captor.getValue().getOperatorUserId());
        assertEquals(20L, captor.getValue().getProjectId());
        assertEquals("验收照片.jpg", captor.getValue().getBeforeSnapshot().get("fileName"));
        assertEquals(Collections.singletonMap("deleted", true), captor.getValue().getAfterSnapshot());
    }

    @Test
    void testDelete_zeroAffectedRowsFailsWithoutSuccessLog() {
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .id(100L).objectCode("project_base").bizId(20L).projectId(20L)
                .fileName("验收照片.jpg").fileUrl("https://files.example.com/acceptance.jpg")
                .build();
        when(attachmentMapper.selectById(eq(100L))).thenReturn(record);
        when(attachmentMapper.deleteById(eq(100L))).thenReturn(0);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.delete(100L, 30L, "录入错误"));

        assertEquals("附件记录删除影响行数异常: actualRows=0", failure.getMessage());
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDelete_multipleAffectedRowsFailsWithoutSuccessLog() {
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .id(100L).objectCode("project_base").bizId(20L).projectId(20L)
                .fileName("验收照片.jpg").fileUrl("https://files.example.com/acceptance.jpg")
                .build();
        when(attachmentMapper.selectById(eq(100L))).thenReturn(record);
        when(attachmentMapper.deleteById(eq(100L))).thenReturn(2);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.delete(100L, 30L, "录入错误"));

        assertEquals("附件记录删除影响行数异常: actualRows=2", failure.getMessage());
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testList_validatesObjectAndReturnsDeterministicMapperOrder() {
        ProjectAttachmentRecordDO newest = record(102L, LocalDateTime.of(2026, 7, 15, 12, 0));
        ProjectAttachmentRecordDO older = record(101L, LocalDateTime.of(2026, 7, 15, 11, 0));
        when(projectAdapter.findProjectId(eq(20L))).thenReturn(20L);
        when(projectBaseMapper.selectById(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(attachmentMapper.selectListByObjectCodeAndBizId(eq("project_base"), eq(20L)))
                .thenReturn(Arrays.asList(newest, older));

        List<ProjectAttachmentRecordDO> result = service.list("project_base", 20L);

        assertEquals(Arrays.asList(102L, 101L), Arrays.asList(result.get(0).getId(), result.get(1).getId()));
        verify(attachmentMapper).selectListByObjectCodeAndBizId(eq("project_base"), eq(20L));
    }

    @Test
    void testSaveRequestMetadataValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        assertInvalid(validator, "fileName", "");
        assertInvalid(validator, "fileName", repeat("x", 201));
        assertInvalid(validator, "fileUrl", "javascript:alert(1)");
        assertInvalid(validator, "fileUrl", repeat("x", 501));
        assertInvalid(validator, "fileType", "not-a-mime");
        assertInvalid(validator, "fileType", repeat("x", 65));
        assertInvalid(validator, "fileSize", -1L);
        assertInvalid(validator, "fileSize", 16L * 1024 * 1024 + 1);
    }

    @Test
    void testSaveRequestRemarkDoesNotUseUtf16Length() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        ProjectAttachmentRecordSaveReqVO reqVO = validReqVO();
        reqVO.setRemark(repeat("\uD83D\uDE00", 500));

        Set<ConstraintViolation<ProjectAttachmentRecordSaveReqVO>> violations = validator.validate(reqVO);

        assertTrue(violations.stream().noneMatch(violation -> "remark".equals(violation.getPropertyPath().toString())),
                "500 Unicode code points should be valid even when they use surrogate pairs");
    }

    private void assertInvalidParam(Executable executable, String message) {
        ServiceException failure = assertThrows(ServiceException.class, executable);
        assertEquals(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), failure.getCode());
        assertEquals(message, failure.getMessage());
    }

    private void assertInvalid(Validator validator, String fieldName, Object invalidValue) {
        ProjectAttachmentRecordSaveReqVO copy = validReqVO();
        ReflectionTestUtils.setField(copy, fieldName, invalidValue);
        Set<ConstraintViolation<ProjectAttachmentRecordSaveReqVO>> violations = validator.validate(copy);
        assertFalse(violations.isEmpty(), fieldName + " should be invalid");
    }

    private ProjectAttachmentRecordSaveReqVO validReqVO() {
        ProjectAttachmentRecordSaveReqVO reqVO = new ProjectAttachmentRecordSaveReqVO();
        reqVO.setObjectCode("project_base");
        reqVO.setBizId(20L);
        reqVO.setFileName("验收照片.jpg");
        reqVO.setFileUrl("https://files.example.com/acceptance.jpg");
        reqVO.setFileType("image/jpeg");
        reqVO.setFileSize(1024L);
        return reqVO;
    }

    private ProjectAttachmentRecordDO record(Long id, LocalDateTime uploadTime) {
        return ProjectAttachmentRecordDO.builder().id(id).uploadTime(uploadTime).build();
    }

    private String repeat(String value, int count) {
        return String.join("", Collections.nCopies(count, value));
    }

}
