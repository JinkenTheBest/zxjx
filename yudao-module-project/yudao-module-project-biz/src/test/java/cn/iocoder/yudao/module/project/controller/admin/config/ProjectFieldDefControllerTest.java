package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFieldDefService;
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

class ProjectFieldDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFieldDefController projectFieldDefController;

    @Mock
    private ProjectFieldDefService projectFieldDefService;

    @Test
    void testCreateFieldDef() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO();
        when(projectFieldDefService.createFieldDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectFieldDefController.createFieldDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectFieldDefService).createFieldDef(eq(reqVO));
    }

    @Test
    void testUpdateFieldDef() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectFieldDefController.updateFieldDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectFieldDefService).updateFieldDef(eq(reqVO));
    }

    @Test
    void testDeleteFieldDef_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectFieldDefController.deleteFieldDef(100L,
                    "remove duplicate configuration");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectFieldDefService).deleteFieldDef(eq(100L), eq(30L),
                    eq("remove duplicate configuration"));
        }
    }

    @Test
    void testGetFieldDef() {
        when(projectFieldDefService.getFieldDef(eq(100L))).thenReturn(fieldDefDO());

        CommonResult<ProjectFieldDefRespVO> result = projectFieldDefController.getFieldDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_apply", result.getData().getObjectCode());
        assertEquals("amount", result.getData().getFieldCode());
        assertEquals("申请金额", result.getData().getFieldName());
        assertEquals("money", result.getData().getFieldType());
        verify(projectFieldDefService).getFieldDef(eq(100L));
    }

    @Test
    void testGetFieldDefPage() {
        ProjectFieldDefPageReqVO reqVO = new ProjectFieldDefPageReqVO().setObjectCode("cost_apply");
        when(projectFieldDefService.getFieldDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(fieldDefDO()), 1L));

        CommonResult<PageResult<ProjectFieldDefRespVO>> result = projectFieldDefController.getFieldDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("amount", result.getData().getList().get(0).getFieldCode());
        verify(projectFieldDefService).getFieldDefPage(eq(reqVO));
    }

    private ProjectFieldDefSaveReqVO saveReqVO() {
        return new ProjectFieldDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setFieldCode("amount")
                .setFieldName("申请金额")
                .setFieldType("money")
                .setDataSourceType(0);
    }

    private ProjectFieldDefDO fieldDefDO() {
        return ProjectFieldDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .fieldCode("amount")
                .fieldName("申请金额")
                .fieldType("money")
                .dataSourceType(0)
                .status(0)
                .build();
    }

}
