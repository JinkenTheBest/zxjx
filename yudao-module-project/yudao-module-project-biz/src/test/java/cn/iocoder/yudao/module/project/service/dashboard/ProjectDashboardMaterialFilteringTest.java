package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardMaterialFilteringTest {

    private final ProjectDashboardMaterialAssembler assembler = new ProjectDashboardMaterialAssembler();
    private final Map<Long, ProjectMaterialRequisitionDO> requisitions = new HashMap<>();
    private final Map<Long, ProjectBaseDO> projects = new HashMap<>();
    private final Map<Long, ProjectMaterialDO> materials = new HashMap<>();
    private List<ProjectMaterialRequisitionItemDO> items;

    @BeforeEach
    void setUp() {
        ProjectMaterialRequisitionDO first = new ProjectMaterialRequisitionDO();
        first.setId(1L);
        first.setProjectId(101L);
        ProjectMaterialRequisitionDO second = new ProjectMaterialRequisitionDO();
        second.setId(2L);
        second.setProjectId(102L);
        requisitions.put(1L, first);
        requisitions.put(2L, second);
        projects.put(101L, ProjectBaseDO.builder().id(101L).projectCode("P-101").projectName("同名项目").build());
        projects.put(102L, ProjectBaseDO.builder().id(102L).projectCode("P-102").projectName("同名项目").build());
        materials.put(11L, ProjectMaterialDO.builder().id(11L).materialCode("M-11").materialName("轴承").build());
        materials.put(12L, ProjectMaterialDO.builder().id(12L).materialCode("M-12").materialName("轴承").build());
        items = Arrays.asList(item(1L, 1L, 11L, "2", "10.25"),
                item(2L, 1L, 12L, "3", "15.75"),
                item(3L, 2L, 11L, "4", "28.50"));
    }

    @Test
    void projectSelectionRebuildsBothDimensionsFromMatchingItems() {
        ProjectDashboardMaterialRespVO result = aggregate((project, material) -> project != null
                && "P-101".equals(project.getProjectCode()));

        assertDecimal("26.00", result.getTotalAmount());
        assertDecimal("5", result.getTotalQuantity());
        assertEquals(1, result.getProjectMaterialList().size());
        assertEquals(2, result.getMaterialList().size());
        assertEquals(1L, result.getRequisitionCount());
        assertEquals(1L, result.getProjectMaterialList().get(0).getRequisitionCount());
    }

    @Test
    void materialSelectionRetainsEveryMatchingProject() {
        ProjectDashboardMaterialRespVO result = aggregate((project, material) -> material != null
                && "M-11".equals(material.getMaterialCode()));

        assertDecimal("38.75", result.getTotalAmount());
        assertDecimal("6", result.getTotalQuantity());
        assertEquals(2, result.getProjectMaterialList().size());
        assertEquals(1, result.getMaterialList().size());
        assertEquals(2L, result.getRequisitionCount());
        assertEquals(11L, result.getMaterialList().get(0).getMaterialId());
    }

    @Test
    void combinedSelectionUsesIntersectionBeforeAggregation() {
        ProjectDashboardMaterialRespVO result = aggregate((project, material) -> project != null && material != null
                && "P-101".equals(project.getProjectCode()) && "M-12".equals(material.getMaterialCode()));

        assertDecimal("15.75", result.getTotalAmount());
        assertDecimal("3", result.getTotalQuantity());
        assertEquals(1, result.getProjectMaterialList().size());
        assertEquals(1, result.getMaterialList().size());
        assertEquals(1L, result.getRequisitionCount());
        assertEquals(101L, result.getProjectMaterialList().get(0).getProjectId());
        assertEquals(12L, result.getMaterialList().get(0).getMaterialId());
    }

    @Test
    void noMatchingItemsProduceEmptyDistributions() {
        ProjectDashboardMaterialRespVO result = aggregate((project, material) -> false);

        assertDecimal("0", result.getTotalAmount());
        assertEquals(0, result.getProjectMaterialList().size());
        assertEquals(0, result.getMaterialList().size());
        assertEquals(0L, result.getRequisitionCount());
    }

    @Test
    void unrestrictedSelectionPreservesAllAmountsAndDimensions() {
        ProjectDashboardMaterialRespVO result = aggregate((project, material) -> true);

        assertDecimal("54.50", result.getTotalAmount());
        assertDecimal("9", result.getTotalQuantity());
        assertEquals(2, result.getProjectMaterialList().size());
        assertEquals(2, result.getMaterialList().size());
    }

    private ProjectDashboardMaterialRespVO aggregate(BiPredicate<ProjectBaseDO, ProjectMaterialDO> predicate) {
        List<ProjectMaterialRequisitionItemDO> selected = assembler.filterItems(
                items, requisitions, projects, materials, predicate);
        List<ProjectMaterialRequisitionDO> selectedRequisitions = assembler.filterRequisitions(
                Arrays.asList(requisitions.get(1L), requisitions.get(2L)), selected);
        return assembler.buildMaterial(selectedRequisitions,
                selected, requisitions, projects, materials);
    }

    private ProjectMaterialRequisitionItemDO item(Long id, Long requisitionId, Long materialId,
                                                   String quantity, String amount) {
        return ProjectMaterialRequisitionItemDO.builder().id(id).requisitionId(requisitionId)
                .materialId(materialId).qty(new BigDecimal(quantity)).amount(new BigDecimal(amount)).build();
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
