package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectReworkControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReworkController projectReworkController;

    @Mock
    private ProjectReworkService projectReworkService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectQualityResponseAssembler qualityResponseAssembler = new ProjectQualityResponseAssembler();
        ReflectionTestUtils.setField(qualityResponseAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "reworkRecordMapper", reworkRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(projectReworkController, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(projectReworkController, "qualityResponseAssembler", qualityResponseAssembler);
    }

    @Test
    void testFinishRework() {
        ProjectReworkFinishReqVO reqVO = new ProjectReworkFinishReqVO();
        reqVO.setRemark("完成整改，工费已逐月上报");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectReworkController.finishRework(200L, reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectReworkService).finishRework(eq(200L), eq(30L), eq(reqVO));
        }
    }

    @Test
    void testAcceptanceCreationEndpointRemoved() {
        Set<String> postPaths = Arrays.stream(ProjectReworkController.class.getDeclaredMethods())
                .map(method -> method.getAnnotation(PostMapping.class))
                .filter(Objects::nonNull)
                .flatMap(mapping -> Arrays.stream(mapping.value()))
                .collect(Collectors.toSet());

        assertEquals(new java.util.HashSet<>(Arrays.asList("/finish", "/revise-cost", "/labor/create", "/labor/revise")), postPaths);
    }

    @Test
    void testGetRework() {
        stubNames();
        when(projectReworkService.validateReworkRecord(eq(200L))).thenReturn(reworkDO());

        CommonResult<ProjectReworkRespVO> result = projectReworkController.getReworkRecord(200L);

        assertTrue(result.isSuccess());
        assertEquals(200L, result.getData().getId());
        assertEquals("FX-001", result.getData().getReworkNo());
        assertEquals(10L, result.getData().getProjectId());
        assertEquals("检修项目", result.getData().getProjectName());
        assertEquals(100L, result.getData().getAcceptanceId());
        assertEquals("YS-001", result.getData().getAcceptanceNo());
        verify(projectReworkService).validateReworkRecord(eq(200L));
    }

    @Test
    void testGetReworkPage() {
        stubNames();
        ProjectReworkPageReqVO pageReqVO = new ProjectReworkPageReqVO();
        PageResult<ProjectReworkRecordDO> pageResult =
                new PageResult<>(Collections.singletonList(reworkDO()), 1L);
        when(projectReworkService.getReworkRecordPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectReworkRespVO>> result =
                projectReworkController.getReworkRecordPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("FX-001", result.getData().getList().get(0).getReworkNo());
        assertEquals("检修项目", result.getData().getList().get(0).getProjectName());
        assertEquals("YS-001", result.getData().getList().get(0).getAcceptanceNo());
        verify(projectReworkService).getReworkRecordPage(eq(pageReqVO));
    }

    private ProjectReworkRecordDO reworkDO() {
        return ProjectReworkRecordDO.builder()
                .id(200L)
                .reworkNo("FX-001")
                .projectId(10L)
                .acceptanceId(100L)
                .roundNo(1)
                .status(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus())
                .build();
    }

    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(100L)))
                .thenReturn(Collections.singletonList(ProjectAcceptanceRecordDO.builder()
                        .id(100L).acceptanceNo("YS-001").build()));
    }

}
