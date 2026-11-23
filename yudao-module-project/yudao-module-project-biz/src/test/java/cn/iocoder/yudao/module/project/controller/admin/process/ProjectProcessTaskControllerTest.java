package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskResponseAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProcessTaskControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessTaskController projectProcessTaskController;

    @Mock
    private ProjectProcessTaskService projectProcessTaskService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTemplateMapper processTemplateMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private ProjectWorkReportQuantityService quantityService;
    @Mock
    private ProjectProcessLaborMapper processLaborMapper;

    @BeforeEach
    void setUp() {
        ProjectProcessTaskResponseAssembler assembler = new ProjectProcessTaskResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(assembler, "processTemplateMapper", processTemplateMapper);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(assembler, "quantityService", quantityService);
        ReflectionTestUtils.setField(assembler, "processLaborMapper", processLaborMapper);
        ReflectionTestUtils.setField(projectProcessTaskController, "responseAssembler", assembler);
    }

    @Test
    void testGenerateFromTemplate() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);
            CommonResult<Boolean> result = projectProcessTaskController.generateFromTemplate(10L, 20L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).generateFromTemplate(10L, 20L, 40L);
        }
    }

    @Test
    void testGetProcessTaskPage() {
        stubNames();
        ProjectProcessTaskPageReqVO pageReqVO = new ProjectProcessTaskPageReqVO();
        pageReqVO.setProjectId(10L);
        PageResult<ProjectProcessTaskDO> pageResult = new PageResult<>(
                Collections.singletonList(processTaskDO(100L)), 1L);
        when(projectProcessTaskService.getProcessTaskPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectProcessTaskRespVO>> result =
                projectProcessTaskController.getProcessTaskPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals(10L, result.getData().getList().get(0).getProjectId());
        assertEquals("repair", result.getData().getList().get(0).getProcessCode());
        assertNames(result.getData().getList().get(0));
        verify(projectProcessTaskService).getProcessTaskPage(eq(pageReqVO));
        verify(processTemplateMapper).selectBatchIds(Collections.singletonList(20L));
    }

    @Test
    void testGetProcessTask() {
        stubNames();
        when(projectProcessTaskService.getProcessTask(eq(100L))).thenReturn(processTaskDO(100L));

        CommonResult<ProjectProcessTaskRespVO> result = projectProcessTaskController.getProcessTask(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("repair", result.getData().getProcessCode());
        assertEquals(30L, result.getData().getOwnerUserId());
        assertBigDecimal("45.0000", result.getData().getProgressPercent());
        assertNames(result.getData());
        verify(processTemplateMapper).selectBatchIds(Collections.singletonList(20L));
    }

    @Test
    void testAssignProcessTask() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            BigDecimal amount = new BigDecimal("113");
            BigDecimal taxRate = new BigDecimal("13");
            java.time.LocalDate feeDate = java.time.LocalDate.of(2026, 11, 20);
            CommonResult<Boolean> result = projectProcessTaskController.assignProcessTask(100L, 20L, 30L,
                    "首次派工", amount, taxRate, feeDate, "request-1");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).assignProcessTask(100L, 20L, 30L, 40L,
                    "首次派工", amount, taxRate, feeDate, "request-1");
        }
    }

    @Test
    void testSupplementProcessTask() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            CommonResult<Boolean> result = projectProcessTaskController.supplementProcessTask(100L, 20L, 30L,
                    "补派", null, null, null, null);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).supplementProcessTask(100L, 20L, 30L, 40L,
                    "补派", null, null, null, null);
        }
    }

    @Test
    void testWithdrawProcessTask() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            CommonResult<Boolean> result = projectProcessTaskController.withdrawProcessTask(100L, "撤回派工");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).withdrawProcessTask(eq(100L), eq(40L), eq("撤回派工"));
        }
    }

    @Test
    void testStartProcessTask() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            CommonResult<Boolean> result = projectProcessTaskController.startProcessTask(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).startProcessTask(eq(100L), eq(40L));
        }
    }

    @Test
    void testPauseProcessTask() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            CommonResult<Boolean> result = projectProcessTaskController.pauseProcessTask(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).pauseProcessTask(eq(100L), eq(40L));
        }
    }

    @Test
    void testFinishProcessTask() {
        ProjectProcessTaskFinishReqVO reqVO = new ProjectProcessTaskFinishReqVO();
        reqVO.setId(100L);
        reqVO.setAttachmentUrls(Arrays.asList("https://example.com/a.jpg", "https://example.com/b.jpg"));
        reqVO.setRemark("交接完成");
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(40L);

            CommonResult<Boolean> result = projectProcessTaskController.finishProcessTask(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTaskService).finishProcessTask(eq(100L), eq(40L), eq(reqVO.getAttachmentUrls()),
                    eq("交接完成"));
        }
    }

    private ProjectProcessTaskDO processTaskDO(Long id) {
        return ProjectProcessTaskDO.builder()
                .id(id)
                .projectId(10L)
                .templateId(20L)
                .templateItemId(21L)
                .processCode("repair")
                .processName("Repair")
                .sortNo(1)
                .weightPercent(new BigDecimal("40.0000"))
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status("in_progress")
                .progressPercent(new BigDecimal("45.0000"))
                .remark("normal")
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void stubNames() {
        when(quantityService.summarizeAuthorizedTasks(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(Collections.singletonMap(100L,
                        new ProjectWorkReportQuantityService.Summary(BigDecimal.ZERO, null, null)));
        when(processTemplateMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTemplateDO.builder().id(20L)
                        .templateName("设备维修模板").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("维修项目").projectCode("XM-001").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(20L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(20L))).thenReturn(Collections.singletonMap(20L, dept));
    }

    private void assertNames(ProjectProcessTaskRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("XM-001", response.getProjectCode());
        assertEquals("张三", response.getOwnerUserName());
        assertEquals("维修部", response.getOwnerDeptName());
        assertEquals("Repair", response.getProcessName());
        assertEquals("设备维修模板", response.getTemplateName());
        assertEquals(20L, response.getTemplateId());
        assertEquals(10L, response.getProjectId());
        assertEquals(20L, response.getOwnerDeptId());
        assertEquals(30L, response.getOwnerUserId());
    }

}
