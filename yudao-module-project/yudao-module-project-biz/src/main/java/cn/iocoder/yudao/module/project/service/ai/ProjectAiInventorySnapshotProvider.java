package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO.WarningMaterialRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bridges the existing tenant-scoped inventory warning report without introducing new stock rules. */
@Component
public class ProjectAiInventorySnapshotProvider implements ProjectAiSnapshotAnalysisProvider {

    private final ProjectDashboardService dashboardService;
    private final ProjectMaterialMapper materialMapper;

    public ProjectAiInventorySnapshotProvider(ProjectDashboardService dashboardService,
            ProjectMaterialMapper materialMapper) {
        this.dashboardService = dashboardService;
        this.materialMapper = materialMapper;
    }

    @Override
    public String sectionKey() {
        return ProjectAiSnapshotAnalysisRegistry.INVENTORY_WARNING;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
            ProjectAiSnapshotAnalysisRegistry.Context context,
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        // The warning report omits incomplete materials. Read its same source to distinguish missing data.
        List<ProjectMaterialDO> materials = materialMapper.selectListForDashboardWarningList();
        if (materials == null) {
            throw new IllegalStateException("库存物料数据读取失败");
        }
        int incompleteCount = 0;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ProjectMaterialDO material : materials) {
            if (material == null || material.getId() == null || !tenantId.equals(material.getTenantId())) {
                throw new IllegalStateException("库存物料来源或租户范围无效");
            }
            boolean incomplete = material.getSafeStock() == null || material.getAvailableStock() == null;
            if (incomplete) incompleteCount++;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("materialId", material.getId().toString());
            row.put("sourceNo", material.getMaterialCode());
            row.put("itemName", material.getMaterialName());
            row.put("materialCode", material.getMaterialCode());
            row.put("materialName", material.getMaterialName());
            row.put("specModel", material.getSpecModel());
            row.put("unit", material.getUnit());
            row.put("safeStock", material.getSafeStock());
            row.put("currentStock", material.getCurrentStock());
            row.put("availableStock", material.getAvailableStock());
            row.put("metricValue", material.getAvailableStock());
            row.put("dataStatus", incomplete ? "缺少安全库存或可用库存" : "可分析");
            rows.add(row);
        }
        ProjectDashboardWarningListRespVO warnings = dashboardService.getWarningList();
        if (warnings == null || warnings.getWarningList() == null || warnings.getTotalWarningCount() == null
                || warnings.getHighWarningCount() == null || warnings.getMediumWarningCount() == null) {
            throw new IllegalStateException("库存预警报表返回不完整");
        }
        List<Map<String, Object>> findings = new ArrayList<>();
        for (WarningMaterialRespVO warning : warnings.getWarningList()) {
            findings.add(toFinding(warning));
        }
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("visibleMaterialCount", materials.size());
        metrics.put("analyzableMaterialCount", materials.size() - incompleteCount);
        metrics.put("incompleteMaterialCount", incompleteCount);
        metrics.put("totalWarningCount", warnings.getTotalWarningCount());
        metrics.put("highWarningCount", warnings.getHighWarningCount());
        metrics.put("mediumWarningCount", warnings.getMediumWarningCount());
        String summary = materials.isEmpty() ? "当前租户暂无可分析的物料库存数据。"
                : "按库存预警报表口径分析，共发现 " + warnings.getTotalWarningCount()
                + " 种预警物料，其中高风险 " + warnings.getHighWarningCount()
                + " 种、中风险 " + warnings.getMediumWarningCount() + " 种。";
        if (incompleteCount > 0) {
            summary += "另有 " + incompleteCount + " 种物料缺少安全库存或可用库存，无法判断预警。";
        }
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("status", materials.isEmpty() || incompleteCount > 0 ? "partial" : "success");
        report.put("summary", summary);
        report.put("metrics", metrics);
        report.put("findings", findings);
        report.put("appliedRules", Collections.emptyList());
        return new ProjectAiSnapshotAnalysisRegistry.SectionResult(
                Collections.singletonMap("reports", Collections.singletonMap("warning_list", report)),
                Collections.singletonMap("reports", Collections.singletonMap("warning_list",
                        Collections.singletonMap("rows", rows))));
    }

    private Map<String, Object> toFinding(WarningMaterialRespVO warning) {
        if (warning == null || warning.getMaterialId() == null) {
            throw new IllegalStateException("库存预警缺少物料来源");
        }
        String description;
        if ("available_stock_below_safe_stock".equals(warning.getWarningReason())) {
            description = "可用库存低于安全库存，请关注补货需求。";
        } else if ("available_stock_near_safe_stock".equals(warning.getWarningReason())) {
            description = "可用库存已接近安全库存，处于现有预警范围内。";
        } else {
            throw new IllegalStateException("库存预警原因无法识别");
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("物料编号", warning.getMaterialId().toString());
        evidence.put("可用库存", warning.getAvailableStock());
        evidence.put("安全库存", warning.getSafeStock());
        evidence.put("库存缺口", warning.getStockGap());
        evidence.put("单位", warning.getUnit());
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("type", warning.getWarningReason());
        finding.put("materialId", warning.getMaterialId().toString());
        finding.put("riskLevel", warning.getWarningLevel());
        String name = warning.getMaterialName();
        if (name == null || name.trim().isEmpty()) name = warning.getMaterialCode();
        if (name == null || name.trim().isEmpty()) name = "物料 " + warning.getMaterialId();
        finding.put("title", name + "库存预警");
        finding.put("description", description);
        finding.put("evidence", evidence);
        return finding;
    }
}
