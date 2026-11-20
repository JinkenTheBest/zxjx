package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationDetailDTO {

    private ProjectOutsourcingReconciliationDO reconciliation;
    private String orderType;
    private List<ProjectOutsourcingReconciliationChargeDO> charges;
    private List<ProjectOutsourcingReconciliationLossDO> losses;
    private List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancelSnapshots;
    private List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receiptSnapshots;
    private List<InputQuantityFact> inputQuantityFacts;
    private List<ProjectOutsourcingVirtualOutflowAllocationDO> lossAllocations;
    private List<ProjectStockLedgerDO> stockLedgers;
    private List<ProjectCostLedgerDO> costLedgers;
    private List<ProjectOperationLogDO> operationLogs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InputQuantityFact {
        private Long orderItemId;
        private BigDecimal netIssuedQuantity;
        private BigDecimal netConsumedQuantity;
        private BigDecimal netUnusedReturnQuantity;
        private BigDecimal netRepairedReturnQuantity;
        private BigDecimal companyLossQuantity;
        private BigDecimal vendorLossQuantity;
    }
}
