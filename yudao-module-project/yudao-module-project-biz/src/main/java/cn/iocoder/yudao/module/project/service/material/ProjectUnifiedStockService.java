package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;

/** 物料总量与唯一实仓余额的事务内一致性；所有入口先锁物料，再锁余额。 */
@Service
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class ProjectUnifiedStockService {
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;

    public ProjectMaterialDO lockMaterial(Long id) {
        ProjectMaterialDO material = materialMapper.selectByIdForUpdate(id);
        if (material == null) throw exception(MATERIAL_NOT_EXISTS);
        return material;
    }

    /** 实仓余额已经变更，按同一增量更新物料总量并补流水快照。 */
    public void recordScopedChange(ProjectStockLedgerDO ledger) {
        ProjectSingleWarehouse.normalize(ledger.getWarehouseCode());
        ledger.setWarehouseCode(ProjectSingleWarehouse.CODE);
        ledger.setWarehouseName(ProjectSingleWarehouse.NAME);
        ProjectMaterialDO material = lockMaterial(ledger.getMaterialId());
        BigDecimal before = decimal(material.getCurrentStock());
        BigDecimal available = decimal(material.getAvailableStock());
        BigDecimal after = before.add(ledger.getChangeQty());
        BigDecimal availableChange = ledger.getAfterAvailableQty().subtract(ledger.getBeforeAvailableQty());
        BigDecimal afterAvailable = available.add(availableChange);
        validate(after, afterAvailable);
        verifyTotals(lockedBalances(material.getId()), after, afterAvailable);
        ProjectMaterialDO update = ProjectMaterialDO.builder().id(material.getId())
                .currentStock(after).availableStock(afterAvailable).build();
        requireWrite(materialMapper.updateById(update));
        ledger.setQuantityScope("warehouse");
        fillTotals(ledger, before, after, available, afterAvailable);
    }

    /** 档案调整与领料都记入唯一默认仓库，保留业务来源和前后快照。 */
    public void recordMaterialChange(ProjectMaterialDO before, ProjectMaterialDO after, ProjectStockLedgerDO ledger) {
        BigDecimal beforeQty = before == null ? BigDecimal.ZERO : decimal(before.getCurrentStock());
        BigDecimal beforeAvailable = before == null ? BigDecimal.ZERO : decimal(before.getAvailableStock());
        BigDecimal afterQty = decimal(after.getCurrentStock());
        BigDecimal afterAvailable = decimal(after.getAvailableStock());
        validate(afterQty, afterAvailable);
        ProjectStockBalanceDO common = balanceMapper.selectByScopeForUpdate(after.getId(), ProjectSingleWarehouse.PROJECT_ID, ProjectSingleWarehouse.CODE);
        if (common == null) {
            common = ProjectStockBalanceDO.builder().materialId(after.getId()).projectId(ProjectSingleWarehouse.PROJECT_ID)
                    .warehouseCode(ProjectSingleWarehouse.CODE).warehouseName(ProjectSingleWarehouse.NAME)
                    .currentQty(BigDecimal.ZERO).availableQty(BigDecimal.ZERO).lockedQty(BigDecimal.ZERO)
                    .unit(after.getUnit()).version(1).build();
            requireWrite(balanceMapper.insert(common));
        }
        List<ProjectStockBalanceDO> balances = lockedBalances(after.getId());
        verifyTotals(balances, beforeQty, beforeAvailable);
        Long commonId = common.getId();
        balances.sort(Comparator.comparing((ProjectStockBalanceDO row) -> !row.getId().equals(commonId))
                .thenComparing(ProjectStockBalanceDO::getId));
        Map<Long, Map<String, Object>> snapshots = new LinkedHashMap<>();
        for (ProjectStockBalanceDO row : balances) snapshots.put(row.getId(), scopeSnapshot(row));
        BigDecimal availableChange = afterAvailable.subtract(beforeAvailable);
        BigDecimal unavailableChange = afterQty.subtract(afterAvailable).subtract(beforeQty.subtract(beforeAvailable));
        adjustBucket(balances, availableChange, true);
        adjustBucket(balances, unavailableChange, false);
        List<Map<String, Object>> changes = new ArrayList<>();
        for (ProjectStockBalanceDO row : balances) {
            Map<String, Object> snapshot = snapshots.get(row.getId());
            if (((BigDecimal) snapshot.get("beforeQty")).compareTo(row.getCurrentQty()) == 0
                    && ((BigDecimal) snapshot.get("beforeAvailableQty")).compareTo(row.getAvailableQty()) == 0) continue;
            row.setLockedQty(row.getCurrentQty().subtract(row.getAvailableQty()));
            row.setVersion((row.getVersion() == null ? 0 : row.getVersion()) + 1);
            requireWrite(balanceMapper.updateById(row));
            snapshot.put("afterQty", row.getCurrentQty());
            snapshot.put("afterAvailableQty", row.getAvailableQty());
            changes.add(snapshot);
        }
        verifyTotals(balances, afterQty, afterAvailable);
        ledger.setWarehouseCode(ProjectSingleWarehouse.CODE);
        ledger.setWarehouseName(ProjectSingleWarehouse.NAME);
        ledger.setQuantityScope("material");
        ledger.setScopeChanges(JsonUtils.toJsonString(changes));
        fillTotals(ledger, beforeQty, afterQty, beforeAvailable, afterAvailable);
    }

    private void adjustBucket(List<ProjectStockBalanceDO> balances, BigDecimal change, boolean available) {
        if (change.signum() >= 0) {
            ProjectStockBalanceDO common = balances.get(0);
            common.setCurrentQty(decimal(common.getCurrentQty()).add(change));
            if (available) common.setAvailableQty(decimal(common.getAvailableQty()).add(change));
            return;
        }
        BigDecimal remaining = change.negate();
        for (ProjectStockBalanceDO row : balances) {

            BigDecimal current = decimal(row.getCurrentQty());
            BigDecimal free = decimal(row.getAvailableQty());
            BigDecimal amount = remaining.min(available ? free : current.subtract(free));
            row.setCurrentQty(current.subtract(amount));
            if (available) row.setAvailableQty(free.subtract(amount));
            remaining = remaining.subtract(amount);
            if (remaining.signum() == 0) return;
        }
        throw exception(MATERIAL_STOCK_NOT_ENOUGH);
    }

    private List<ProjectStockBalanceDO> lockedBalances(Long materialId) {
        // 调用方已先锁物料；避免租户SQL改写将ORDER BY移到FOR UPDATE之后。
        List<ProjectStockBalanceDO> balances = balanceMapper.selectList(new LambdaQueryWrapperX<ProjectStockBalanceDO>()
                .eq(ProjectStockBalanceDO::getMaterialId, materialId).last("FOR UPDATE"));
        for (ProjectStockBalanceDO row : balances) {
            if (!ProjectSingleWarehouse.PROJECT_ID.equals(row.getProjectId())
                    || !ProjectSingleWarehouse.CODE.equals(row.getWarehouseCode())) {
                throw new IllegalStateException("存在未归并的库存余额，已取消操作，请先完成默认仓库归并");
            }
        }
        balances.sort(Comparator.comparing(ProjectStockBalanceDO::getId));
        return balances;
    }

    private void verifyTotals(List<ProjectStockBalanceDO> balances, BigDecimal current, BigDecimal available) {
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal free = BigDecimal.ZERO;
        for (ProjectStockBalanceDO row : balances) {
            validate(decimal(row.getCurrentQty()), decimal(row.getAvailableQty()));
            sum = sum.add(decimal(row.getCurrentQty()));
            free = free.add(decimal(row.getAvailableQty()));
        }
        if (sum.compareTo(current) != 0 || free.compareTo(available) != 0)
            throw new IllegalStateException("物料总库存与默认仓库余额不一致，已取消操作，请先核对库存");
    }

    private Map<String, Object> scopeSnapshot(ProjectStockBalanceDO row) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("projectId", String.valueOf(row.getProjectId()));
        value.put("warehouseCode", row.getWarehouseCode());
        value.put("beforeQty", decimal(row.getCurrentQty()));
        value.put("beforeAvailableQty", decimal(row.getAvailableQty()));
        return value;
    }

    private void fillTotals(ProjectStockLedgerDO ledger, BigDecimal before, BigDecimal after,
                            BigDecimal beforeAvailable, BigDecimal afterAvailable) {
        ledger.setTotalBeforeQty(before);
        ledger.setTotalAfterQty(after);
        ledger.setTotalBeforeAvailableQty(beforeAvailable);
        ledger.setTotalAfterAvailableQty(afterAvailable);
    }

    private void validate(BigDecimal current, BigDecimal available) {
        if (current.signum() < 0 || available.signum() < 0 || available.compareTo(current) > 0)
            throw exception(MATERIAL_STOCK_NOT_ENOUGH);
    }

    private void requireWrite(int rows) {
        if (rows != 1) throw new IllegalStateException("库存同步写入失败，已取消操作");
    }

    private BigDecimal decimal(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
}
