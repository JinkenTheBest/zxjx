package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;

/** 物料总量与各真实仓余额的事务内一致性；所有入口先锁物料，再锁余额。 */
@Slf4j
@Service
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class ProjectUnifiedStockService {
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;
    @Resource private ProjectWarehouseService warehouseService;

    public ProjectMaterialDO lockMaterial(Long id) {
        ProjectMaterialDO material = materialMapper.selectByIdForUpdate(id);
        if (material == null) throw exception(MATERIAL_NOT_EXISTS);
        return material;
    }

    /** 实仓余额已经变更，按同一增量更新物料总量并补流水快照。 */
    public void recordScopedChange(ProjectStockLedgerDO ledger) {
        ProjectWarehouseDO warehouse = warehouseService.requireAvailableByCode(
                ProjectSingleWarehouse.normalize(ledger.getWarehouseCode()), "库存记账");
        ledger.setWarehouseCode(warehouse.getCode());
        ledger.setWarehouseName(warehouse.getName());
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

    /** 旧总量调用方也必须给出所选仓库；不得推断归属或摊到其他仓库。 */
    public void recordMaterialChange(ProjectMaterialDO before, ProjectMaterialDO after, ProjectStockLedgerDO ledger) {
        ProjectWarehouseDO warehouse = warehouseService.requireAvailableByCode(
                ProjectSingleWarehouse.normalize(ledger.getWarehouseCode()), "库存记账");
        lockMaterial(after.getId());
        BigDecimal beforeQty = before == null ? BigDecimal.ZERO : decimal(before.getCurrentStock());
        BigDecimal beforeAvailable = before == null ? BigDecimal.ZERO : decimal(before.getAvailableStock());
        BigDecimal afterQty = decimal(after.getCurrentStock());
        BigDecimal afterAvailable = decimal(after.getAvailableStock());
        validate(afterQty, afterAvailable);
        List<ProjectStockBalanceDO> balances = lockedBalances(after.getId());
        verifyTotals(balances, beforeQty, beforeAvailable);
        ProjectStockBalanceDO selected = null;
        for (ProjectStockBalanceDO row : balances) {
            if (warehouse.getCode().equals(row.getWarehouseCode())) selected = row;
        }
        BigDecimal change = afterQty.subtract(beforeQty);
        BigDecimal availableChange = afterAvailable.subtract(beforeAvailable);
        if (selected == null) {
            if (change.signum() < 0 || availableChange.signum() < 0) {
                throw failure("库存记账失败：所选仓库库存不足");
            }
            selected = ProjectStockBalanceDO.builder().materialId(after.getId())
                    .projectId(ProjectSingleWarehouse.PROJECT_ID).warehouseCode(warehouse.getCode())
                    .warehouseName(warehouse.getName()).currentQty(BigDecimal.ZERO)
                    .availableQty(BigDecimal.ZERO).lockedQty(BigDecimal.ZERO)
                    .unit(after.getUnit()).version(0).build();
            balances.add(selected);
        }
        Map<String, Object> snapshot = scopeSnapshot(selected);
        selected.setCurrentQty(decimal(selected.getCurrentQty()).add(change));
        selected.setAvailableQty(decimal(selected.getAvailableQty()).add(availableChange));
        validate(selected.getCurrentQty(), selected.getAvailableQty());
        selected.setLockedQty(selected.getCurrentQty().subtract(selected.getAvailableQty()));
        selected.setWarehouseName(warehouse.getName());
        selected.setVersion((selected.getVersion() == null ? 0 : selected.getVersion()) + 1);
        requireWrite(selected.getId() == null ? balanceMapper.insert(selected) : balanceMapper.updateById(selected));
        verifyTotals(balances, afterQty, afterAvailable);
        snapshot.put("afterQty", selected.getCurrentQty());
        snapshot.put("afterAvailableQty", selected.getAvailableQty());
        ledger.setWarehouseCode(warehouse.getCode());
        ledger.setWarehouseName(warehouse.getName());
        ledger.setQuantityScope("material");
        ledger.setScopeChanges(JsonUtils.toJsonString(java.util.Collections.singletonList(snapshot)));
        fillTotals(ledger, beforeQty, afterQty, beforeAvailable, afterAvailable);
        log.info("库存总量变动同步完成：物料={}，仓库={}，变动数量={}", after.getId(), warehouse.getCode(), change);
    }
    private List<ProjectStockBalanceDO> lockedBalances(Long materialId) {
        // 调用方已先锁物料；避免租户SQL改写将ORDER BY移到FOR UPDATE之后。
        List<ProjectStockBalanceDO> balances = balanceMapper.selectList(new LambdaQueryWrapperX<ProjectStockBalanceDO>()
                .eq(ProjectStockBalanceDO::getMaterialId, materialId).last("FOR UPDATE"));
        for (ProjectStockBalanceDO row : balances) {
            if (!ProjectSingleWarehouse.PROJECT_ID.equals(row.getProjectId())
                    || !ProjectSingleWarehouse.isPhysical(row.getWarehouseCode())
                    || warehouseService.getWarehouseByCode(row.getWarehouseCode()) == null) {
                throw failure("库存核对失败：存在未归属真实仓库的历史余额，请先核对库存归属");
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
            throw failure("库存核对失败：物料总库存与各真实仓余额合计不一致，已取消操作");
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
            throw failure("库存记账失败：所选仓库当前库存或可用库存不足");
    }

    private void requireWrite(int rows) {
        if (rows != 1) throw failure("库存记账失败：库存同步写入数量异常，已取消操作");
    }

    private ServiceException failure(String message) {
        log.warn(message);
        return new ServiceException(BAD_REQUEST.getCode(), message);
    }

    private BigDecimal decimal(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
}
