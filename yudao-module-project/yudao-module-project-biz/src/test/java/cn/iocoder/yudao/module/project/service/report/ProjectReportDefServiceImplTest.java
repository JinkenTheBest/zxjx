package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectListViewDefService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectReportDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReportDefServiceImpl projectReportDefService;

    @Mock
    private ProjectListViewDefService projectListViewDefService;
    @Mock
    private ProjectListViewDefMapper projectListViewDefMapper;

    @Test
    void receiptReportAliasesCannotBeCreatedOrUpdatedAsBusinessReports() {
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () ->
                projectReportDefService.createReportDef(saveReqVO().setReportCode(" RECEIPT_TREND ")));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () ->
                projectReportDefService.updateReportDef(saveReqVO().setId(100L).setReportCode("customer-trend")));
        verifyNoInteractions(projectListViewDefService);
    }

    @Test
    void testCreateReportDef_forcesReportScene() {
        ProjectReportDefSaveReqVO reqVO = saveReqVO();
        when(projectListViewDefService.createListViewDef(any(ProjectListViewDefSaveReqVO.class))).thenReturn(100L);

        Long id = projectReportDefService.createReportDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectListViewDefSaveReqVO> captor =
                ArgumentCaptor.forClass(ProjectListViewDefSaveReqVO.class);
        verify(projectListViewDefService).createListViewDef(captor.capture());
        ProjectListViewDefSaveReqVO listReqVO = captor.getValue();
        assertEquals("project_base", listReqVO.getObjectCode());
        assertEquals("project_income_cost_report", listReqVO.getViewCode());
        assertEquals("Project Income Cost Report", listReqVO.getViewName());
        assertEquals("report", listReqVO.getScene());
        assertEquals(0, listReqVO.getOwnerType());
        assertEquals(Boolean.TRUE, listReqVO.getDefaultFlag());
        assertEquals(50, listReqVO.getPageSize());
    }

    @Test
    void testUpdateReportDef_forcesReportScene() {
        ProjectReportDefSaveReqVO reqVO = saveReqVO().setId(100L);

        projectReportDefService.updateReportDef(reqVO);

        ArgumentCaptor<ProjectListViewDefSaveReqVO> captor =
                ArgumentCaptor.forClass(ProjectListViewDefSaveReqVO.class);
        verify(projectListViewDefService).updateListViewDef(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("project_income_cost_report", captor.getValue().getViewCode());
        assertEquals("Project Income Cost Report", captor.getValue().getViewName());
        assertEquals("report", captor.getValue().getScene());
    }

    @Test
    void testGetReportDefPage_forcesReportSceneAndMapsResponse() {
        ProjectReportDefPageReqVO reqVO = new ProjectReportDefPageReqVO()
                .setObjectCode("project_base")
                .setReportCode("income_cost")
                .setReportName("Income Cost")
                .setOwnerType(0)
                .setDefaultFlag(true);
        PageResult<ProjectListViewDefDO> pageResult = new PageResult<>(Collections.singletonList(
                ProjectListViewDefDO.builder()
                        .id(100L)
                        .objectCode("project_base")
                        .viewCode("project_income_cost_report")
                        .viewName("Project Income Cost Report")
                        .scene("report")
                        .ownerType(0)
                        .defaultFlag(true)
                        .pageSize(50)
                        .filterConfig(Collections.singletonMap("received_amount", "550.00"))
                        .sortConfig(Collections.singletonMap("field", "approvedReceiptAmount"))
                        .build()), 1L);
        when(projectListViewDefMapper.selectPageExcludingNormalizedCodes(any(ProjectListViewDefPageReqVO.class),
                eq(Arrays.asList("receipt_trend", "customer_trend"))))
                .thenReturn(pageResult);

        PageResult<ProjectReportDefRespVO> result = projectReportDefService.getReportDefPage(reqVO);

        ArgumentCaptor<ProjectListViewDefPageReqVO> captor =
                ArgumentCaptor.forClass(ProjectListViewDefPageReqVO.class);
        verify(projectListViewDefMapper).selectPageExcludingNormalizedCodes(captor.capture(),
                eq(Arrays.asList("receipt_trend", "customer_trend")));
        assertEquals("project_base", captor.getValue().getObjectCode());
        assertEquals("income_cost", captor.getValue().getViewCode());
        assertEquals("Income Cost", captor.getValue().getViewName());
        assertEquals("report", captor.getValue().getScene());
        assertEquals(1L, result.getTotal());
        assertEquals("project_income_cost_report", result.getList().get(0).getReportCode());
        assertEquals("Project Income Cost Report", result.getList().get(0).getReportName());
        assertEquals("project_base", result.getList().get(0).getObjectCode());
        assertEquals(50, result.getList().get(0).getPageSize());
        assertTrue(result.getList().get(0).getFilterConfig().isEmpty());
        assertTrue(result.getList().get(0).getSortConfig().isEmpty());
    }

    private ProjectReportDefSaveReqVO saveReqVO() {
        return new ProjectReportDefSaveReqVO()
                .setObjectCode("project_base")
                .setReportCode("project_income_cost_report")
                .setReportName("Project Income Cost Report")
                .setOwnerType(0)
                .setDefaultFlag(true)
                .setFilterConfig(Collections.singletonMap("status", "active"))
                .setSortConfig(Collections.singletonMap("profit", "desc"))
                .setPageSize(50);
    }

}
