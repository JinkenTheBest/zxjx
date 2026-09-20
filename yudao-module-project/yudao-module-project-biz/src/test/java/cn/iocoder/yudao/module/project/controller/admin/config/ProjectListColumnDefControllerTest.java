package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectListColumnDefService;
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

class ProjectListColumnDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectListColumnDefController projectListColumnDefController;

    @Mock
    private ProjectListColumnDefService projectListColumnDefService;

    @Test
    void testCreateListColumnDef() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO();
        when(projectListColumnDefService.createListColumnDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectListColumnDefController.createListColumnDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectListColumnDefService).createListColumnDef(eq(reqVO));
    }

    @Test
    void testUpdateListColumnDef() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectListColumnDefController.updateListColumnDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectListColumnDefService).updateListColumnDef(eq(reqVO));
    }

    @Test
    void testDeleteListColumnDef_usesLoginUser() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            result = projectListColumnDefController.deleteListColumnDef(100L,
                    "remove duplicate configuration");
        }

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectListColumnDefService).deleteListColumnDef(eq(100L), eq(30L),
                eq("remove duplicate configuration"));
    }

    @Test
    void testGetListColumnDef() {
        when(projectListColumnDefService.getListColumnDef(eq(100L))).thenReturn(listColumnDefDO());

        CommonResult<ProjectListColumnDefRespVO> result =
                projectListColumnDefController.getListColumnDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals(10L, result.getData().getViewId());
        assertEquals("amount", result.getData().getFieldCode());
        assertEquals("Amount", result.getData().getTitle());
        verify(projectListColumnDefService).getListColumnDef(eq(100L));
    }

    @Test
    void testGetListColumnDefPage() {
        ProjectListColumnDefPageReqVO reqVO = new ProjectListColumnDefPageReqVO().setViewId(10L);
        when(projectListColumnDefService.getListColumnDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(listColumnDefDO()), 1L));

        CommonResult<PageResult<ProjectListColumnDefRespVO>> result =
                projectListColumnDefController.getListColumnDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("amount", result.getData().getList().get(0).getFieldCode());
        verify(projectListColumnDefService).getListColumnDefPage(eq(reqVO));
    }

    private ProjectListColumnDefSaveReqVO saveReqVO() {
        return new ProjectListColumnDefSaveReqVO()
                .setViewId(10L)
                .setFieldCode("amount")
                .setTitle("Amount")
                .setWidth(120)
                .setFixed("left")
                .setAlign("center")
                .setVisible(true)
                .setSortable(true)
                .setSummary(false)
                .setSortNo(10);
    }

    private ProjectListColumnDefDO listColumnDefDO() {
        return ProjectListColumnDefDO.builder()
                .id(100L)
                .viewId(10L)
                .fieldCode("amount")
                .title("Amount")
                .width(120)
                .fixed("left")
                .align("center")
                .visible(true)
                .sortable(true)
                .summary(false)
                .sortNo(10)
                .build();
    }

}
