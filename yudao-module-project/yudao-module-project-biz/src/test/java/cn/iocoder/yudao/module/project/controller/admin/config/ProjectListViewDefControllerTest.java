package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectListViewDefService;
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

class ProjectListViewDefControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectListViewDefController projectListViewDefController;

    @Mock
    private ProjectListViewDefService projectListViewDefService;

    @Test
    void testCreateListViewDef() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO();
        when(projectListViewDefService.createListViewDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectListViewDefController.createListViewDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectListViewDefService).createListViewDef(eq(reqVO));
    }

    @Test
    void testUpdateListViewDef() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectListViewDefController.updateListViewDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectListViewDefService).updateListViewDef(eq(reqVO));
    }

    @Test
    void testDeleteListViewDef() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectListViewDefController.deleteListViewDef(100L,
                    "remove duplicate configuration");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectListViewDefService).deleteListViewDef(eq(100L), eq(30L),
                    eq("remove duplicate configuration"));
        }
    }

    @Test
    void testGetListViewDef() {
        when(projectListViewDefService.getListViewDef(eq(100L))).thenReturn(listViewDefDO());

        CommonResult<ProjectListViewDefRespVO> result = projectListViewDefController.getListViewDef(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_apply", result.getData().getObjectCode());
        assertEquals("cost_apply_list", result.getData().getViewCode());
        assertEquals("Cost Apply List", result.getData().getViewName());
        assertEquals("list", result.getData().getScene());
        verify(projectListViewDefService).getListViewDef(eq(100L));
    }

    @Test
    void testGetListViewDefPage() {
        ProjectListViewDefPageReqVO reqVO = new ProjectListViewDefPageReqVO().setObjectCode("cost_apply");
        when(projectListViewDefService.getListViewDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(listViewDefDO()), 1L));

        CommonResult<PageResult<ProjectListViewDefRespVO>> result =
                projectListViewDefController.getListViewDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("cost_apply_list", result.getData().getList().get(0).getViewCode());
        verify(projectListViewDefService).getListViewDefPage(eq(reqVO));
    }

    private ProjectListViewDefSaveReqVO saveReqVO() {
        return new ProjectListViewDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setViewCode("cost_apply_list")
                .setViewName("Cost Apply List")
                .setScene("list")
                .setOwnerType(0)
                .setDefaultFlag(false)
                .setPageSize(20);
    }

    private ProjectListViewDefDO listViewDefDO() {
        return ProjectListViewDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .viewCode("cost_apply_list")
                .viewName("Cost Apply List")
                .scene("list")
                .ownerType(0)
                .defaultFlag(false)
                .pageSize(20)
                .build();
    }

}
