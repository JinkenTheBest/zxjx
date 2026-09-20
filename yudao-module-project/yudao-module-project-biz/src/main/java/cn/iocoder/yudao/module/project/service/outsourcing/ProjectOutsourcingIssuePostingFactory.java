package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;

/**
 * Builds frozen valuation facts and stock posting commands for outsourcing issues.
 */
@Component
public class ProjectOutsourcingIssuePostingFactory {

    private static final String BUSINESS_TYPE = "OUTSOURCING_ISSUE";
    private static final BigDecimal MAX_STOCK_MONEY = new BigDecimal("9999999999999999.99");

    public void freezeValuationFacts(List<ProjectOutsourcingIssueItemDO> items,
                                     Map<Long, ProjectMaterialDO> materials) {
        for (ProjectOutsourcingIssueItemDO item : items) {
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            if (!Objects.equals(item.getUnitSnapshot(), material.getUnit())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            BigDecimal unitCost = material.getReferencePrice();
            if (unitCost == null || unitCost.signum() < 0) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            try {
                unitCost = unitCost.setScale(2, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException ex) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            if (unitCost.precision() - unitCost.scale() > 16) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            BigDecimal amount = item.getQuantity().multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(MAX_STOCK_MONEY) > 0) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            item.setInventoryUnitCost(unitCost);
        }
    }

    public ProjectStockBatchPostReqDTO buildPostingBatch(ProjectOutsourcingIssueDO issue,
                                                          List<ProjectOutsourcingIssueItemDO> items,
                                                          boolean reverse) {
        List<ProjectStockMutationDTO> mutations = new ArrayList<>(items.size());
        for (ProjectOutsourcingIssueItemDO item : items) {
            BigDecimal amount = item.getQuantity().multiply(item.getInventoryUnitCost())
                    .setScale(2, RoundingMode.HALF_UP);
            mutations.add(ProjectStockMutationDTO.builder()
                    .materialId(item.getMaterialId()).projectId(issue.getProjectId())
                    .warehouseCode("default")
                    .warehouseName("默认仓库")
                    .direction(reverse ? "IN" : "OUT").quantity(item.getQuantity())
                    .unit(item.getUnitSnapshot()).unitPrice(item.getInventoryUnitCost()).amount(amount)
                    .idempotencyKey(key(issue.getId(), item.getId(), "SRC", reverse))
                    .reverseSourceLedgerId(reverse ? item.getSourceStockLedgerId() : null)
                    .existingScopeRequired(true).build());

        }
        return ProjectStockBatchPostReqDTO.builder()
                .requestId("OSI:" + issue.getId() + (reverse ? ":R" : ":P"))
                .action(reverse ? "REVERSE" : "POST")
                .bizType(BUSINESS_TYPE).bizId(issue.getId()).mutations(mutations).build();
    }

    private String key(Long issueId, Long itemId, String leg, boolean reverse) {
        return "OSI:" + issueId + ":" + itemId + ":" + leg + (reverse ? ":R" : ":P");
    }

}
