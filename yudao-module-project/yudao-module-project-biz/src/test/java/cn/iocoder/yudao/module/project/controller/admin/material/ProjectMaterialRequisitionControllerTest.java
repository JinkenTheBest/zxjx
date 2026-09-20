package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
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

class ProjectMaterialRequisitionControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMaterialRequisitionController projectMaterialRequisitionController;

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
        ReflectionTestUtils.setField(projectMaterialRequisitionController, "materialResponseAssembler", materialAssembler);
    }

    @Test
    void testCreateMaterialRequisition() {
        ProjectMaterialRequisitionSaveReqVO createReqVO = saveReqVO();
        when(projectMaterialRequisitionService.createMaterialRequisition(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectMaterialRequisitionController.createMaterialRequisition(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateMaterialRequisition() {
        ProjectMaterialRequisitionSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result =
                projectMaterialRequisitionController.updateMaterialRequisition(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectMaterialRequisitionService).updateMaterialRequisition(eq(updateReqVO));
    }

    @Test
    void testDeleteMaterialRequisition_usesLoginUser() {
        Long loginUserId = 30L;

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result = projectMaterialRequisitionController.deleteMaterialRequisition(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).deleteMaterialRequisition(eq(loginUserId), eq(100L));
        }
    }

    @Test
    void testGetMaterialRequisition_includesItemsAndUsesValidatePath() {
        stubNames();
        ProjectMaterialRequisitionDO requisition = requisitionDO(100L);
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(200L)
                .requisitionId(100L)
                .materialId(300L)
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .remark("Hydraulic oil")
                .build();
        when(projectMaterialRequisitionService.validateMaterialRequisition(eq(100L))).thenReturn(requisition);
        when(projectMaterialRequisitionService.getMaterialRequisitionItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(100L)))
                .thenReturn(Collections.singletonList(item));
        stubMaterialName();

        CommonResult<ProjectMaterialRequisitionRespVO> result =
                projectMaterialRequisitionController.getMaterialRequisition(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("LL-001", result.getData().getRequisitionNo());
        assertEquals(1, result.getData().getItems().size());
        assertEquals(200L, result.getData().getItems().get(0).getId());
        assertEquals(300L, result.getData().getItems().get(0).getMaterialId());
        assertNames(result.getData());
        assertEquals(1, result.getData().getItemCount());
        assertEquals("液压油", result.getData().getItems().get(0).getMaterialName());
        assertEquals(new BigDecimal("10.00"), result.getData().getItems().get(0).getAmount());
        verify(projectMaterialRequisitionService).validateMaterialRequisition(100L);
    }

    @Test
    void testGetMaterialRequisitionPage() {
        stubNames();
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(100L)))
                .thenReturn(Arrays.asList(
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(100L).build(),
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(100L).build()));
        ProjectMaterialRequisitionPageReqVO pageReqVO = new ProjectMaterialRequisitionPageReqVO();
        PageResult<ProjectMaterialRequisitionDO> pageResult = new PageResult<>(
                Collections.singletonList(requisitionDO(100L)), 1L);
        when(projectMaterialRequisitionService.getMaterialRequisitionPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectMaterialRequisitionRespVO>> result =
                projectMaterialRequisitionController.getMaterialRequisitionPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertNames(result.getData().getList().get(0));
        assertEquals(2, result.getData().getList().get(0).getItemCount());
        org.junit.jupiter.api.Assertions.assertNull(result.getData().getList().get(0).getItems());
    }

    @Test
    void testGetMaterialRequisitionVersionChain() {
        stubNames();
        when(itemMapper.selectListByRequisitionIds(Arrays.asList(200L, 100L)))
                .thenReturn(Collections.singletonList(
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(200L).build()));
        ProjectMaterialRequisitionDO child = requisitionDO(200L);
        child.setRootApplyId(100L);
        child.setParentApplyId(100L);
        child.setVersionNo(2);
        child.setLatestFlag(true);
        ProjectMaterialRequisitionDO root = requisitionDO(100L);
        root.setVersionNo(1);
        root.setLatestFlag(false);
        when(projectMaterialRequisitionService.getMaterialRequisitionVersionChain(eq(200L)))
                .thenReturn(Arrays.asList(child, root));

        CommonResult<List<ProjectMaterialRequisitionRespVO>> result =
                projectMaterialRequisitionController.getMaterialRequisitionVersionChain(200L);

        assertTrue(result.isSuccess());
        assertEquals(2, result.getData().size());
        assertEquals(200L, result.getData().get(0).getId());
        assertEquals(2, result.getData().get(0).getVersionNo());
        assertEquals(Boolean.TRUE, result.getData().get(0).getLatestFlag());
        assertEquals(100L, result.getData().get(1).getId());
        assertEquals(Boolean.FALSE, result.getData().get(1).getLatestFlag());
        result.getData().forEach(this::assertNames);
        assertEquals(1, result.getData().get(0).getItemCount());
        assertEquals(0, result.getData().get(1).getItemCount());
    }

    @Test
    void testSubmitMaterialRequisition_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectApplicationSubmitReqVO submitReqVO = new ProjectApplicationSubmitReqVO();
        submitReqVO.setId(100L);
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(40L));
        submitReqVO.setStartUserSelectAssignees(assignees);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Boolean> result =
                    projectMaterialRequisitionController.submitMaterialRequisition(submitReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialRequisitionService).submitMaterialRequisition(eq(loginUserId), eq(100L),
                    eq(assignees));
        }
    }

    @Test
    void testChangeMaterialRequisition_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectMaterialRequisitionChangeReqVO changeReqVO = new ProjectMaterialRequisitionChangeReqVO();
        changeReqVO.setId(100L);
        changeReqVO.setRequisitionNo("LL-002");
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(40L));
        changeReqVO.setStartUserSelectAssignees(assignees);
        when(projectMaterialRequisitionService.changeMaterialRequisition(eq(loginUserId), eq(changeReqVO)))
                .thenReturn(200L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Long> result =
                    projectMaterialRequisitionController.changeMaterialRequisition(changeReqVO);

            assertTrue(result.isSuccess());
            assertEquals(200L, result.getData());
            verify(projectMaterialRequisitionService).changeMaterialRequisition(eq(loginUserId), eq(changeReqVO));
        }
    }

    @Test
    void testControllerDoesNotExposeStandaloneConfirmEndpoint() {
        boolean hasConfirmEndpoint = Arrays.stream(ProjectMaterialRequisitionController.class.getDeclaredMethods())
                .anyMatch(method -> "confirmMaterialRequisition".equals(method.getName()));

        assertFalse(hasConfirmEndpoint);
    }

    private ProjectMaterialRequisitionSaveReqVO saveReqVO() {
        ProjectMaterialRequisitionSaveReqVO reqVO = new ProjectMaterialRequisitionSaveReqVO();
        reqVO.setRequisitionNo("LL-001");
        reqVO.setProjectId(10L);
        reqVO.setApplicantUserId(20L);
        reqVO.setApplicantDeptId(30L);
        ProjectMaterialRequisitionSaveReqVO.Item item = new ProjectMaterialRequisitionSaveReqVO.Item();
        item.setMaterialId(300L);
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectMaterialRequisitionDO requisitionDO(Long id) {
        return ProjectMaterialRequisitionDO.builder()
                .id(id)
                .requisitionNo("LL-001")
                .projectId(10L)
                .applicantUserId(20L)
                .applicantDeptId(30L)
                .planApprovalId(40L)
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

    @SuppressWarnings("unchecked")
    private void stubMaterialName() {
        when(materialMapper.selectList(any(SFunction.class), eq(Collections.singletonList(300L))))
                .thenReturn(Collections.singletonList(ProjectMaterialDO.builder().id(300L).materialName("液压油").build()));
    }

    private void assertNames(ProjectMaterialRequisitionRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("JH-001", response.getPlanApprovalNo());
        assertEquals(10L, response.getProjectId());
        assertEquals(20L, response.getApplicantUserId());
        assertEquals(30L, response.getApplicantDeptId());
        assertEquals(40L, response.getPlanApprovalId());
    }

}
