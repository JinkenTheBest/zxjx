package cn.iocoder.yudao.module.project.service.cost;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseCostService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 按真实来源分组批查，保留关联单据的数据权限、租户与逻辑删除过滤。 */
@Component
public class ProjectCostSourceNameQuery {

    @Resource private ProjectCostApplyMapper costApplyMapper;
    @Resource private ProjectMaterialRequisitionMapper requisitionMapper;
    @Resource private ProjectReworkRecordMapper reworkMapper;
    @Resource private ProjectWorkReportMapper workReportMapper;
    @Resource private ProjectOutsourcingReconciliationMapper reconciliationMapper;

    @Resource private ProjectPurchaseInboundMapper purchaseInboundMapper;

    public void fill(List<ProjectCostLedgerRespVO> responses) {
        for (SourceType type : SourceType.values()) {
            List<ProjectCostLedgerRespVO> group = responses.stream()
                    .filter(row -> row.getSourceId() != null && type.matches(row.getSourceType()))
                    .collect(Collectors.toList());
            if (group.isEmpty()) continue;
            List<Long> ids = group.stream().map(ProjectCostLedgerRespVO::getSourceId)
                    .distinct().collect(Collectors.toList());
            Map<Long, SourceName> names = query(type, ids);
            for (ProjectCostLedgerRespVO response : group) {
                SourceName name = names.get(response.getSourceId());
                if (name != null) {
                    response.setSourceNo(name.no);
                    response.setSourceDescription(name.description);
                }
            }
        }
    }

    private Map<Long, SourceName> query(SourceType type, List<Long> ids) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Map<Long, SourceName> names = new HashMap<>();
        switch (type) {
            case PURCHASE_INBOUND:
                purchaseInboundMapper.selectList(new LambdaQueryWrapperX<ProjectPurchaseInboundDO>()
                        .select(ProjectPurchaseInboundDO::getId, ProjectPurchaseInboundDO::getInboundNo,
                                ProjectPurchaseInboundDO::getPlanNo)
                        .eq(ProjectPurchaseInboundDO::getTenantId, tenantId).in(ProjectPurchaseInboundDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(row.getInboundNo(), row.getPlanNo())));
                break;
            case COST_APPLY:
                costApplyMapper.selectList(new LambdaQueryWrapperX<ProjectCostApplyDO>()
                        .select(ProjectCostApplyDO::getId, ProjectCostApplyDO::getApplyNo, ProjectCostApplyDO::getDescription)
                        .eq(ProjectCostApplyDO::getTenantId, tenantId).in(ProjectCostApplyDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(row.getApplyNo(), row.getDescription())));
                break;
            case MATERIAL_REQUISITION:
                requisitionMapper.selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                        .select(ProjectMaterialRequisitionDO::getId, ProjectMaterialRequisitionDO::getRequisitionNo,
                                ProjectMaterialRequisitionDO::getReason)
                        .eq(ProjectMaterialRequisitionDO::getTenantId, tenantId).in(ProjectMaterialRequisitionDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(row.getRequisitionNo(), row.getReason())));
                break;
            case REWORK_RECORD:
                reworkMapper.selectList(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                        .select(ProjectReworkRecordDO::getId, ProjectReworkRecordDO::getReworkNo, ProjectReworkRecordDO::getReason)
                        .eq(ProjectReworkRecordDO::getTenantId, tenantId).in(ProjectReworkRecordDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(row.getReworkNo(), row.getReason())));
                break;
            case WORK_REPORT:
                workReportMapper.selectList(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                        .select(ProjectWorkReportDO::getId, ProjectWorkReportDO::getReportContent, ProjectWorkReportDO::getReportDate)
                        .eq(ProjectWorkReportDO::getTenantId, tenantId).in(ProjectWorkReportDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(null, reportDescription(row))));
                break;
            case OUTSOURCING_RECONCILIATION:
                reconciliationMapper.selectList(new LambdaQueryWrapperX<ProjectOutsourcingReconciliationDO>()
                        .select(ProjectOutsourcingReconciliationDO::getId, ProjectOutsourcingReconciliationDO::getReconciliationNo,
                                ProjectOutsourcingReconciliationDO::getRemark)
                        .eq(ProjectOutsourcingReconciliationDO::getTenantId, tenantId)
                        .in(ProjectOutsourcingReconciliationDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new SourceName(row.getReconciliationNo(), row.getRemark())));
                break;
            default:
                throw new IllegalArgumentException("Unsupported cost source: " + type);
        }
        return names;
    }

    private String reportDescription(ProjectWorkReportDO report) {
        if (StrUtil.isNotBlank(report.getReportContent())) return report.getReportContent();
        return report.getReportDate() == null ? null : report.getReportDate() + " 报工";
    }

    @AllArgsConstructor
    private static class SourceName {
        private final String no;
        private final String description;
    }

    @AllArgsConstructor
    private enum SourceType {
        PURCHASE_INBOUND(ProjectBizTypeConstants.PURCHASE_INBOUND),
        COST_APPLY(ProjectBizTypeConstants.COST_APPLY),
        MATERIAL_REQUISITION(ProjectBizTypeConstants.MATERIAL_REQUISITION),
        REWORK_RECORD(ProjectBizTypeConstants.REWORK_RECORD),
        WORK_REPORT("work_report"),
        OUTSOURCING_RECONCILIATION("outsourcing_reconciliation");

        private final String value;

        boolean matches(String sourceType) {
            return value.equals(sourceType) || (this == PURCHASE_INBOUND && ProjectPurchaseCostService.REVERSE_SOURCE.equals(sourceType)) || (this == OUTSOURCING_RECONCILIATION
                    && "outsourcing_reconciliation_reverse".equals(sourceType));
        }
    }
}
