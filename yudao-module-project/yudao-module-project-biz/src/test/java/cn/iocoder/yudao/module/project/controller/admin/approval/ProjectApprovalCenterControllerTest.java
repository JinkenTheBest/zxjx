package cn.iocoder.yudao.module.project.controller.admin.approval;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectApprovalCenterControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApprovalCenterController projectApprovalCenterController;

    @Mock
    private ProjectApprovalCenterService projectApprovalCenterService;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @BeforeEach
    void setUpNameAssemblers() {
        ProjectApprovalResponseNameAssembler assembler = new ProjectApprovalResponseNameAssembler();
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectApprovalCenterController, "approvalNameAssembler", assembler);
        ReflectionTestUtils.setField(projectApprovalCenterController, "projectNameAssembler",
                new ProjectResponseNameAssembler());
    }

    @Test
    void testGetTodoTaskPage_usesLoginUser() {
        Long loginUserId = 10L;
        ProjectApprovalTaskPageReqVO reqVO = new ProjectApprovalTaskPageReqVO();
        PageResult<ProjectApprovalTaskRespVO> pageResult = new PageResult<>(
                Collections.singletonList(application("task-1")), 1L);
        stubApplicantNames();
        when(projectApprovalCenterService.getTodoTaskPage(eq(loginUserId), eq(reqVO))).thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectApprovalTaskRespVO>> result =
                    projectApprovalCenterController.getTodoTaskPage(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals("task-1", result.getData().getList().get(0).getTaskId());
            assertEquals("申请人", result.getData().getList().get(0).getApplicantUserName());
            assertEquals("申请部门", result.getData().getList().get(0).getApplicantDeptName());
        }
    }

    @Test
    void testGetDoneTaskPage_usesLoginUser() {
        Long loginUserId = 10L;
        ProjectApprovalTaskPageReqVO reqVO = new ProjectApprovalTaskPageReqVO();
        PageResult<ProjectApprovalTaskRespVO> pageResult = new PageResult<>(
                Collections.singletonList(application("done-1")), 1L);
        stubApplicantNames();
        when(projectApprovalCenterService.getDoneTaskPage(eq(loginUserId), eq(reqVO))).thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectApprovalTaskRespVO>> result =
                    projectApprovalCenterController.getDoneTaskPage(reqVO);

            assertTrue(result.isSuccess());
            assertEquals("done-1", result.getData().getList().get(0).getTaskId());
            assertEquals("申请人", result.getData().getList().get(0).getApplicantUserName());
            assertEquals("申请部门", result.getData().getList().get(0).getApplicantDeptName());
        }
    }

    @Test
    void testGetTaskDetail_usesLoginUser() {
        Long loginUserId = 10L;
        ProjectApprovalTaskDetailRespVO detail = new ProjectApprovalTaskDetailRespVO()
                .setApplication(application("task-1"));
        stubApplicantNames();
        when(projectApprovalCenterService.getTaskDetail(eq(loginUserId), eq("process-1"), eq("task-1")))
                .thenReturn(detail);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectApprovalTaskDetailRespVO> result =
                    projectApprovalCenterController.getTaskDetail("process-1", "task-1");

            assertTrue(result.isSuccess());
            assertEquals(detail, result.getData());
            assertEquals("申请人", result.getData().getApplication().getApplicantUserName());
            assertEquals("申请部门", result.getData().getApplication().getApplicantDeptName());
        }
    }

    @Test
    void testApproveTask_usesLoginUser() {
        Long loginUserId = 10L;
        BpmTaskApproveReqVO reqVO = new BpmTaskApproveReqVO();
        reqVO.setId("task-1");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectApprovalCenterController.approveTask(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectApprovalCenterService).approveTask(eq(loginUserId), eq(reqVO));
        }
    }

    @Test
    void testRejectTask_usesLoginUser() {
        Long loginUserId = 10L;
        BpmTaskRejectReqVO reqVO = new BpmTaskRejectReqVO();
        reqVO.setId("task-1");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectApprovalCenterController.rejectTask(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectApprovalCenterService).rejectTask(eq(loginUserId), eq(reqVO));
        }
    }

    private ProjectApprovalTaskRespVO application(String taskId) {
        return new ProjectApprovalTaskRespVO().setTaskId(taskId).setApplicantUserId(30L).setApplicantDeptId(40L);
    }

    private void stubApplicantNames() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("申请人");
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("申请部门");
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));
    }
}
