package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormFieldDefService;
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

class ProjectFormFieldDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormFieldDefController projectFormFieldDefController;

    @Mock
    private ProjectFormFieldDefService projectFormFieldDefService;

    @Test
    void testCreateFormFieldDef() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO();
        when(projectFormFieldDefService.createFormFieldDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectFormFieldDefController.createFormFieldDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectFormFieldDefService).createFormFieldDef(eq(reqVO));
    }

    @Test
    void testUpdateFormFieldDef() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectFormFieldDefController.updateFormFieldDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFormFieldDefService).updateFormFieldDef(eq(reqVO));
    }

    @Test
    void testDeleteFormFieldDef() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            result = projectFormFieldDefController.deleteFormFieldDef(100L,
                    "remove duplicate configuration");
        }

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFormFieldDefService).deleteFormFieldDef(eq(100L), eq(30L),
                eq("remove duplicate configuration"));
    }

    @Test
    void testGetFormFieldDef() {
        when(projectFormFieldDefService.getFormFieldDef(eq(100L))).thenReturn(formFieldDefDO());

        CommonResult<ProjectFormFieldDefRespVO> result = projectFormFieldDefController.getFormFieldDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals(10L, result.getData().getFormId());
        assertEquals(30L, result.getData().getGroupId());
        assertEquals("amount", result.getData().getFieldCode());
        assertEquals("money-input", result.getData().getComponentType());
        verify(projectFormFieldDefService).getFormFieldDef(eq(100L));
    }

    @Test
    void testGetFormFieldDefPage() {
        ProjectFormFieldDefPageReqVO reqVO = new ProjectFormFieldDefPageReqVO().setFormId(10L);
        when(projectFormFieldDefService.getFormFieldDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(formFieldDefDO()), 1L));

        CommonResult<PageResult<ProjectFormFieldDefRespVO>> result =
                projectFormFieldDefController.getFormFieldDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("amount", result.getData().getList().get(0).getFieldCode());
        verify(projectFormFieldDefService).getFormFieldDefPage(eq(reqVO));
    }

    private ProjectFormFieldDefSaveReqVO saveReqVO() {
        return new ProjectFormFieldDefSaveReqVO()
                .setFormId(10L)
                .setGroupId(30L)
                .setFieldCode("amount")
                .setComponentType("money-input")
                .setLabel("Apply Amount")
                .setSpan(12)
                .setRequired(true)
                .setReadonly(false)
                .setHidden(false)
                .setSortNo(10);
    }

    private ProjectFormFieldDefDO formFieldDefDO() {
        return ProjectFormFieldDefDO.builder()
                .id(100L)
                .formId(10L)
                .groupId(30L)
                .fieldCode("amount")
                .componentType("money-input")
                .label("Apply Amount")
                .span(12)
                .required(true)
                .readonly(false)
                .hidden(false)
                .sortNo(10)
                .build();
    }

}
