package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormDefService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectFormDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormDefController projectFormDefController;

    @Mock
    private ProjectFormDefService projectFormDefService;

    @Test
    void testCreateFormDef() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO();
        when(projectFormDefService.createFormDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectFormDefController.createFormDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectFormDefService).createFormDef(eq(reqVO));
    }

    @Test
    void testUpdateFormDef() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectFormDefController.updateFormDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFormDefService).updateFormDef(eq(reqVO));
    }

    @Test
    void testDeleteFormDef() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectFormDefController.deleteFormDef(100L,
                    "remove duplicate configuration");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectFormDefService).deleteFormDef(eq(100L), eq(30L),
                    eq("remove duplicate configuration"));
        }
    }

    @Test
    void testGetFormDef() {
        when(projectFormDefService.getFormDef(eq(100L))).thenReturn(formDefDO());

        CommonResult<ProjectFormDefRespVO> result = projectFormDefController.getFormDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_apply", result.getData().getObjectCode());
        assertEquals("cost_apply_create", result.getData().getFormCode());
        assertEquals("Cost Apply Create", result.getData().getFormName());
        assertEquals("create", result.getData().getScene());
        verify(projectFormDefService).getFormDef(eq(100L));
    }

    @Test
    void testGetFormDefPage() {
        ProjectFormDefPageReqVO reqVO = new ProjectFormDefPageReqVO().setObjectCode("cost_apply");
        when(projectFormDefService.getFormDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(formDefDO()), 1L));

        CommonResult<PageResult<ProjectFormDefRespVO>> result = projectFormDefController.getFormDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("cost_apply_create", result.getData().getList().get(0).getFormCode());
        verify(projectFormDefService).getFormDefPage(eq(reqVO));
    }

    private ProjectFormDefSaveReqVO saveReqVO() {
        return new ProjectFormDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setFormCode("cost_apply_create")
                .setFormName("Cost Apply Create")
                .setScene("create")
                .setVersion(1)
                .setActiveFlag(true)
                .setLayoutConfig(Collections.singletonMap("columns", 2));
    }

    private ProjectFormDefDO formDefDO() {
        return ProjectFormDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .formCode("cost_apply_create")
                .formName("Cost Apply Create")
                .scene("create")
                .version(1)
                .activeFlag(true)
                .layoutConfig(Collections.singletonMap("columns", 2))
                .build();
    }

}
