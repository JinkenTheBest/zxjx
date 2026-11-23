package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class ProjectApplicationResponseAssemblerTest extends BaseMockitoUnitTest {

    private final ProjectApplicationResponseAssembler assembler = new ProjectApplicationResponseAssembler();
    private final ProjectMaterialRequisitionResponseAssembler materialAssembler =
            new ProjectMaterialRequisitionResponseAssembler();
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper itemMapper;

    @BeforeEach
    void setUp() {
        ProjectResponseNameAssembler projectAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectAssembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(assembler, "projectResponseNameAssembler", projectAssembler);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(assembler, "planApprovalMapper", planApprovalMapper);
        ReflectionTestUtils.setField(materialAssembler, "applicationResponseAssembler", assembler);
        ReflectionTestUtils.setField(materialAssembler, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(materialAssembler, "itemMapper", itemMapper);
    }

    @Test
    void fillCosts_batchesRepeatedRelationsAndPreservesPageOrderIdsAndAmount() {
        ProjectCostApplyRespVO first = cost(9007199254740993L);
        ProjectCostApplyRespVO second = cost(9007199254740992L);
        List<ProjectCostApplyRespVO> rows = Arrays.asList(first, second);
        PageResult<ProjectCostApplyRespVO> page = new PageResult<>(rows, 31L);
        stubApplicantAndProjectNames();
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singletonList(40L))))
                .thenReturn(Collections.singletonList(ProjectPlanApprovalDO.builder()
                        .id(40L).planNo("JH-2026-001").build()));

        assertSame(page, assembler.fillCosts(page));

        assertSame(rows, page.getList());
        assertEquals(31L, page.getTotal());
        assertSame(first, rows.get(0));
        assertSame(second, rows.get(1));
        for (ProjectCostApplyRespVO row : rows) {
            assertEquals("维修项目", row.getProjectName());
            assertEquals("张三", row.getApplicantUserName());
            assertEquals("维修部", row.getApplicantDeptName());
            assertEquals("JH-2026-001", row.getPlanApprovalNo());
            assertEquals(10L, row.getProjectId());
            assertEquals(20L, row.getApplicantUserId());
            assertEquals(30L, row.getApplicantDeptId());
            assertEquals(40L, row.getPlanApprovalId());
            assertEquals(new BigDecimal("1200.00"), row.getAmount());
            assertEquals("draft", row.getApprovalStatus());
        }
        assertEquals(9007199254740993L, first.getId());
        verify(adminUserApi).getUserMap(Collections.singletonList(20L));
        verify(deptApi).getDeptMap(Collections.singletonList(30L));
        verify(projectBaseMapper).selectNamesByAuthorizedIds(Collections.singletonList(10L));
        verify(planApprovalMapper).selectList(any(SFunction.class), eq(Collections.singletonList(40L)));
    }

    @Test
    void fillPlans_addsApplicantNamesWithoutChangingPlanFields() {
        ProjectPlanApprovalRespVO response = new ProjectPlanApprovalRespVO();
        response.setId(40L);
        response.setProjectId(10L);
        response.setApplicantUserId(20L);
        response.setApplicantDeptId(30L);
        response.setPlanNo("JH-2026-001");
        response.setAmount(new BigDecimal("19.50"));
        response.setStatus("approved");
        stubApplicantAndProjectNames();

        assertSame(response, assembler.fillPlans(response));

        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("维修项目", response.getProjectName());
        assertEquals("JH-2026-001", response.getPlanNo());
        assertEquals(40L, response.getId());
        assertEquals(new BigDecimal("19.50"), response.getAmount());
        assertEquals("approved", response.getStatus());
        verifyNoInteractions(planApprovalMapper, materialMapper, itemMapper);
    }

    @Test
    void fillPlans_usesRawBudgetForPurchaseAndOutsourcingAndKeepsHistoricalTax() {
        ProjectPlanApprovalDO purchase = ProjectPlanApprovalDO.builder().planType(" 采购 ")
                .budget(new BigDecimal("9999999999999999.99")).budgetTaxRate(new BigDecimal("13"))
                .netBudget(new BigDecimal("8849557522123893.79646018")).build();
        ProjectPlanApprovalRespVO purchaseDetail = assembler.fillPlans(BeanUtils.toBean(purchase,
                ProjectPlanApprovalRespVO.class));
        JsonNode detail = JsonUtils.parseTree(JsonUtils.toJsonString(purchaseDetail));
        assertEquals("9999999999999999.99", detail.path("budgetText").asText());
        assertEquals("9999999999999999.99", detail.path("effectiveBudget").asText());
        assertNull(purchaseDetail.getBudgetTaxRate());
        assertNull(purchaseDetail.getNetBudget());

        ProjectPlanApprovalDO outsourcing = ProjectPlanApprovalDO.builder().planType("outsourcing")
                .budget(new BigDecimal("113.00")).budgetTaxRate(new BigDecimal("13"))
                .netBudget(new BigDecimal("100.00000000")).build();
        PageResult<ProjectPlanApprovalRespVO> page = assembler.fillPlans(new PageResult<>(Arrays.asList(
                BeanUtils.toBean(purchase, ProjectPlanApprovalRespVO.class),
                BeanUtils.toBean(outsourcing, ProjectPlanApprovalRespVO.class)), 2L));
        assertEquals(purchase.getBudget(), page.getList().get(0).getEffectiveBudget());
        assertNull(page.getList().get(0).getBudgetTaxRate());
        assertNull(page.getList().get(0).getNetBudget());
        assertEquals(outsourcing.getBudgetTaxRate(), page.getList().get(1).getBudgetTaxRate());
        assertEquals(outsourcing.getBudget(), page.getList().get(1).getEffectiveBudget());
        assertEquals(outsourcing.getNetBudget(), page.getList().get(1).getNetBudget());
        assertEquals(new BigDecimal("13"), purchase.getBudgetTaxRate());
    }

    @Test
    void outsourcingChineseTypeReturnsRawHistoricalBudget() {
        ProjectPlanApprovalRespVO response = new ProjectPlanApprovalRespVO();
        response.setPlanType("外协");
        response.setBudget(new BigDecimal("149.63"));
        response.setNetBudget(new BigDecimal("100.00000000"));
        assertEquals(new BigDecimal("149.63"), response.getEffectiveBudget());
    }

    @Test
    void fillCosts_mapsEachPlanByIdRatherThanQueryResultOrder() {
        ProjectCostApplyRespVO first = new ProjectCostApplyRespVO();
        first.setPlanApprovalId(40L);
        ProjectCostApplyRespVO second = new ProjectCostApplyRespVO();
        second.setPlanApprovalId(41L);
        List<ProjectCostApplyRespVO> rows = Arrays.asList(first, second);
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Arrays.asList(40L, 41L))))
                .thenReturn(Arrays.asList(
                        ProjectPlanApprovalDO.builder().id(41L).planNo("JH-002").build(),
                        ProjectPlanApprovalDO.builder().id(40L).planNo("JH-001").build()));

        assertSame(rows, assembler.fillCosts(rows));

        assertEquals("JH-001", first.getPlanApprovalNo());
        assertEquals("JH-002", second.getPlanApprovalNo());
        assertEquals(40L, first.getPlanApprovalId());
        assertEquals(41L, second.getPlanApprovalId());
        verify(planApprovalMapper).selectList(any(SFunction.class), eq(Arrays.asList(40L, 41L)));
        verifyNoInteractions(adminUserApi, deptApi, projectBaseMapper);
    }

    @Test
    void fillMaterialDetails_preservesItemCountAndAddsNamesInOneBatch() {
        ProjectMaterialRequisitionRespVO response = material();
        ProjectMaterialRequisitionRespVO.Item first = item(102L);
        ProjectMaterialRequisitionRespVO.Item second = item(101L);
        List<ProjectMaterialRequisitionRespVO.Item> items = Arrays.asList(first, second);
        response.setItems(items);
        stubApplicantAndProjectNames();
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singletonList(40L))))
                .thenReturn(Collections.singletonList(ProjectPlanApprovalDO.builder()
                        .id(40L).planNo("JH-2026-001").build()));
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(50L)))
                .thenReturn(Arrays.asList(
                        ProjectMaterialRequisitionItemDO.builder().id(102L).requisitionId(50L).build(),
                        ProjectMaterialRequisitionItemDO.builder().id(101L).requisitionId(50L).build()));
        when(materialMapper.selectList(any(SFunction.class), eq(Collections.singletonList(60L))))
                .thenReturn(Collections.singletonList(ProjectMaterialDO.builder()
                        .id(60L).materialName("液压油").build()));

        assertSame(response, materialAssembler.fill(response));

        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals("JH-2026-001", response.getPlanApprovalNo());
        assertEquals("维修项目", response.getProjectName());
        assertEquals(2, response.getItemCount());
        assertSame(items, response.getItems());
        assertEquals(102L, first.getId());
        assertEquals(101L, second.getId());
        for (ProjectMaterialRequisitionRespVO.Item item : items) {
            assertEquals("液压油", item.getMaterialName());
            assertEquals(60L, item.getMaterialId());
            assertEquals(50L, item.getRequisitionId());
            assertEquals(new BigDecimal("2.0000"), item.getQty());
            assertEquals(new BigDecimal("5.00"), item.getUnitPrice());
            assertEquals(new BigDecimal("10.00"), item.getAmount());
        }
        verify(materialMapper).selectList(any(SFunction.class), eq(Collections.singletonList(60L)));
    }

    @Test
    void fillMaterialList_keepsVersionCountWithoutAddingDetailRows() {
        ProjectMaterialRequisitionRespVO response = new ProjectMaterialRequisitionRespVO();
        response.setId(50L);
        PageResult<ProjectMaterialRequisitionRespVO> page =
                new PageResult<>(Collections.singletonList(response), 7L);
        when(itemMapper.selectListByRequisitionIds(Collections.singletonList(50L)))
                .thenReturn(Arrays.asList(
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(50L).build(),
                        ProjectMaterialRequisitionItemDO.builder().requisitionId(50L).build()));

        assertSame(page, materialAssembler.fill(page));

        assertEquals(2, response.getItemCount());
        assertEquals(7L, page.getTotal());
        assertNull(response.getItems());
        verifyNoInteractions(materialMapper, adminUserApi, deptApi, planApprovalMapper, projectBaseMapper);
    }

    @Test
    void fillCosts_missingVisibleRelationsStayNullWithoutIgnoringDataPermission() {
        ProjectCostApplyRespVO response = cost(1L);
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singletonList(40L))))
                .thenAnswer(invocation -> {
                    assertNull(DataPermissionContextHolder.get());
                    return Collections.emptyList();
                });

        assertSame(response, assembler.fillCosts(response));

        assertNull(response.getApplicantUserName());
        assertNull(response.getApplicantDeptName());
        assertNull(response.getPlanApprovalNo());
        assertNull(response.getProjectName());
        assertEquals(20L, response.getApplicantUserId());
        assertEquals(40L, response.getPlanApprovalId());
        assertNull(DataPermissionContextHolder.get());
    }

    @Test
    void fillMaterialDetails_unavailableMaterialNameStaysNull() {
        ProjectMaterialRequisitionRespVO response = new ProjectMaterialRequisitionRespVO();
        response.setId(50L);
        response.setItems(Collections.singletonList(item(101L)));
        when(materialMapper.selectList(any(SFunction.class), eq(Collections.singletonList(60L))))
                .thenAnswer(invocation -> {
                    assertNull(DataPermissionContextHolder.get());
                    return Collections.emptyList();
                });

        materialAssembler.fill(response);

        assertNull(response.getItems().get(0).getMaterialName());
        assertEquals(60L, response.getItems().get(0).getMaterialId());
        verifyNoInteractions(adminUserApi, deptApi, planApprovalMapper, projectBaseMapper);
    }

    @Test
    void fill_emptyAndNullInputsDoNotQueryDependencies() {
        assertNull(assembler.fillCosts((ProjectCostApplyRespVO) null));
        assertNull(assembler.fillCosts((PageResult<ProjectCostApplyRespVO>) null));
        assertEquals(Collections.emptyList(), assembler.fillCosts(Collections.emptyList()));
        assertNull(assembler.fillPlans((ProjectPlanApprovalRespVO) null));
        assertNull(assembler.fillPlans((PageResult<ProjectPlanApprovalRespVO>) null));
        PageResult<ProjectPlanApprovalRespVO> plans = new PageResult<>(Collections.emptyList(), 0L);
        assertSame(plans, assembler.fillPlans(plans));
        assertEquals(Collections.emptyList(), assembler.fillMaterials(Collections.emptyList()));
        assertNull(materialAssembler.fill((ProjectMaterialRequisitionRespVO) null));
        assertEquals(Collections.emptyList(), materialAssembler.fill(Collections.emptyList()));
        assembler.fillCosts(new ProjectCostApplyRespVO());
        verifyNoInteractions(adminUserApi, deptApi, projectBaseMapper, planApprovalMapper,
                materialMapper, itemMapper);
    }

    @Test
    void fillCosts_queryFailureIsNotReportedAsSuccessfulEmptyNames() {
        ProjectCostApplyRespVO response = new ProjectCostApplyRespVO();
        response.setApplicantUserId(20L);
        IllegalStateException failure = new IllegalStateException("user query failed");
        when(adminUserApi.getUserMap(anyCollection())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fillCosts(response)));
    }

    private void stubApplicantAndProjectNames() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(20L);
        user.setNickname("张三");
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(30L);
        dept.setName("维修部");
        when(adminUserApi.getUserMap(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonMap(20L, user));
        when(deptApi.getDeptMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, dept));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder()
                        .id(10L).projectName("维修项目").build()));
    }

    private ProjectCostApplyRespVO cost(Long id) {
        ProjectCostApplyRespVO response = new ProjectCostApplyRespVO();
        response.setId(id);
        response.setProjectId(10L);
        response.setApplicantUserId(20L);
        response.setApplicantDeptId(30L);
        response.setPlanApprovalId(40L);
        response.setAmount(new BigDecimal("1200.00"));
        response.setApprovalStatus("draft");
        return response;
    }

    private ProjectMaterialRequisitionRespVO material() {
        ProjectMaterialRequisitionRespVO response = new ProjectMaterialRequisitionRespVO();
        response.setId(50L);
        response.setProjectId(10L);
        response.setApplicantUserId(20L);
        response.setApplicantDeptId(30L);
        response.setPlanApprovalId(40L);
        return response;
    }

    private ProjectMaterialRequisitionRespVO.Item item(Long id) {
        ProjectMaterialRequisitionRespVO.Item item = new ProjectMaterialRequisitionRespVO.Item();
        item.setId(id);
        item.setRequisitionId(50L);
        item.setMaterialId(60L);
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        item.setAmount(new BigDecimal("10.00"));
        return item;
    }
}
