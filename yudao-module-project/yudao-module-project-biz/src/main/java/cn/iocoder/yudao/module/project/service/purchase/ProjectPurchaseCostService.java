package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

/** 由已锁定的采购入库单驱动，与库存变化共用事务。 */
@Service
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class ProjectPurchaseCostService {
    public static final String REVERSE_SOURCE = "project_purchase_inbound_reverse";
    public static final String COST_TYPE = "purchase";
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectStatsService statsService;

    public void post(ProjectPurchaseInboundDO doc, List<ProjectPurchaseInboundItemDO> items) {
        BigDecimal amount = BigDecimal.ZERO.setScale(2);
        for (ProjectPurchaseInboundItemDO item : items) {
            amount = amount.add(item.getQty().multiply(item.getUnitPrice()).setScale(2, RoundingMode.HALF_UP));
        }
        if (doc.getProjectId() == null || amount.signum() < 0 || amount.precision() - amount.scale() > 16) {
            throw new IllegalStateException("采购项目或成本金额无效，已取消入库");
        }
        ProjectCostLedgerDO existing = ledgerMapper.selectBySource(PURCHASE_INBOUND, doc.getId());
        if (existing != null) {
            if (!Objects.equals(existing.getProjectId(), doc.getProjectId())
                    || existing.getAmount() == null || existing.getAmount().compareTo(amount) != 0
                    || !COST_TYPE.equals(existing.getCostType()) || Boolean.TRUE.equals(existing.getReverseFlag())) {
                throw new IllegalStateException("采购成本记录与入库内容不一致，已取消操作");
            }
        } else {
            insert(ProjectCostLedgerDO.builder().projectId(doc.getProjectId()).sourceType(PURCHASE_INBOUND)
                    .sourceId(doc.getId()).costType(COST_TYPE).amount(amount).occurDate(doc.getInboundDate())
                    .remark("采购入库：" + doc.getInboundNo()).idempotencyKey(PURCHASE_INBOUND + ":" + doc.getId())
                    .reverseFlag(false).build());
        }
        statsService.recalculateProjectCost(doc.getProjectId());
    }

    public void reverse(ProjectPurchaseInboundDO doc) {
        ProjectCostLedgerDO source = ledgerMapper.selectBySource(PURCHASE_INBOUND, doc.getId());
        if (source == null) throw new IllegalStateException("采购原成本记录不存在，请核对历史入库成本后再冲销");
        if (!Objects.equals(source.getProjectId(), doc.getProjectId()) || source.getAmount() == null
                || !COST_TYPE.equals(source.getCostType()) || Boolean.TRUE.equals(source.getReverseFlag())) {
            throw new IllegalStateException("采购原成本记录无效，已取消冲销");
        }
        ProjectCostLedgerDO existing = ledgerMapper.selectByReverseSourceIdForUpdate(source.getId());
        if (existing == null) {
            insert(ProjectCostLedgerDO.builder().projectId(doc.getProjectId()).sourceType(REVERSE_SOURCE)
                    .sourceId(doc.getId()).costType(COST_TYPE).amount(source.getAmount().negate())
                    .occurDate(LocalDate.now()).remark("采购入库冲销：" + doc.getInboundNo())
                    .idempotencyKey(REVERSE_SOURCE + ":" + doc.getId()).reverseFlag(true)
                    .reverseSourceId(source.getId()).build());
        } else if (!REVERSE_SOURCE.equals(existing.getSourceType())
                || !Objects.equals(existing.getSourceId(), doc.getId())
                || !Objects.equals(existing.getProjectId(), doc.getProjectId())
                || existing.getAmount() == null || existing.getAmount().compareTo(source.getAmount().negate()) != 0) {
            throw new IllegalStateException("采购成本冲销记录冲突，已取消操作");
        }
        statsService.recalculateProjectCost(doc.getProjectId());
    }

    private void insert(ProjectCostLedgerDO ledger) {
        if (ledgerMapper.insert(ledger) != 1 || ledger.getId() == null) {
            throw new IllegalStateException("采购成本写入失败，库存与入库操作已取消");
        }
    }
}
