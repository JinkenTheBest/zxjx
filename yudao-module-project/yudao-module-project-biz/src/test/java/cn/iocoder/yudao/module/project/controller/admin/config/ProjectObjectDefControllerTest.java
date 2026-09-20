package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectObjectDefService;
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

class ProjectObjectDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectObjectDefController projectObjectDefController;

    @Mock
    private ProjectObjectDefService projectObjectDefService;

    @Test
    void testCreateObjectDef() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO();
        when(projectObjectDefService.createObjectDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectObjectDefController.createObjectDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectObjectDefService).createObjectDef(eq(reqVO));
    }

    @Test
    void testUpdateObjectDef() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectObjectDefController.updateObjectDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectObjectDefService).updateObjectDef(eq(reqVO));
    }

    @Test
    void testDeleteObjectDef_usesLoginUser() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            result = projectObjectDefController.deleteObjectDef(100L, "remove duplicate configuration");
        }

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectObjectDefService).deleteObjectDef(eq(100L), eq(30L),
                eq("remove duplicate configuration"));
    }

    @Test
    void testGetObjectDef() {
        when(projectObjectDefService.getObjectDef(eq(100L))).thenReturn(objectDefDO());

        CommonResult<ProjectObjectDefRespVO> result = projectObjectDefController.getObjectDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_apply", result.getData().getObjectCode());
        assertEquals("Cost Apply", result.getData().getObjectName());
        assertEquals("project_cost_apply", result.getData().getTableName());
        assertEquals(1, result.getData().getObjectType());
        verify(projectObjectDefService).getObjectDef(eq(100L));
    }

    @Test
    void testGetObjectDefPage() {
        ProjectObjectDefPageReqVO reqVO = new ProjectObjectDefPageReqVO().setObjectCode("cost_apply");
        when(projectObjectDefService.getObjectDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(objectDefDO()), 1L));

        CommonResult<PageResult<ProjectObjectDefRespVO>> result = projectObjectDefController.getObjectDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("cost_apply", result.getData().getList().get(0).getObjectCode());
        verify(projectObjectDefService).getObjectDefPage(eq(reqVO));
    }

    private ProjectObjectDefSaveReqVO saveReqVO() {
        return new ProjectObjectDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setObjectName("Cost Apply")
                .setTableName("project_cost_apply")
                .setObjectType(1);
    }

    private ProjectObjectDefDO objectDefDO() {
        return ProjectObjectDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .objectName("Cost Apply")
                .tableName("project_cost_apply")
                .objectType(1)
                .enableProcess(true)
                .defaultProcessKey("project_cost_apply")
                .status(0)
                .build();
    }

}
