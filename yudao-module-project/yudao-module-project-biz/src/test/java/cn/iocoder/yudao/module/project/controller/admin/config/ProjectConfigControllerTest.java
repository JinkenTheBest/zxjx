package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormConfigRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListConfigRespVO;
import cn.iocoder.yudao.module.project.service.config.ProjectConfigReadService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectConfigControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectConfigController projectConfigController;

    @Mock
    private ProjectConfigReadService projectConfigReadService;
    @Mock
    private PermissionApi permissionApi;

    @Test
    void testGetFormConfig_usesLoginUserRoles() {
        String objectCode = "cost_apply";
        String scene = "approve";
        Long loginUserId = 99L;
        ProjectFormConfigRespVO formConfig = new ProjectFormConfigRespVO();
        ProjectFormConfigRespVO.FormInfo formInfo = new ProjectFormConfigRespVO.FormInfo();
        formInfo.setFormCode("cost_apply_approve");
        formConfig.setForm(formInfo);
        when(permissionApi.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(asSet(200L, 201L));
        when(projectConfigReadService.getFormConfig(eq(objectCode), eq(scene), eq(loginUserId), eq(asSet(200L, 201L))))
                .thenReturn(formConfig);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectFormConfigRespVO> result = projectConfigController.getFormConfig(objectCode, scene);

            assertTrue(result.isSuccess());
            assertEquals("cost_apply_approve", result.getData().getForm().getFormCode());
            verify(permissionApi).getUserRoleIdListByUserId(eq(loginUserId));
            verify(projectConfigReadService).getFormConfig(eq(objectCode), eq(scene), eq(loginUserId),
                    eq(asSet(200L, 201L)));
        }
    }

    @Test
    void testGetListConfig_usesLoginUserRoles() {
        String objectCode = "cost_apply";
        String scene = "list";
        Long loginUserId = 99L;
        ProjectListConfigRespVO listConfig = new ProjectListConfigRespVO();
        ProjectListConfigRespVO.ViewInfo viewInfo = new ProjectListConfigRespVO.ViewInfo();
        viewInfo.setViewCode("cost_apply_default");
        listConfig.setView(viewInfo);
        when(permissionApi.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(asSet(200L));
        when(projectConfigReadService.getListConfig(eq(objectCode), eq(scene), eq(loginUserId), eq(asSet(200L))))
                .thenReturn(listConfig);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectListConfigRespVO> result = projectConfigController.getListConfig(objectCode, scene);

            assertTrue(result.isSuccess());
            assertEquals("cost_apply_default", result.getData().getView().getViewCode());
            verify(permissionApi).getUserRoleIdListByUserId(eq(loginUserId));
            verify(projectConfigReadService).getListConfig(eq(objectCode), eq(scene), eq(loginUserId),
                    eq(asSet(200L)));
        }
    }

}
