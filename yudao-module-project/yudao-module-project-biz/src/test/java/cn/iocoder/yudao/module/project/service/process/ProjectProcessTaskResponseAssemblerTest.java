package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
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

class ProjectProcessTaskResponseAssemblerTest extends BaseMockitoUnitTest {

    @Mock private cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper processLaborMapper;

    @InjectMocks
    private ProjectProcessTaskResponseAssembler assembler;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTemplateMapper processTemplateMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Mock private cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService quantityService;
    @org.junit.jupiter.api.BeforeEach
    void quantityFixtures() {
        lenient().when(quantityService.summarizeAuthorizedTasks(anyList())).thenAnswer(call -> {
            java.util.Map<Long, cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary> map = new java.util.HashMap<>();
            for (ProjectProcessTaskDO task : call.<List<ProjectProcessTaskDO>>getArgument(0)) {
                map.put(task.getId(), new cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary(new BigDecimal("3"), new BigDecimal("7"), null));
            }
            return map;
        });
    }

    @Test
    void assemble_sameOverdueForListAndDetailAndKeepsFinishedState() {
        ProjectProcessTaskDO completed = task(91L, null);
        completed.setStatus("finished");
        completed.setPlanFinishDate(LocalDate.of(2026,9,20));
        completed.setFinishTime(LocalDate.of(2026,9,21).atTime(23,59));
        ProjectProcessTaskDO active = task(92L, null);
        active.setPlanFinishDate(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).minusDays(2));
        List<ProjectProcessTaskRespVO> list = assembler.assemble(Arrays.asList(completed, active));
        ProjectProcessTaskRespVO detail = assembler.assemble(Collections.singletonList(completed)).get(0);
        assertEquals("finished", detail.getStatus());
        assertEquals(new BigDecimal("3"), detail.getReportedQty());
        assertEquals(new BigDecimal("7"), detail.getRemainingQty());
        assertEquals(1L, detail.getOverdueDays()); assertEquals(true, detail.getOverdue());
        assertEquals(list.get(0).getOverdueDays(), detail.getOverdueDays());
        assertEquals(2L, list.get(1).getOverdueDays());
        assertEquals(LocalDate.of(2026,9,20), detail.getPlanFinishDate());
    }

    @Test
    void assemble_mapsDistinctTemplateIdsAndPreservesTaskAndExistingNames() {
        ProjectProcessTaskDO first = task(9L, 20L);
        ProjectProcessTaskDO second = task(8L, 21L);
        ProjectProcessTaskDO third = task(7L, 20L);
        ProjectProcessTaskDO fourth = task(6L, null);
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("任务负责人");
        user.setDeptId(999L);
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("任务负责部门");
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("检修项目").projectCode("XM-10").projectType("REPAIR").build()));
        when(processTemplateMapper.selectBatchIds(Arrays.asList(20L, 21L)))
                .thenReturn(Arrays.asList(ProjectProcessTemplateDO.builder().id(21L)
                                .templateName("试验模板").templateCode("test").build(),
                        ProjectProcessTemplateDO.builder().id(20L)
                                .templateName("检修模板").templateCode("repair").build()));
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));

        List<ProjectProcessTaskRespVO> result = assembler.assemble(Arrays.asList(first, second, third, fourth));

        assertEquals(4, result.size());
        assertEquals(Arrays.asList(9L, 8L, 7L, 6L), Arrays.asList(result.get(0).getId(),
                result.get(1).getId(), result.get(2).getId(), result.get(3).getId()));
        assertEquals(Arrays.asList("检修模板", "试验模板", "检修模板", null), Arrays.asList(
                result.get(0).getTemplateName(), result.get(1).getTemplateName(),
                result.get(2).getTemplateName(), result.get(3).getTemplateName()));
        assertEquals(Arrays.asList(20L, 21L, 20L, null), Arrays.asList(result.get(0).getTemplateId(),
                result.get(1).getTemplateId(), result.get(2).getTemplateId(), result.get(3).getTemplateId()));
        for (ProjectProcessTaskRespVO response : result) {
            assertEquals(10L, response.getProjectId());
            assertEquals("检修项目", response.getProjectName());
            assertEquals("XM-10", response.getProjectCode());
            assertEquals("REPAIR", response.getProjectType());
            assertEquals(30L, response.getOwnerUserId());
            assertEquals("任务负责人", response.getOwnerUserName());
            assertEquals(40L, response.getOwnerDeptId());
            assertEquals("任务负责部门", response.getOwnerDeptName());
            assertEquals(50L, response.getTemplateItemId());
            assertEquals("repair", response.getProcessCode());
            assertEquals("设备检修", response.getProcessName());
            assertEquals("in_progress", response.getStatus());
            assertEquals(new BigDecimal("25.0000"), response.getProgressPercent());
            assertEquals(new BigDecimal("40.0000"), response.getWeightPercent());
            assertEquals(LocalDate.of(2026, 8, 31), response.getPlanStartDate());
        }
        verify(projectBaseMapper).selectNamesByAuthorizedIds(Collections.singletonList(10L));
        verify(processTemplateMapper).selectBatchIds(Arrays.asList(20L, 21L));
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(projectBaseMapper, processTemplateMapper, adminUserApi, deptApi);
    }

    @Test
    void assemble_emptyTasksDoNotQuery() {
        assertTrue(assembler.assemble(Collections.emptyList()).isEmpty());
        verifyNoInteractions(projectBaseMapper, processTemplateMapper, adminUserApi, deptApi);
    }

    @Test
    void assemble_absentTemplateIdDoesNotQueryTemplates() {
        ProjectProcessTaskRespVO response = assembler.assemble(Collections.singletonList(task(9L, null))).get(0);

        assertNull(response.getTemplateId());
        assertNull(response.getTemplateName());
        verifyNoInteractions(processTemplateMapper);
    }

    @Test
    void assemble_unavailableTemplateRemainsUnnamedWithoutFallbackQuery() {
        when(processTemplateMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.emptyList());

        ProjectProcessTaskRespVO response = assembler.assemble(Collections.singletonList(task(9L, 20L))).get(0);

        assertEquals(20L, response.getTemplateId());
        assertNull(response.getTemplateName());
        assertEquals("设备检修", response.getProcessName());
        verify(processTemplateMapper).selectBatchIds(Collections.singletonList(20L));
        verifyNoMoreInteractions(processTemplateMapper);
    }

    @Test
    void assemble_templateLookupFailurePropagates() {
        IllegalStateException failure = new IllegalStateException("template query failed");
        when(processTemplateMapper.selectBatchIds(Collections.singletonList(20L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.assemble(Collections.singletonList(task(9L, 20L)))));
    }

    private ProjectProcessTaskDO task(Long id, Long templateId) {
        return ProjectProcessTaskDO.builder().id(id).projectId(10L).templateId(templateId)
                .templateItemId(50L).ownerUserId(30L).ownerDeptId(40L)
                .processCode("repair").processName("设备检修").status("in_progress")
                .progressPercent(new BigDecimal("25.0000")).weightPercent(new BigDecimal("40.0000"))
                .planStartDate(LocalDate.of(2026, 8, 31)).build();
    }
}
