package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileWorkReportCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import javax.validation.Validation;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectWorkReportQuantityTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectWorkReportServiceImpl service;
    @Mock private ProjectWorkReportMapper reports;
    @Mock private ProjectProcessTaskMapper tasks;
    @Mock private ProjectBaseMapper projects;
    @Mock private ProjectProcessTaskService taskService;
    @Mock private ProjectOperationLogService logs;
    @Mock private ProjectCostLedgerPostingService costs;
    @org.mockito.Spy private ProjectWorkReportQuantityService quantityService = new ProjectWorkReportQuantityService();

    @BeforeEach
    void fixture() {
        org.springframework.test.util.ReflectionTestUtils.setField(quantityService, "reportMapper", reports);
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(20L).projectId(10L)
                .targetQty(new BigDecimal("10")).ownerUserId(30L).status("in_progress").build();
        lenient().when(tasks.selectById(20L)).thenReturn(task);
        lenient().when(tasks.selectByIdForUpdate(20L)).thenReturn(task);
        lenient().when(projects.selectByIdForProcessFlowForUpdate(10L))
                .thenReturn(ProjectBaseDO.builder().id(10L).build());
        lenient().when(tasks.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        lenient().doAnswer(call -> { call.getArgument(0, ProjectWorkReportDO.class).setId(100L); return 1; })
                .when(reports).insert(any(ProjectWorkReportDO.class));
    }

    @Test
    void quantityOnlyIsValidForPcAndMobile() {
        try (javax.validation.ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request("3")).isEmpty());
            ProjectMobileWorkReportCreateReqVO mobile = new ProjectMobileWorkReportCreateReqVO();
            mobile.setProcessTaskId(20L); mobile.setReportDate(LocalDate.of(2026, 9, 24));
            mobile.setCompletedQty(new BigDecimal("3"));
            assertTrue(factory.getValidator().validate(mobile).isEmpty());
        }
    }

    @Test
    void threeOfTenOverridesClientProgressAndNeverPostsHoursOrFinishes() {
        ProjectWorkReportSaveReqVO request = request("3");
        request.setProgressPercent(new BigDecimal("99")); request.setWorkHours(new BigDecimal("8"));
        service.createMyWorkReport(30L, 40L, request);
        ArgumentCaptor<ProjectWorkReportDO> report = ArgumentCaptor.forClass(ProjectWorkReportDO.class);
        verify(reports).insert(report.capture());
        assertEquals(0, new BigDecimal("30").compareTo(report.getValue().getProgressPercent()));
        assertNull(report.getValue().getWorkHours());
        ArgumentCaptor<ProjectProcessTaskDO> task = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(tasks).updateById(task.capture());
        assertNull(task.getValue().getStatus());
        verifyNoInteractions(costs);
    }

    @Test
    void excessAndNonPositiveQuantityAreRejectedWithoutWrites() {
        for (String quantity : new String[]{"11", "0", "-1", "0.00001"}) {
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> service.createMyWorkReport(30L, 40L, request(quantity)));
        }
        verify(reports, never()).insert(any(ProjectWorkReportDO.class));
    }

    @Test
    void accumulatesThenEditsByReplacingOriginalQuantity() {
        when(reports.selectEffectiveForQuantity(anyList(), eq(true))).thenReturn(java.util.Arrays.asList(
                ProjectWorkReportDO.builder().id(100L).completedQty(new BigDecimal("3")).build()));
        service.createMyWorkReport(30L, 40L, request("7"));
        verify(tasks).updateById(argThat((ProjectProcessTaskDO value) -> value.getProgressPercent().compareTo(new BigDecimal("100")) == 0 && value.getStatus() == null));
        ProjectWorkReportDO old = ProjectWorkReportDO.builder().id(100L).projectId(10L).processTaskId(20L)
                .reportUserId(30L).reportDeptId(40L).completedQty(new BigDecimal("3")).status("normal").build();
        when(reports.selectById(100L)).thenReturn(old); when(reports.selectByIdForUpdate(100L)).thenReturn(old);
        when(reports.updateById(any(ProjectWorkReportDO.class))).thenReturn(1);
        ProjectWorkReportSaveReqVO edit = request("2"); edit.setId(100L);
        service.updateMyWorkReport(30L, 40L, edit);
        verify(reports).updateById(argThat((ProjectWorkReportDO value) -> value.getProgressPercent().compareTo(new BigDecimal("20")) == 0));
    }

    @Test
    void missingHistoricalQuantityAndTargetFailLoudAndRemainReadable() {
        ProjectProcessTaskDO task = tasks.selectById(20L);
        when(reports.selectEffectiveForQuantity(anyList(), eq(true))).thenReturn(java.util.Collections.singletonList(
                ProjectWorkReportDO.builder().id(2L).processTaskId(20L).build()));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.createMyWorkReport(30L, 40L, request("1")));
        task.setTargetQty(null);
        ProjectWorkReportQuantityService.Summary summary = quantityService.summarizeAuthorizedTasks(java.util.Collections.singletonList(task)).get(20L);
        assertNull(summary.getReportedQty()); assertNull(summary.getRemainingQty());
        assertTrue(summary.getError().contains("目标数量缺失"));
    }

    @Test
    void almostCompleteNeverRoundsUpAndFinishedCannotBeEdited() {
        ProjectProcessTaskDO task = tasks.selectById(20L); task.setTargetQty(new BigDecimal("1000000"));
        assertEquals(new BigDecimal("99.9999"), quantityService.calculateAfterWrite(task, null, new BigDecimal("999999.9999")));
        task.setStatus("finished");
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.createMyWorkReport(30L, 40L, request("1")));
        ProjectWorkReportDO old = ProjectWorkReportDO.builder().id(100L).processTaskId(20L).reportUserId(30L).status("normal").build();
        when(reports.selectById(100L)).thenReturn(old);
        ProjectWorkReportSaveReqVO edit = request("1"); edit.setId(100L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.updateMyWorkReport(30L, 40L, edit));
        verify(reports, never()).updateById(any(ProjectWorkReportDO.class));
    }

    private ProjectWorkReportSaveReqVO request(String quantity) {
        ProjectWorkReportSaveReqVO request = new ProjectWorkReportSaveReqVO();
        request.setProcessTaskId(20L); request.setReportUserId(30L); request.setReportDeptId(40L);
        request.setReportDate(LocalDate.of(2026, 9, 24)); request.setCompletedQty(new BigDecimal(quantity));
        return request;
    }
}
