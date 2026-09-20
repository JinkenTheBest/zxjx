package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class ProjectDashboardWarningAssembler {

    private static final BigDecimal WARNING_STOCK_MULTIPLIER = new BigDecimal("1.30");

    ProjectDashboardWarningListRespVO buildWarningList(List<ProjectMaterialDO> materials) {
        List<ProjectDashboardWarningListRespVO.WarningMaterialRespVO> warningList = materials.stream()
                .map(this::buildInventoryWarning)
                .filter(Objects::nonNull)
                .sorted(warningMaterialComparator())
                .collect(Collectors.toList());
        return new ProjectDashboardWarningListRespVO()
                .setTotalWarningCount((long) warningList.size())
                .setHighWarningCount(countWarningsByLevel(warningList, "high"))
                .setMediumWarningCount(countWarningsByLevel(warningList, "medium"))
                .setLowWarningCount(countWarningsByLevel(warningList, "low"))
                .setWarningDistributionList(buildWarningDistributionList(warningList))
                .setWarningList(warningList);
    }

    private ProjectDashboardWarningListRespVO.WarningMaterialRespVO buildInventoryWarning(ProjectMaterialDO material) {
        if (material.getSafeStock() == null || material.getAvailableStock() == null) {
            return null;
        }
        BigDecimal safeStock = material.getSafeStock();
        BigDecimal currentStock = ProjectDashboardCommon.defaultDecimal(material.getCurrentStock());
        BigDecimal availableStock = material.getAvailableStock();
        if (availableStock.compareTo(safeStock.multiply(WARNING_STOCK_MULTIPLIER)) > 0) {
            return null;
        }
        boolean belowSafeStock = availableStock.compareTo(safeStock) < 0;
        String warningLevel = belowSafeStock ? "high" : "medium";
        return new ProjectDashboardWarningListRespVO.WarningMaterialRespVO()
                .setMaterialId(material.getId())
                .setMaterialCode(material.getMaterialCode())
                .setMaterialName(material.getMaterialName())
                .setSpecModel(material.getSpecModel())
                .setUnit(material.getUnit())
                .setWarningLevel(warningLevel)
                .setWarningReason(belowSafeStock ? "available_stock_below_safe_stock" : "available_stock_near_safe_stock")
                .setSafeStock(safeStock)
                .setCurrentStock(currentStock)
                .setAvailableStock(availableStock)
                .setStockGap(belowSafeStock ? safeStock.subtract(availableStock) : BigDecimal.ZERO);
    }

    private List<ProjectDashboardWarningListRespVO.WarningDistributionRespVO> buildWarningDistributionList(
            List<ProjectDashboardWarningListRespVO.WarningMaterialRespVO> warningList) {
        if (warningList.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Long> warningCountMap = warningList.stream()
                .collect(Collectors.groupingBy(ProjectDashboardWarningListRespVO.WarningMaterialRespVO::getWarningLevel,
                        TreeMap::new, Collectors.counting()));
        return warningCountMap.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, Long> entry) ->
                                ProjectDashboardCommon.riskLevelRank(entry.getKey()))
                        .thenComparing(Map.Entry::getKey))
                .map(entry -> new ProjectDashboardWarningListRespVO.WarningDistributionRespVO()
                        .setWarningLevel(entry.getKey())
                        .setCount(entry.getValue()))
                .collect(Collectors.toList());
    }

    private Comparator<ProjectDashboardWarningListRespVO.WarningMaterialRespVO> warningMaterialComparator() {
        return Comparator
                .comparingInt((ProjectDashboardWarningListRespVO.WarningMaterialRespVO item) ->
                        ProjectDashboardCommon.riskLevelRank(item.getWarningLevel()))
                .thenComparing(ProjectDashboardWarningListRespVO.WarningMaterialRespVO::getStockGap,
                        Comparator.reverseOrder())
                .thenComparing(ProjectDashboardWarningListRespVO.WarningMaterialRespVO::getMaterialId,
                        Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private Long countWarningsByLevel(List<ProjectDashboardWarningListRespVO.WarningMaterialRespVO> warningList,
                                      String warningLevel) {
        return warningList.stream()
                .filter(item -> warningLevel.equals(item.getWarningLevel()))
                .count();
    }

}
