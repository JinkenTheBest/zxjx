package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverReviewReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskFinishReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverResponseAssembler;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMobileProcessControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileProcessController controller;

    @Mock
    private ProjectProcessTaskService processTaskService;
    @Mock
    private ProjectProcessHandoverService handoverService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    void setUp() {
        ProjectResponseNameAssembler projectAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectProcessHandoverResponseAssembler assembler = new ProjectProcessHandoverResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectNameAssembler", projectAssembler);
        ReflectionTestUtils.setField(assembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(controller, "responseAssembler", assembler);
    }

    @Test
    void testStartAndPauseUseCurrentLoginUserAndMobileEndpoints() throws NoSuchMethodException {
        PostMapping startMapping = ProjectMobileProcessController.class
                .getDeclaredMethod("startProcessTask", Long.class)
                .getAnnotation(PostMapping.class);
        PostMapping pauseMapping = ProjectMobileProcessController.class
                .getDeclaredMethod("pauseProcessTask", Long.class)
                .getAnnotation(PostMapping.class);

        assertTrue(Arrays.asList(startMapping.value()).contains("/process-task/start"));
        assertTrue(Arrays.asList(pauseMapping.value()).contains("/process-task/pause"));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> startResult = controller.startProcessTask(66L);
            CommonResult<Boolean> pauseResult = controller.pauseProcessTask(66L);

            assertTrue(startResult.isSuccess());
            assertTrue(pauseResult.isSuccess());
        }

        verify(processTaskService).startProcessTask(eq(66L), eq(30L));
        verify(processTaskService).pauseProcessTask(eq(66L), eq(30L));
    }

    @Test
    void testFinishUsesCurrentLoginUserAndSingleDomainCommand() {
        ProjectProcessTaskFinishReqVO reqVO = new ProjectProcessTaskFinishReqVO();
        reqVO.setId(66L);
        reqVO.setAttachmentUrls(Collections.singletonList("handover.jpg"));
        reqVO.setRemark("本工序完成");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = controller.finishProcessTask(reqVO);

            assertTrue(result.isSuccess());
            verify(processTaskService).finishProcessTask(eq(66L), eq(30L),
                    eq(Collections.singletonList("handover.jpg")), eq("本工序完成"));
        }
    }

    @Test
    void testHandoverQueriesUseCurrentLoginUserAndMapResponse() {
        stubNames();
        ProjectProcessHandoverReviewDO review = ProjectProcessHandoverReviewDO.builder()
                .id(7L).projectId(10L).previousTaskId(66L).nextTaskId(67L)
                .submittedBy(21L).reviewerUserId(30L).status("pending").build();
        ProjectProcessHandoverPageReqVO pageReqVO = new ProjectProcessHandoverPageReqVO();
        when(handoverService.getHandoverReview(eq(7L), eq(30L))).thenReturn(review);
        when(handoverService.getHandoverReviewPage(eq(30L), eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(review), 1L));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<ProjectProcessHandoverRespVO> detail = controller.getHandoverReview(7L);
            CommonResult<PageResult<ProjectProcessHandoverRespVO>> page = controller.getHandoverReviewPage(pageReqVO);

            assertEquals(7L, detail.getData().getId());
            assertEquals(1L, page.getData().getTotal());
            assertEquals(67L, page.getData().getList().get(0).getNextTaskId());
            assertNames(detail.getData());
            assertNames(page.getData().getList().get(0));
            verify(handoverService).getHandoverReview(7L, 30L);
            verify(handoverService).getHandoverReviewPage(30L, pageReqVO);
        }
    }

    @Test
    void testReviewCommandsDeriveReviewerFromLoginUser() {
        ProjectProcessHandoverReviewReqVO approve = new ProjectProcessHandoverReviewReqVO();
        approve.setId(7L);
        approve.setRemark("同意");
        ProjectProcessHandoverReviewReqVO reject = new ProjectProcessHandoverReviewReqVO();
        reject.setId(8L);
        reject.setReason("尺寸不符");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            controller.approveHandover(approve);
            controller.rejectHandover(reject);
        }

        verify(handoverService).approve(eq(7L), eq(30L), eq("同意"));
        verify(handoverService).reject(eq(8L), eq(30L), eq("尺寸不符"));
    }

    @Test
    void testMobileControllerDoesNotExposeIndependentHandoverSubmit() {
        boolean hasSubmitEndpoint = Arrays.stream(ProjectMobileProcessController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PostMapping.class))
                .map(method -> method.getAnnotation(PostMapping.class))
                .flatMap(mapping -> Stream.concat(Arrays.stream(mapping.value()), Arrays.stream(mapping.path())))
                .anyMatch(path -> path.contains("handover") && path.contains("submit"));
        boolean hasSubmitMethod = Arrays.stream(ProjectMobileProcessController.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase().contains("submit"));

        assertFalse(hasSubmitEndpoint);
        assertFalse(hasSubmitMethod);
    }

    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("维修项目").build()));
        when(processTaskMapper.selectBatchIds(Arrays.asList(66L, 67L)))
                .thenReturn(Arrays.asList(
                        ProjectProcessTaskDO.builder().id(67L).processName("质量检验").build(),
                        ProjectProcessTaskDO.builder().id(66L).processName("设备维修").build()));
        AdminUserRespDTO submitter = new AdminUserRespDTO();
        submitter.setId(21L);
        submitter.setNickname("张三");
        AdminUserRespDTO reviewer = new AdminUserRespDTO();
        reviewer.setId(30L);
        reviewer.setNickname("李四");
        Map<Long, AdminUserRespDTO> users = new HashMap<>();
        users.put(21L, submitter);
        users.put(30L, reviewer);
        when(adminUserApi.getUserMap(Arrays.asList(21L, 30L))).thenReturn(users);
    }

    private void assertNames(ProjectProcessHandoverRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("设备维修", response.getPreviousTaskName());
        assertEquals("质量检验", response.getNextTaskName());
        assertEquals("张三", response.getSubmittedByName());
        assertEquals("李四", response.getReviewerUserName());
        assertEquals(10L, response.getProjectId());
        assertEquals(66L, response.getPreviousTaskId());
        assertEquals(67L, response.getNextTaskId());
        assertEquals(21L, response.getSubmittedBy());
        assertEquals(30L, response.getReviewerUserId());
        assertEquals("pending", response.getStatus());
    }

}
