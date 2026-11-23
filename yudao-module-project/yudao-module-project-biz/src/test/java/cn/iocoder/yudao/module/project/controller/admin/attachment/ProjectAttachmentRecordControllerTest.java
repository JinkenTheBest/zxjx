package cn.iocoder.yudao.module.project.controller.admin.attachment;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordResponseAssembler;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.lang.reflect.Parameter;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectAttachmentRecordControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAttachmentRecordController controller;

    @Mock
    private ProjectAttachmentRecordService service;
    @Mock
    private PermissionCommonApi permissionApi;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    private ProjectAttachmentRecordResponseAssembler responseAssembler;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        responseAssembler = new ProjectAttachmentRecordResponseAssembler();
        ReflectionTestUtils.setField(responseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(controller, "responseAssembler", responseAssembler);
    }

    @Test
    void testCreateDelegatesWithCurrentOperator() {
        ProjectAttachmentRecordSaveReqVO reqVO = new ProjectAttachmentRecordSaveReqVO();
        when(service.create(eq(reqVO), eq(30L))).thenReturn(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            CommonResult<Long> result = controller.create(reqVO);
            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
        }
    }

    @Test
    void testDeleteDelegatesReasonAndCurrentOperator() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            CommonResult<Boolean> result = controller.delete(100L, "录入错误");
            assertTrue(result.isSuccess());
            verify(service).delete(eq(100L), eq(30L), eq("录入错误"));
        }
    }

    @Test
    void testDelete_500SupplementaryCodePointsDelegatesToService() {
        String reason = repeat("\uD83D\uDE00", 500);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = controller.delete(100L, reason);

            assertTrue(result.isSuccess());
            verify(service).delete(eq(100L), eq(30L), eq(reason));
        }
    }

    @Test
    void testDelete_reasonKeepsNotBlankWithoutUtf16SizeConstraint() throws NoSuchMethodException {
        Parameter reasonParameter = ProjectAttachmentRecordController.class
                .getMethod("delete", Long.class, String.class)
                .getParameters()[1];

        assertTrue(reasonParameter.isAnnotationPresent(NotBlank.class));
        assertFalse(reasonParameter.isAnnotationPresent(Size.class));
    }

    @Test
    void testListConvertsRecords() {
        when(service.list(eq("project_base"), eq(20L))).thenReturn(Collections.singletonList(
                ProjectAttachmentRecordDO.builder().id(100L).fileName("验收照片.jpg").build()));

        CommonResult<List<ProjectAttachmentRecordRespVO>> result = controller.list("project_base", 20L);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(100L, result.getData().get(0).getId());
        assertEquals("验收照片.jpg", result.getData().get(0).getFileName());
        verifyNoInteractions(adminUserApi, projectBaseMapper);
    }

    @Test
    void testAdministratorReadsAttachmentsWithoutDepartmentScope() {
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(service.list("project_cost_apply", 20L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return Collections.emptyList();
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertTrue(controller.list("project_cost_apply", 20L).getData().isEmpty());
        }
        assertNull(DataPermissionContextHolder.get());
    }

    @Test
    void testOrdinaryUserRetainsDepartmentScopeForAttachments() {
        when(service.list("project_cost_apply", 20L)).thenAnswer(call -> {
            assertNull(DataPermissionContextHolder.get());
            return Collections.emptyList();
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(31L);
            assertTrue(controller.list("project_cost_apply", 20L).getData().isEmpty());
        }
    }

    @Test
    void testListFillsUploadNamesOnceAndPreservesFileMetadata() {
        LocalDateTime uploadedAt = LocalDateTime.of(2026, 8, 31, 10, 20, 30);
        ProjectAttachmentRecordDO first = ProjectAttachmentRecordDO.builder().id(101L)
                .objectCode("project_base").bizId(20L).fileName("验收照片.jpg")
                .fileUrl("https://example.test/file.jpg?token=original").fileSize(1234L)
                .fileType("image/jpeg").uploadUserId(30L).uploadTime(uploadedAt).remark("现场附件").build();
        ProjectAttachmentRecordDO second = ProjectAttachmentRecordDO.builder().id(100L).uploadUserId(30L).build();
        when(service.list("project_base", 20L)).thenReturn(Arrays.asList(first, second));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("上传人员");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));

        List<ProjectAttachmentRecordRespVO> responses = controller.list("project_base", 20L).getData();

        assertEquals(2, responses.size());
        ProjectAttachmentRecordRespVO response = responses.get(0);
        assertEquals(101L, response.getId());
        assertEquals(100L, responses.get(1).getId());
        assertEquals("project_base", response.getObjectCode());
        assertEquals(20L, response.getBizId());
        assertEquals("验收照片.jpg", response.getFileName());
        assertEquals(first.getFileUrl(), response.getFileUrl());
        assertEquals(1234L, response.getFileSize());
        assertEquals("image/jpeg", response.getFileType());
        assertEquals(30L, response.getUploadUserId());
        assertEquals(uploadedAt, response.getUploadTime());
        assertEquals("现场附件", response.getRemark());
        assertEquals("上传人员", response.getUploadUserName());
        assertEquals("上传人员", responses.get(1).getUploadUserName());
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verifyNoMoreInteractions(adminUserApi);
    }

    @Test
    void testMissingUploadUserIsNotReplacedWithId() {
        ProjectAttachmentRecordRespVO response = new ProjectAttachmentRecordRespVO();
        response.setUploadUserId(31L);
        ProjectAttachmentRecordRespVO optional = new ProjectAttachmentRecordRespVO();
        List<ProjectAttachmentRecordRespVO> responses = Arrays.asList(response, optional);

        assertSame(responses, responseAssembler.fill(responses));

        assertEquals(31L, response.getUploadUserId());
        assertNull(response.getUploadUserName());
        assertNull(optional.getUploadUserName());
        verify(adminUserApi).getUserMap(Collections.singletonList(31L));
        verifyNoMoreInteractions(adminUserApi);
    }

    @Test
    void testEmptyListDoesNotLoadNames() {
        when(service.list("project_base", 20L)).thenReturn(Collections.emptyList());

        assertTrue(controller.list("project_base", 20L).getData().isEmpty());

        verifyNoInteractions(adminUserApi, projectBaseMapper);
    }

    @Test
    void testRejectedBusinessQueryDoesNotLoadNames() {
        RuntimeException failure = new IllegalStateException("record is not visible");
        when(service.list("project_base", 20L)).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> controller.list("project_base", 20L)));
        verifyNoInteractions(adminUserApi, projectBaseMapper);
    }

    @Test
    void testNameLookupFailureIsNotConvertedToSuccessfulEmptyNames() {
        ProjectAttachmentRecordRespVO response = new ProjectAttachmentRecordRespVO();
        response.setUploadUserId(30L);
        RuntimeException failure = new IllegalStateException("user lookup failed");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> responseAssembler.fill(Collections.singletonList(response))));
    }

    @Test
    void testListDoesNotRequireQueryOperationPermission() throws NoSuchMethodException {
        assertNull(ProjectAttachmentRecordController.class
                .getMethod("list", String.class, Long.class).getAnnotation(PreAuthorize.class));
    }

    private String repeat(String value, int count) {
        return String.join("", Collections.nCopies(count, value));
    }

}
