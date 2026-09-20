package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Builds receipt posting facts in two phases so cost rows can reference generated allocation IDs.
 */
public interface ProjectOutsourcingReceiptPostingPlanner {

    PreparedPosting prepare(ProjectOutsourcingOrderDO order,
                            List<ProjectOutsourcingReceiptItemDO> receiptItems,
                            List<ProjectOutsourcingOrderItemDO> orderItems,
                            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings);

    List<ProjectOutsourcingOutputCostAllocationDO> buildOutputCostRows(
            PreparedPosting prepared,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> persistedAllocations);

    @Getter
    @Builder
    @AllArgsConstructor
    final class PreparedPosting {

        private final List<ProjectStockMutationDTO> stockMutations;

        private final List<ProjectOutsourcingVirtualOutflowAllocationDO> virtualAllocations;

        private final List<OutputCostSegment> outputCostSegments;

        private final List<ProjectOutsourcingReceiptConsumptionMappingDO> resolvedMappings;

        private final Map<Long, BigDecimal> outputQuantityById;

        private final Map<Long, ProjectOutsourcingAllocationService.ServiceAmounts> serviceAmountsByOutput;

    }

    @Getter
    @AllArgsConstructor
    final class OutputCostSegment {

        private final int allocationIndex;

        private final Long outputReceiptItemId;

        private final BigDecimal quantity;

        private final BigDecimal amount;

    }

}
