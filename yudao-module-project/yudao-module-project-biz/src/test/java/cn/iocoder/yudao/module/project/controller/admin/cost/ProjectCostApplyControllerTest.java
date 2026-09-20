package cn.iocoder.yudao.module.project.controller.admin.cost;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectCostApplyControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostApplyController projectCostApplyController;

    @Mock
    private ProjectCostApplyService projectCostApplyService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @BeforeEach
    void setUp() {
        ProjectResponseNameAssembler projectAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectApplicationResponseAssembler assembler = new ProjectApplicationResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectResponseNameAssembler", projectAssembler);
        ReflectionTestUtils.setField(assembler, "planApprovalMapper", planApprovalMapper);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectCostApplyController, "applicationResponseAssembler", assembler);
    }

    @Test
    void testCreateCostApply() {
        ProjectCostApplySaveReqVO createReqVO = saveReqVO();
        when(projectCostApplyService.createCostApply(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectCostApplyController.createCostApply(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateCostApply() {
        ProjectCostApplySaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectCostApplyController.updateCostApply(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectCostApplyService).updateCostApply(eq(updateReqVO));
    }

    @Test
    void testDeleteCostApply_usesLoginUser() {
        Long loginUserId = 30L;

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectCostApplyController.deleteCostApply(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectCostApplyService).deleteCostApply(eq(loginUserId), eq(100L));
        }
    }

    @Test
    void testGetCostApply_usesValidatePath() {
        stubNames();
        ProjectCostApplyDO costApply = costApplyDO(100L);
        when(projectCostApplyService.validateCostApply(eq(100L))).thenReturn(costApply);

        CommonResult<ProjectCostApplyRespVO> result = projectCostApplyController.getCostApply(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("FY-001", result.getData().getApplyNo());
        assertEquals("draft", result.getData().getApprovalStatus());
        assertNames(result.getData());
        assertEquals(new BigDecimal("100.00"), result.getData().getAmount());
        verify(projectCostApplyService).validateCostApply(100L);
    }

    @Test
    void testCostApplyAmount_serializesAsExactDecimalString() {
        ProjectCostApplyRespVO response = new ProjectCostApplyRespVO();
        response.setAmount(new BigDecimal("9999999999999999.99"));

        String json = JsonUtils.toJsonString(response);

        assertTrue(JsonUtils.parseTree(json).path("amount").isTextual());
        assertEquals("9999999999999999.99", JsonUtils.parseTree(json).path("amount").asText());
    }

    @Test
    void testGetCostApplyPage() {
        stubNames();
        ProjectCostApplyPageReqVO pageReqVO = new ProjectCostApplyPageReqVO();
        PageResult<ProjectCostApplyDO> pageResult = new PageResult<>(
                Collections.singletonList(costApplyDO(100L)), 1L);
        when(projectCostApplyService.getCostApplyPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectCostApplyRespVO>> result = projectCostApplyController.getCostApplyPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertNames(result.getData().getList().get(0));
    }

    @Test
    void testGetCostApplyVersionChain() {
        stubNames();
        ProjectCostApplyDO child = costApplyDO(200L);
        child.setRootApplyId(100L);
        child.setParentApplyId(100L);
        child.setVersionNo(2);
        child.setLatestFlag(true);
        ProjectCostApplyDO root = costApplyDO(100L);
        root.setVersionNo(1);
        root.setLatestFlag(false);
        when(projectCostApplyService.getCostApplyVersionChain(eq(200L))).thenReturn(Arrays.asList(child, root));

        CommonResult<List<ProjectCostApplyRespVO>> result =
                projectCostApplyController.getCostApplyVersionChain(200L);

        assertTrue(result.isSuccess());
        assertEquals(2, result.getData().size());
        assertEquals(200L, result.getData().get(0).getId());
        assertEquals(2, result.getData().get(0).getVersionNo());
        assertEquals(Boolean.TRUE, result.getData().get(0).getLatestFlag());
        assertEquals(100L, result.getData().get(1).getId());
        assertEquals(Boolean.FALSE, result.getData().get(1).getLatestFlag());
        result.getData().forEach(this::assertNames);
    }

    @Test
    void testSubmitCostApply_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectApplicationSubmitReqVO submitReqVO = new ProjectApplicationSubmitReqVO();
        submitReqVO.setId(100L);
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(40L));
        submitReqVO.setStartUserSelectAssignees(assignees);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectCostApplyController.submitCostApply(submitReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectCostApplyService).submitCostApply(eq(loginUserId), eq(100L), eq(assignees));
        }
    }

    @Test
    void testChangeCostApply_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectCostApplyChangeReqVO changeReqVO = new ProjectCostApplyChangeReqVO();
        changeReqVO.setId(100L);
        changeReqVO.setApplyNo("FY-002");
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(40L));
        changeReqVO.setStartUserSelectAssignees(assignees);
        when(projectCostApplyService.changeCostApply(eq(loginUserId), eq(changeReqVO))).thenReturn(200L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Long> result = projectCostApplyController.changeCostApply(changeReqVO);

            assertTrue(result.isSuccess());
            assertEquals(200L, result.getData());
            verify(projectCostApplyService).changeCostApply(eq(loginUserId), eq(changeReqVO));
        }
    }

    @Test
    void testControllerDoesNotExposeStandaloneConfirmEndpoint() {
        boolean hasConfirmEndpoint = Arrays.stream(ProjectCostApplyController.class.getDeclaredMethods())
                .anyMatch(method -> "confirmCostApply".equals(method.getName()));

        assertFalse(hasConfirmEndpoint);
    }

    private ProjectCostApplySaveReqVO saveReqVO() {
        ProjectCostApplySaveReqVO reqVO = new ProjectCostApplySaveReqVO();
        reqVO.setApplyNo("FY-001");
        reqVO.setProjectId(10L);
        reqVO.setApplicantUserId(20L);
        reqVO.setApplicantDeptId(30L);
        reqVO.setCostType("transport");
        reqVO.setAmount(new BigDecimal("100.00"));
        reqVO.setOccurDate(LocalDate.of(2026, 7, 1));
        return reqVO;
    }

    @SuppressWarnings("unchecked")
    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("维修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(20L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(20L))).thenReturn(Collections.singletonMap(20L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(30L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, dept));
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singletonList(40L))))
                .thenReturn(Collections.singletonList(ProjectPlanApprovalDO.builder().id(40L).planNo("JH-001").build()));
    }

    private void assertNames(ProjectCostApplyRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("JH-001", response.getPlanApprovalNo());
        assertEquals(10L, response.getProjectId());
        assertEquals(20L, response.getApplicantUserId());
        assertEquals(30L, response.getApplicantDeptId());
        assertEquals(40L, response.getPlanApprovalId());
    }

    private ProjectCostApplyDO costApplyDO(Long id) {
        return ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(10L)
                .applicantUserId(20L)
                .applicantDeptId(30L)
                .planApprovalId(40L)
                .costType("transport")
                .amount(new BigDecimal("100.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus("draft")
                .versionNo(1)
                .latestFlag(true)
                .build();
    }

}
