package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverReviewReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProcessHandoverControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessHandoverController projectProcessHandoverController;

    @Mock
    private ProjectProcessHandoverService projectProcessHandoverService;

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
        ReflectionTestUtils.setField(projectProcessHandoverController, "responseAssembler", assembler);
    }

    @Test
    void testApprove_usesLoginUserAndReviewerRemark() {
        ProjectProcessHandoverReviewReqVO reqVO = new ProjectProcessHandoverReviewReqVO();
        reqVO.setId(500L);
        reqVO.setRemark("审核通过");
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);

            CommonResult<Boolean> result = projectProcessHandoverController.approve(reqVO);

            assertTrue(result.isSuccess());
            security.verify(SecurityFrameworkUtils::getLoginUserId);
            verify(projectProcessHandoverService).approve(eq(500L), eq(22L), eq("审核通过"));
        }
    }

    @Test
    void testReject_usesLoginUserAndRequiredReason() {
        ProjectProcessHandoverReviewReqVO reqVO = new ProjectProcessHandoverReviewReqVO();
        reqVO.setId(500L);
        reqVO.setReason("尺寸不符");
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);

            CommonResult<Boolean> result = projectProcessHandoverController.reject(reqVO);

            assertTrue(result.isSuccess());
            security.verify(SecurityFrameworkUtils::getLoginUserId);
            verify(projectProcessHandoverService).reject(eq(500L), eq(22L), eq("尺寸不符"));
        }
    }

    @Test
    void testController_doesNotExposeIndependentSubmitEndpoint() {
        boolean hasSubmitEndpoint = Arrays.stream(ProjectProcessHandoverController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PostMapping.class))
                .map(method -> method.getAnnotation(PostMapping.class))
                .flatMap(mapping -> Stream.concat(Arrays.stream(mapping.value()), Arrays.stream(mapping.path())))
                .anyMatch(path -> path.contains("submit"));
        boolean hasSubmitMethod = Arrays.stream(ProjectProcessHandoverController.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase().contains("submit"));

        assertFalse(hasSubmitEndpoint);
        assertFalse(hasSubmitMethod);
    }

    @Test
    void testGet_usesLoginUserAndMapsResponse() {
        stubNames();
        ProjectProcessHandoverReviewDO review = ProjectProcessHandoverReviewDO.builder()
                .id(500L)
                .projectId(10L)
                .previousTaskId(66L)
                .nextTaskId(67L)
                .submittedBy(21L)
                .reviewerUserId(22L)
                .status("pending")
                .build();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            when(projectProcessHandoverService.getHandoverReview(eq(500L), eq(22L))).thenReturn(review);

            CommonResult<ProjectProcessHandoverRespVO> result = projectProcessHandoverController.get(500L);

            assertTrue(result.isSuccess());
            assertEquals(500L, result.getData().getId());
            assertNames(result.getData());
            verify(projectProcessHandoverService).getHandoverReview(eq(500L), eq(22L));
        }
    }

    @Test
    void testPage_usesLoginUserAndMapsResponse() {
        stubNames();
        ProjectProcessHandoverPageReqVO pageReqVO = new ProjectProcessHandoverPageReqVO();
        PageResult<ProjectProcessHandoverReviewDO> pageResult = new PageResult<>(Collections.singletonList(
                ProjectProcessHandoverReviewDO.builder().id(500L).projectId(10L)
                        .previousTaskId(66L).nextTaskId(67L).submittedBy(21L)
                        .reviewerUserId(22L).status("pending").build()), 1L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            when(projectProcessHandoverService.getHandoverReviewPage(eq(22L), eq(pageReqVO)))
                    .thenReturn(pageResult);

            CommonResult<PageResult<ProjectProcessHandoverRespVO>> result =
                    projectProcessHandoverController.getPage(pageReqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals(500L, result.getData().getList().get(0).getId());
            assertNames(result.getData().getList().get(0));
            verify(projectProcessHandoverService).getHandoverReviewPage(eq(22L), eq(pageReqVO));
        }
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
        reviewer.setId(22L);
        reviewer.setNickname("李四");
        Map<Long, AdminUserRespDTO> users = new HashMap<>();
        users.put(21L, submitter);
        users.put(22L, reviewer);
        when(adminUserApi.getUserMap(Arrays.asList(21L, 22L))).thenReturn(users);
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
        assertEquals(22L, response.getReviewerUserId());
        assertEquals("pending", response.getStatus());
    }

}
