package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.function.BiPredicate;

final class ProjectDashboardMaterialAssembler {

    List<ProjectMaterialRequisitionItemDO> filterItems(List<ProjectMaterialRequisitionItemDO> items,
            Map<Long, ProjectMaterialRequisitionDO> requisitionMap, Map<Long, ProjectBaseDO> projectMap,
            Map<Long, ProjectMaterialDO> materialMap, BiPredicate<ProjectBaseDO, ProjectMaterialDO> filter) {
        if (filter == null) return items;
        return items.stream().filter(item -> {
            ProjectMaterialRequisitionDO requisition = requisitionMap.get(item.getRequisitionId());
            ProjectBaseDO project = requisition == null ? null : projectMap.get(requisition.getProjectId());
            return filter.test(project, materialMap.get(item.getMaterialId()));
        }).collect(Collectors.toList());
    }

    List<ProjectMaterialRequisitionDO> filterRequisitions(List<ProjectMaterialRequisitionDO> requisitions,
                                                          List<ProjectMaterialRequisitionItemDO> items) {
        Set<Long> ids = items.stream().map(ProjectMaterialRequisitionItemDO::getRequisitionId)
                .filter(id -> id != null).collect(Collectors.toSet());
        return requisitions.stream().filter(row -> ids.contains(row.getId())).collect(Collectors.toList());
    }

    List<Long> collectRequisitionIds(List<ProjectMaterialRequisitionDO> requisitions) {
        return requisitions.stream()
                .map(ProjectMaterialRequisitionDO::getId)
                .filter(id -> id != null)
                .collect(Collectors.toList());
    }

    List<Long> collectProjectIds(List<ProjectMaterialRequisitionItemDO> items,
                                 Map<Long, ProjectMaterialRequisitionDO> requisitionMap) {
        return new ArrayList<>(aggregateProjectMaterial(items, requisitionMap).keySet());
    }

    List<Long> collectMaterialIds(List<ProjectMaterialRequisitionItemDO> items) {
        return new ArrayList<>(aggregateMaterial(items).keySet());
    }

    ProjectDashboardMaterialRespVO buildMaterial(List<ProjectMaterialRequisitionDO> requisitions,
                                                 List<ProjectMaterialRequisitionItemDO> items,
                                                 Map<Long, ProjectMaterialRequisitionDO> requisitionMap,
                                                 Map<Long, ProjectBaseDO> projectMap,
                                                 Map<Long, ProjectMaterialDO> materialMap) {
        return new ProjectDashboardMaterialRespVO()
                .setTotalAmount(sumMaterialAmount(items))
                .setTotalQuantity(sumMaterialQuantity(items))
                .setRequisitionCount((long) requisitions.size())
                .setItemCount((long) items.size())
                .setProjectMaterialList(buildProjectMaterialList(items, requisitionMap, projectMap))
                .setMaterialList(buildMaterialList(items, materialMap));
    }

    private List<ProjectDashboardMaterialRespVO.ProjectMaterialRespVO> buildProjectMaterialList(
            List<ProjectMaterialRequisitionItemDO> items,
            Map<Long, ProjectMaterialRequisitionDO> requisitionMap,
            Map<Long, ProjectBaseDO> projectMap) {
        Map<Long, MaterialAggregate> aggregateMap = aggregateProjectMaterial(items, requisitionMap);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(materialEntryComparator())
                .map(entry -> {
                    ProjectBaseDO project = projectMap.get(entry.getKey());
                    return new ProjectDashboardMaterialRespVO.ProjectMaterialRespVO()
                            .setProjectId(entry.getKey())
                            .setProjectCode(project == null ? null : project.getProjectCode())
                            .setProjectName(project == null ? null : project.getProjectName())
                            .setQuantity(entry.getValue().getQuantity())
                            .setAmount(entry.getValue().getAmount())
                            .setRequisitionCount(entry.getValue().getRequisitionCount())
                            .setItemCount(entry.getValue().getItemCount());
                })
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardMaterialRespVO.MaterialRespVO> buildMaterialList(
            List<ProjectMaterialRequisitionItemDO> items, Map<Long, ProjectMaterialDO> materialMap) {
        Map<Long, MaterialAggregate> aggregateMap = aggregateMaterial(items);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(materialEntryComparator())
                .map(entry -> {
                    ProjectMaterialDO material = materialMap.get(entry.getKey());
                    return new ProjectDashboardMaterialRespVO.MaterialRespVO()
                            .setMaterialId(entry.getKey())
                            .setMaterialCode(material == null ? null : material.getMaterialCode())
                            .setMaterialName(material == null ? null : material.getMaterialName())
                            .setSpecModel(material == null ? null : material.getSpecModel())
                            .setUnit(material == null ? null : material.getUnit())
                            .setQuantity(entry.getValue().getQuantity())
                            .setAmount(entry.getValue().getAmount())
                            .setItemCount(entry.getValue().getItemCount());
                })
                .collect(Collectors.toList());
    }

    private Map<Long, MaterialAggregate> aggregateProjectMaterial(List<ProjectMaterialRequisitionItemDO> items,
            Map<Long, ProjectMaterialRequisitionDO> requisitionMap) {
        Map<Long, MaterialAggregate> aggregateMap = new TreeMap<>();
        items.forEach(item -> {
            ProjectMaterialRequisitionDO requisition = requisitionMap.get(item.getRequisitionId());
            if (requisition == null || requisition.getProjectId() == null) {
                return;
            }
            aggregateMap.computeIfAbsent(requisition.getProjectId(), ignored -> new MaterialAggregate())
                    .add(ProjectDashboardCommon.defaultDecimal(item.getQty()),
                            ProjectDashboardCommon.defaultDecimal(item.getAmount()), item.getRequisitionId());
        });
        return aggregateMap;
    }

    private Map<Long, MaterialAggregate> aggregateMaterial(List<ProjectMaterialRequisitionItemDO> items) {
        Map<Long, MaterialAggregate> aggregateMap = new TreeMap<>();
        items.forEach(item -> {
            if (item.getMaterialId() == null) {
                return;
            }
            aggregateMap.computeIfAbsent(item.getMaterialId(), ignored -> new MaterialAggregate())
                    .add(ProjectDashboardCommon.defaultDecimal(item.getQty()),
                            ProjectDashboardCommon.defaultDecimal(item.getAmount()), item.getRequisitionId());
        });
        return aggregateMap;
    }

    private Comparator<Map.Entry<Long, MaterialAggregate>> materialEntryComparator() {
        return Comparator.<Map.Entry<Long, MaterialAggregate>, BigDecimal>comparing(
                        entry -> entry.getValue().getAmount())
                .reversed()
                .thenComparing(Map.Entry::getKey);
    }

    private BigDecimal sumMaterialAmount(List<ProjectMaterialRequisitionItemDO> items) {
        return items.stream()
                .map(ProjectMaterialRequisitionItemDO::getAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumMaterialQuantity(List<ProjectMaterialRequisitionItemDO> items) {
        return items.stream()
                .map(ProjectMaterialRequisitionItemDO::getQty)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static class MaterialAggregate {

        private BigDecimal quantity = BigDecimal.ZERO;
        private BigDecimal amount = BigDecimal.ZERO;
        private long itemCount;
        private final Set<Long> requisitionIds = new HashSet<>();

        void add(BigDecimal quantity, BigDecimal amount, Long requisitionId) {
            this.quantity = this.quantity.add(quantity);
            this.amount = this.amount.add(amount);
            itemCount++;
            if (requisitionId != null) {
                requisitionIds.add(requisitionId);
            }
        }

        BigDecimal getQuantity() {
            return quantity;
        }

        BigDecimal getAmount() {
            return amount;
        }

        Long getItemCount() {
            return itemCount;
        }

        Long getRequisitionCount() {
            return (long) requisitionIds.size();
        }

    }

}
