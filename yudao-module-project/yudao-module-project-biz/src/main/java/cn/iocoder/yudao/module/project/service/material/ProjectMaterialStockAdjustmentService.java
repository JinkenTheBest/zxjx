package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** 档案期初及直接调整的库存事实，必须随档案写入同一事务提交。 */
@Service
public class ProjectMaterialStockAdjustmentService {

    @Resource private ProjectUnifiedStockService unifiedStockService;
    @Resource private ProjectStockLedgerMapper ledgerMapper;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void record(ProjectMaterialDO before, ProjectMaterialDO after) {
        BigDecimal beforeQty = before == null ? BigDecimal.ZERO : decimal(before.getCurrentStock());
        BigDecimal beforeAvailable = before == null ? BigDecimal.ZERO : decimal(before.getAvailableStock());
        BigDecimal afterQty = decimal(after.getCurrentStock());
        BigDecimal afterAvailable = decimal(after.getAvailableStock());
        if (beforeQty.compareTo(afterQty) == 0 && beforeAvailable.compareTo(afterAvailable) == 0) return;
        BigDecimal change = afterQty.subtract(beforeQty);
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .materialId(after.getId())
                .bizType(before == null ? "MATERIAL_INITIAL" : "MATERIAL_ADJUSTMENT")
                .bizId(after.getId())
                .bizNo(after.getMaterialCode())
                .direction(change.signum() < 0 ? "out" : change.signum() > 0 ? "in" : "adjust")
                .beforeQty(beforeQty).afterQty(afterQty).changeQty(change)
                .beforeAvailableQty(beforeAvailable).afterAvailableQty(afterAvailable)
                .idempotencyKey("material_adjustment:" + UUID.randomUUID())
                .reverseFlag(false)
                .build();
        unifiedStockService.recordMaterialChange(before, after, ledger);
        ProjectStockLedgerAudit.fillOperator(ledger);
        ledger.setCreateTime(LocalDateTime.now());
        if (ledgerMapper.insert(ledger) != 1) {
            throw new IllegalStateException("库存调整流水写入失败，已取消操作");
        }
    }

    private BigDecimal decimal(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
}
