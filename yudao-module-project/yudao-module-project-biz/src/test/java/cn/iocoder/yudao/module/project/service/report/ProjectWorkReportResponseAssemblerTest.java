package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectWorkReportResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectWorkReportResponseAssembler assembler;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    void assemble_mapsNamesWithOneQueryPerDistinctIdSetAndKeepsReportValues() {
        ProjectWorkReportDO first = report(9L);
        ProjectWorkReportDO second = report(8L);
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("报工人");
        user.setDeptId(999L); // 当前部门不能覆盖历史报工部门。
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("报工部门");
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("检修项目").projectCode("XM-10").build()));
        when(processTaskMapper.selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(20L)
                        .projectId(10L).processName("装配").status("finished").progressPercent(new BigDecimal("100")).build()));
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));

        List<ProjectWorkReportRespVO> result = assembler.assemble(Arrays.asList(first, second));

        assertEquals(Arrays.asList(9L, 8L), Arrays.asList(result.get(0).getId(), result.get(1).getId()));
        for (ProjectWorkReportRespVO response : result) {
            assertEquals("检修项目", response.getProjectName());
            assertEquals("XM-10", response.getProjectCode());
            assertEquals("装配", response.getProcessName());
            assertEquals("finished", response.getProcessStatus());
            assertEquals(new BigDecimal("100"), response.getCurrentProgressPercent());
            assertEquals("报工人", response.getReportUserName());
            assertEquals("报工部门", response.getReportDeptName());
            assertEquals(20L, response.getProcessTaskId());
            assertEquals(30L, response.getReportUserId());
            assertEquals(40L, response.getReportDeptId());
            assertEquals(new BigDecimal("4.5000"), response.getWorkHours());
            assertEquals(LocalDate.of(2026, 8, 31), response.getReportDate());
            assertEquals("normal", response.getStatus());
        }
        verify(projectBaseMapper).selectNamesByAuthorizedIds(Collections.singletonList(10L));
        verify(processTaskMapper).selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L));
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(projectBaseMapper, processTaskMapper, adminUserApi, deptApi);
    }

    @Test
    void assemble_emptyReportsOrAbsentRelationsDoesNotQuery() {
        assertTrue(assembler.assemble(Collections.emptyList()).isEmpty());
        ProjectWorkReportRespVO response = assembler.assemble(Collections.singletonList(
                ProjectWorkReportDO.builder().id(9L).build())).get(0);
        assertEquals(9L, response.getId());
        assertNull(response.getProcessName());
        assertNull(response.getReportUserName());
        assertNull(response.getReportDeptName());
        verifyNoInteractions(projectBaseMapper, processTaskMapper, adminUserApi, deptApi);
    }

    @Test
    void assemble_unavailableRelationsRemainUnnamedWithoutFallbackQuery() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.emptyList());
        when(processTaskMapper.selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L)))
                .thenReturn(Collections.emptyList());
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.emptyMap());
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.emptyMap());

        ProjectWorkReportRespVO response = assembler.assemble(Collections.singletonList(report(9L))).get(0);

        assertNull(response.getProjectName());
        assertNull(response.getProcessName());
        assertNull(response.getReportUserName());
        assertNull(response.getReportDeptName());
        assertEquals(20L, response.getProcessTaskId());
        verify(processTaskMapper).selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L));
        verifyNoMoreInteractions(processTaskMapper);
    }

    @Test
    void assemble_dependencyFailureIsNotReportedAsMissingName() {
        IllegalStateException failure = new IllegalStateException("query failed");
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.assemble(Collections.singletonList(report(9L)))));
    }

    private ProjectWorkReportDO report(Long id) {
        return ProjectWorkReportDO.builder().id(id).projectId(10L).processTaskId(20L)
                .reportUserId(30L).reportDeptId(40L).workHours(new BigDecimal("4.5000"))
                .reportDate(LocalDate.of(2026, 8, 31)).status("normal").build();
    }
}
