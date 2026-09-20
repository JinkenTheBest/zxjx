package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileCostApplyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMobileApplyControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileApplyController projectMobileApplyController;

    @Mock
    private ProjectCostApplyService projectCostApplyService;
    @Mock
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper itemMapper;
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
        ProjectMaterialRequisitionResponseAssembler materialAssembler = new ProjectMaterialRequisitionResponseAssembler();
        ReflectionTestUtils.setField(materialAssembler, "applicationResponseAssembler", assembler);
        ReflectionTestUtils.setField(materialAssembler, "itemMapper", itemMapper);
        ReflectionTestUtils.setField(materialAssembler, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(projectMobileApplyController, "applicationResponseAssembler", assembler);
        ReflectionTestUtils.setField(projectMobileApplyController, "materialResponseAssembler", materialAssembler);
    }

    @Test
    void testCreateMyCostApply_usesLoginUserAndDept() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectMobileCostApplyCreateReqVO createReqVO = costCreateReqVO();
        when(projectCostApplyService.createMyCostApply(eq(loginUserId), eq(loginDeptId),
                any(ProjectCostApplySaveReqVO.class))).thenReturn(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(loginDeptId);

            CommonResult<Long> result = projectMobileApplyController.createMyCostApply(createReqVO);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
            ArgumentCaptor<ProjectCostApplySaveReqVO> captor =
                    ArgumentCaptor.forClass(ProjectCostApplySaveReqVO.class);
            verify(projectCostApplyService).createMyCostApply(eq(loginUserId), eq(loginDeptId), captor.capture());
            assertEquals("FY-MOBILE", captor.getValue().getApplyNo());
            assertEquals(loginUserId, captor.getValue().getApplicantUserId());
            assertEquals(loginDeptId, captor.getValue().getApplicantDeptId());
        }
    }

    @Test
    void testGetMyCostApplyPage_usesLoginUser() {
        stubNames();
        Long loginUserId = 30L;
        ProjectCostApplyPageReqVO pageReqVO = new ProjectCostApplyPageReqVO();
        ProjectCostApplyDO costApply = costApplyDO(100L);
        PageResult<ProjectCostApplyDO> pageResult = new PageResult<>(Collections.singletonList(costApply), 1L);
        when(projectCostApplyService.getMyCostApplyPage(eq(loginUserId), eq(pageReqVO))).thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectCostApplyRespVO>> result =
                    projectMobileApplyController.getMyCostApplyPage(pageReqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals(100L, result.getData().getList().get(0).getId());
            assertCostNames(result.getData().getList().get(0));
            verify(projectCostApplyService).getMyCostApplyPage(loginUserId, pageReqVO);
        }
    }

    @Test
    void testGetMyCostApply_usesLoginUser() {
        stubNames();
        Long loginUserId = 30L;
        ProjectCostApplyDO costApply = costApplyDO(100L);
        when(projectCostApplyService.getMyCostApply(eq(loginUserId), eq(100L))).thenReturn(costApply);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectCostApplyRespVO> result = projectMobileApplyController.getMyCostApply(100L);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData().getId());
            assertEquals("FY-MOBILE", result.getData().getApplyNo());
            assertCostNames(result.getData());
            assertEquals(new BigDecimal("100.00"), result.getData().getAmount());
            verify(projectCostApplyService).getMyCostApply(loginUserId, 100L);
        }
    }

    @Test
    void testSubmitMyCostApply_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectApplicationSubmitReqVO submitReqVO = submitReqVO(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectMobileApplyController.submitMyCostApply(submitReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectCostApplyService).submitMyCostApply(eq(loginUserId), eq(100L),
                    eq(submitReqVO.getStartUserSelectAssignees()));
        }
    }

    @Test
    void testCreateMyMaterialRequisition_usesLoginUserAndDept() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectMobileMaterialRequisitionCreateReqVO createReqVO = materialCreateReqVO();
        when(projectMaterialRequisitionService.createMyMaterialRequisition(eq(loginUserId), eq(loginDeptId),
                any(ProjectMaterialRequisitionSaveReqVO.class))).thenReturn(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(loginDeptId);

            CommonResult<Long> result = projectMobileApplyController.createMyMaterialRequisition(createReqVO);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
            ArgumentCaptor<ProjectMaterialRequisitionSaveReqVO> captor =
                    ArgumentCaptor.forClass(ProjectMaterialRequisitionSaveReqVO.class);
            verify(projectMaterialRequisitionService).createMyMaterialRequisition(eq(loginUserId), eq(loginDeptId),
                    captor.capture());
            assertEquals("LL-MOBILE", captor.getValue().getRequisitionNo());
            assertEquals(loginUserId, captor.getValue().getApplicantUserId());
            assertEquals(loginDeptId, captor.getValue().getApplicantDeptId());
            assertEquals(1, captor.getValue().getItems().size());
            assertEquals(300L, captor.getValue().getItems().get(0).getMaterialId());
        }
    }

    @Test
    void testGetMyMaterialRequisitionPage_usesLoginUser() {
        stubNames();
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(100L)))
                .thenReturn(Collections.singletonList(
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(100L).build()));
        Long loginUserId = 30L;
        ProjectMaterialRequisitionPageReqVO pageReqVO = new ProjectMaterialRequisitionPageReqVO();
        ProjectMaterialRequisitionDO requisition = requisitionDO(100L);
        PageResult<ProjectMaterialRequisitionDO> pageResult = new PageResult<>(
                Collections.singletonList(requisition), 1L);
        when(projectMaterialRequisitionService.getMyMaterialRequisitionPage(eq(loginUserId), eq(pageReqVO)))
                .thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectMaterialRequisitionRespVO>> result =
                    projectMobileApplyController.getMyMaterialRequisitionPage(pageReqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals(100L, result.getData().getList().get(0).getId());
            assertMaterialNames(result.getData().getList().get(0));
            assertEquals(1, result.getData().getList().get(0).getItemCount());
            org.junit.jupiter.api.Assertions.assertNull(result.getData().getList().get(0).getItems());
            verify(projectMaterialRequisitionService).getMyMaterialRequisitionPage(loginUserId, pageReqVO);
        }
    }

    @Test
    void testGetMyMaterialRequisition_usesLoginUserAndIncludesItems() {
        stubNames();
        Long loginUserId = 30L;
        ProjectMaterialRequisitionDO requisition = requisitionDO(100L);
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(200L)
                .requisitionId(100L)
                .materialId(300L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectMaterialRequisitionService.getMyMaterialRequisition(eq(loginUserId), eq(100L)))
                .thenReturn(requisition);
        when(projectMaterialRequisitionService.getMaterialRequisitionItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(100L)))
                .thenReturn(Collections.singletonList(item));
        stubMaterialName();

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectMaterialRequisitionRespVO> result =
                    projectMobileApplyController.getMyMaterialRequisition(100L);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData().getId());
            assertEquals(1, result.getData().getItems().size());
            assertEquals(300L, result.getData().getItems().get(0).getMaterialId());
            assertMaterialNames(result.getData());
            assertEquals(1, result.getData().getItemCount());
            assertEquals("液压油", result.getData().getItems().get(0).getMaterialName());
            assertEquals(new BigDecimal("10.00"), result.getData().getItems().get(0).getAmount());
            verify(projectMaterialRequisitionService).getMyMaterialRequisition(loginUserId, 100L);
        }
    }

    @Test
    void testSubmitMyMaterialRequisition_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectApplicationSubmitReqVO submitReqVO = submitReqVO(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectMobileApplyController.submitMyMaterialRequisition(submitReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).submitMyMaterialRequisition(eq(loginUserId), eq(100L),
                    eq(submitReqVO.getStartUserSelectAssignees()));
        }
    }

    @Test
    void testWithdrawMyMaterialRequisition_usesLoginUserAndReason() {
        Long loginUserId = 30L;

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectMobileApplyController.withdrawMyMaterialRequisition(
                    100L, "  不再需要  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).withdrawMyMaterialRequisition(eq(loginUserId), eq(100L),
                    eq("  不再需要  "));
        }
    }

    @Test
    void testCancelMyMaterialRequisition_usesLoginUserAndReason() {
        Long loginUserId = 30L;

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectMobileApplyController.cancelMyMaterialRequisition(
                    100L, "  草稿作废  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).cancelMyMaterialRequisition(eq(loginUserId), eq(100L),
                    eq("  草稿作废  "));
        }
    }

    @Test
    void testUpdateMyMaterialRequisition_usesLoginUser() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectMobileMaterialRequisitionCreateReqVO updateReqVO = materialCreateReqVO();
        ProjectMaterialRequisitionSaveReqVO expectedReqVO = BeanUtils.toBean(updateReqVO,
                ProjectMaterialRequisitionSaveReqVO.class);
        expectedReqVO.setId(100L);
        expectedReqVO.setApplicantUserId(loginUserId);
        expectedReqVO.setApplicantDeptId(loginDeptId);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(loginDeptId);

            CommonResult<Boolean> result = projectMobileApplyController.updateMyMaterialRequisition(100L, updateReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).updateMyMaterialRequisition(eq(loginUserId), eq(expectedReqVO));
        }
    }

    private ProjectMobileCostApplyCreateReqVO costCreateReqVO() {
        ProjectMobileCostApplyCreateReqVO reqVO = new ProjectMobileCostApplyCreateReqVO();
        reqVO.setApplyNo("FY-MOBILE");
        reqVO.setProjectId(10L);
        reqVO.setCostType("transport");
        reqVO.setAmount(new BigDecimal("100.00"));
        reqVO.setOccurDate(LocalDate.of(2026, 7, 1));
        reqVO.setDescription("Site transport");
        return reqVO;
    }

    private ProjectMobileMaterialRequisitionCreateReqVO materialCreateReqVO() {
        ProjectMobileMaterialRequisitionCreateReqVO reqVO = new ProjectMobileMaterialRequisitionCreateReqVO();
        reqVO.setRequisitionNo("LL-MOBILE");
        reqVO.setProjectId(10L);
        reqVO.setReason("Repair use");
        ProjectMobileMaterialRequisitionCreateReqVO.Item item =
                new ProjectMobileMaterialRequisitionCreateReqVO.Item();
        item.setMaterialId(300L);
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectApplicationSubmitReqVO submitReqVO(Long id) {
        ProjectApplicationSubmitReqVO reqVO = new ProjectApplicationSubmitReqVO();
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(40L));
        reqVO.setId(id);
        reqVO.setStartUserSelectAssignees(assignees);
        return reqVO;
    }

    private ProjectCostApplyDO costApplyDO(Long id) {
        return ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-MOBILE")
                .projectId(10L)
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .planApprovalId(50L)
                .costType("transport")
                .amount(new BigDecimal("100.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus("draft")
                .versionNo(1)
                .latestFlag(true)
                .build();
    }

    private ProjectMaterialRequisitionDO requisitionDO(Long id) {
        return ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-MOBILE")
                .projectId(10L)
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .planApprovalId(50L)
                .reason("Repair use")
                .approvalStatus("draft")
                .versionNo(1)
                .latestFlag(true)
                .build();
    }

    @SuppressWarnings("unchecked")
    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("维修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.singletonMap(40L, dept));
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singletonList(50L))))
                .thenReturn(Collections.singletonList(ProjectPlanApprovalDO.builder().id(50L).planNo("JH-001").build()));
    }

    @SuppressWarnings("unchecked")
    private void stubMaterialName() {
        when(materialMapper.selectList(any(SFunction.class), eq(Collections.singletonList(300L))))
                .thenReturn(Collections.singletonList(ProjectMaterialDO.builder().id(300L).materialName("液压油").build()));
    }

    private void assertCostNames(ProjectCostApplyRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("JH-001", response.getPlanApprovalNo());
        assertEquals(10L, response.getProjectId());
        assertEquals(30L, response.getApplicantUserId());
        assertEquals(40L, response.getApplicantDeptId());
        assertEquals(50L, response.getPlanApprovalId());
    }

    private void assertMaterialNames(ProjectMaterialRequisitionRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("JH-001", response.getPlanApprovalNo());
        assertEquals(10L, response.getProjectId());
        assertEquals(30L, response.getApplicantUserId());
        assertEquals(40L, response.getApplicantDeptId());
        assertEquals(50L, response.getPlanApprovalId());
    }

}
