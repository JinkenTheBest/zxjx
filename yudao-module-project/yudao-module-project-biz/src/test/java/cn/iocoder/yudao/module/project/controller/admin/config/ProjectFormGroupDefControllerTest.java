package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormGroupDefService;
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

class ProjectFormGroupDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormGroupDefController projectFormGroupDefController;

    @Mock
    private ProjectFormGroupDefService projectFormGroupDefService;

    @Test
    void testCreateFormGroupDef() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO();
        when(projectFormGroupDefService.createFormGroupDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectFormGroupDefController.createFormGroupDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectFormGroupDefService).createFormGroupDef(eq(reqVO));
    }

    @Test
    void testUpdateFormGroupDef() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectFormGroupDefController.updateFormGroupDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFormGroupDefService).updateFormGroupDef(eq(reqVO));
    }

    @Test
    void testDeleteFormGroupDef() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            result = projectFormGroupDefController.deleteFormGroupDef(100L,
                    "remove duplicate configuration");
        }

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFormGroupDefService).deleteFormGroupDef(eq(100L), eq(30L),
                eq("remove duplicate configuration"));
    }

    @Test
    void testGetFormGroupDef() {
        when(projectFormGroupDefService.getFormGroupDef(eq(100L))).thenReturn(formGroupDefDO());

        CommonResult<ProjectFormGroupDefRespVO> result = projectFormGroupDefController.getFormGroupDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals(10L, result.getData().getFormId());
        assertEquals("apply", result.getData().getGroupCode());
        assertEquals("Apply Info", result.getData().getGroupName());
        verify(projectFormGroupDefService).getFormGroupDef(eq(100L));
    }

    @Test
    void testGetFormGroupDefPage() {
        ProjectFormGroupDefPageReqVO reqVO = new ProjectFormGroupDefPageReqVO().setFormId(10L);
        when(projectFormGroupDefService.getFormGroupDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(formGroupDefDO()), 1L));

        CommonResult<PageResult<ProjectFormGroupDefRespVO>> result =
                projectFormGroupDefController.getFormGroupDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("apply", result.getData().getList().get(0).getGroupCode());
        verify(projectFormGroupDefService).getFormGroupDefPage(eq(reqVO));
    }

    private ProjectFormGroupDefSaveReqVO saveReqVO() {
        return new ProjectFormGroupDefSaveReqVO()
                .setFormId(10L)
                .setGroupCode("apply")
                .setGroupName("Apply Info")
                .setIcon("ep:document")
                .setCollapsible(true)
                .setDefaultExpand(true)
                .setSortNo(10);
    }

    private ProjectFormGroupDefDO formGroupDefDO() {
        return ProjectFormGroupDefDO.builder()
                .id(100L)
                .formId(10L)
                .groupCode("apply")
                .groupName("Apply Info")
                .icon("ep:document")
                .collapsible(true)
                .defaultExpand(true)
                .sortNo(10)
                .build();
    }

}
