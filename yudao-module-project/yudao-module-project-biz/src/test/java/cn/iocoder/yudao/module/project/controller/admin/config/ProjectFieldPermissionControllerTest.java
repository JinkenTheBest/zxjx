package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFieldPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectFieldPermissionControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFieldPermissionController projectFieldPermissionController;

    @Mock
    private ProjectFieldPermissionService projectFieldPermissionService;

    @Test
    void testCreateFieldPermission() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO();
        when(projectFieldPermissionService.createFieldPermission(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectFieldPermissionController.createFieldPermission(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectFieldPermissionService).createFieldPermission(eq(reqVO));
    }

    @Test
    void testUpdateFieldPermission() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectFieldPermissionController.updateFieldPermission(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFieldPermissionService).updateFieldPermission(eq(reqVO));
    }

    @Test
    void testDeleteFieldPermission_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectFieldPermissionController.deleteFieldPermission(100L,
                    "remove duplicate configuration");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectFieldPermissionService).deleteFieldPermission(eq(100L), eq(30L),
                    eq("remove duplicate configuration"));
        }
    }

    @Test
    void testGetFieldPermission() {
        when(projectFieldPermissionService.getFieldPermission(eq(100L))).thenReturn(fieldPermissionDO());

        CommonResult<ProjectFieldPermissionRespVO> result =
                projectFieldPermissionController.getFieldPermission(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_apply", result.getData().getObjectCode());
        assertEquals("amount", result.getData().getFieldCode());
        assertEquals("approve", result.getData().getScene());
        assertEquals(200L, result.getData().getRoleId());
        assertEquals(null, result.getData().getUserId());
        assertFalse(result.getData().getVisible());
        assertFalse(result.getData().getEditable());
        verify(projectFieldPermissionService).getFieldPermission(eq(100L));
    }

    @Test
    void testGetFieldPermissionPage() {
        ProjectFieldPermissionPageReqVO reqVO = new ProjectFieldPermissionPageReqVO().setObjectCode("cost_apply");
        when(projectFieldPermissionService.getFieldPermissionPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(fieldPermissionDO()), 1L));

        CommonResult<PageResult<ProjectFieldPermissionRespVO>> result =
                projectFieldPermissionController.getFieldPermissionPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("cost_apply", result.getData().getList().get(0).getObjectCode());
        verify(projectFieldPermissionService).getFieldPermissionPage(eq(reqVO));
    }

    private ProjectFieldPermissionSaveReqVO saveReqVO() {
        return new ProjectFieldPermissionSaveReqVO()
                .setObjectCode("cost_apply")
                .setFieldCode("amount")
                .setScene("approve")
                .setRoleId(200L)
                .setVisible(false)
                .setEditable(false);
    }

    private ProjectFieldPermissionDO fieldPermissionDO() {
        return ProjectFieldPermissionDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .fieldCode("amount")
                .scene("approve")
                .roleId(200L)
                .visible(false)
                .editable(false)
                .build();
    }

}
