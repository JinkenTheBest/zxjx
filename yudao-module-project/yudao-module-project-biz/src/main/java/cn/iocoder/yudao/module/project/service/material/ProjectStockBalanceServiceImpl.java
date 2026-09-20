package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.ai.ProjectInventoryWarningEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;

@Service
@Validated
public class ProjectStockBalanceServiceImpl implements ProjectStockBalanceService {

    @Resource private ProjectUnifiedStockService unifiedStockService;

    private static final String DIRECTION_IN = "in";
    private static final String DIRECTION_OUT = "out";

    @Resource
    private ProjectStockBalanceMapper projectStockBalanceMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void increaseStock(ProjectStockAdjustReqDTO reqDTO) {
        validatePositiveQty(reqDTO.getQty());
        unifiedStockService.lockMaterial(reqDTO.getMaterialId());
        String warehouseCode = normalizeWarehouseCode(reqDTO.getWarehouseCode());
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectByScopeForUpdate(reqDTO.getMaterialId(),
                ProjectSingleWarehouse.PROJECT_ID, warehouseCode);
        if (isIdempotent(reqDTO)) {
            return;
        }
        Long reverseSourceId = resolveReverseSourceId(reqDTO);
        BigDecimal qty = reqDTO.getQty();
        if (balance == null) {
            ProjectStockBalanceDO newBalance = ProjectStockBalanceDO.builder()
                    .materialId(reqDTO.getMaterialId())
                    .projectId(ProjectSingleWarehouse.PROJECT_ID)
                    .warehouseCode(warehouseCode)
                    .warehouseName(ProjectSingleWarehouse.NAME)
                    .currentQty(qty)
                    .availableQty(qty)
                    .lockedQty(BigDecimal.ZERO)
                    .unit(reqDTO.getUnit())
                    .version(1)
                    .build();
            requireSingleRow(projectStockBalanceMapper.insert(newBalance), "stock balance insert");
            insertLedger(reqDTO, DIRECTION_IN, qty, BigDecimal.ZERO, qty, BigDecimal.ZERO, qty, warehouseCode, reverseSourceId);
            return;
        }
        BigDecimal beforeQty = defaultDecimal(balance.getCurrentQty());
        BigDecimal beforeAvailable = defaultDecimal(balance.getAvailableQty());
        BigDecimal afterQty = beforeQty.add(qty);
        balance.setCurrentQty(afterQty);
        balance.setAvailableQty(defaultDecimal(balance.getAvailableQty()).add(qty));
        balance.setVersion(nextVersion(balance.getVersion()));
        requireSingleRow(projectStockBalanceMapper.updateById(balance), "stock balance update");
        insertLedger(reqDTO, DIRECTION_IN, qty, beforeQty, afterQty, beforeAvailable, balance.getAvailableQty(), warehouseCode, reverseSourceId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void decreaseStock(ProjectStockAdjustReqDTO reqDTO) {
        validatePositiveQty(reqDTO.getQty());
        unifiedStockService.lockMaterial(reqDTO.getMaterialId());
        String warehouseCode = normalizeWarehouseCode(reqDTO.getWarehouseCode());
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectByScopeForUpdate(reqDTO.getMaterialId(),
                ProjectSingleWarehouse.PROJECT_ID, warehouseCode);
        if (isIdempotent(reqDTO)) {
            return;
        }
        Long reverseSourceId = resolveReverseSourceId(reqDTO);
        BigDecimal qty = reqDTO.getQty();
        if (balance == null || defaultDecimal(balance.getCurrentQty()).compareTo(qty) < 0
                || defaultDecimal(balance.getAvailableQty()).compareTo(qty) < 0) {
            throw exception(MATERIAL_STOCK_NOT_ENOUGH);
        }
        BigDecimal beforeQty = defaultDecimal(balance.getCurrentQty());
        BigDecimal beforeAvailable = defaultDecimal(balance.getAvailableQty());
        BigDecimal afterQty = beforeQty.subtract(qty);
        balance.setCurrentQty(afterQty);
        balance.setAvailableQty(defaultDecimal(balance.getAvailableQty()).subtract(qty));
        balance.setVersion(nextVersion(balance.getVersion()));
        requireSingleRow(projectStockBalanceMapper.updateById(balance), "stock balance update");
        insertLedger(reqDTO, DIRECTION_OUT, qty.negate(), beforeQty, afterQty, beforeAvailable, balance.getAvailableQty(), warehouseCode, reverseSourceId);
        applicationEventPublisher.publishEvent(new ProjectInventoryWarningEvent(reqDTO.getMaterialId()));
    }

    private boolean isIdempotent(ProjectStockAdjustReqDTO reqDTO) {
        String idempotencyKey = buildIdempotencyKey(reqDTO);
        if (StrUtil.isBlank(idempotencyKey)) {
            return false;
        }
        return projectStockLedgerMapper.selectByIdempotencyKey(idempotencyKey) != null;
    }

    private void insertLedger(ProjectStockAdjustReqDTO reqDTO, String direction, BigDecimal changeQty,
            BigDecimal beforeQty, BigDecimal afterQty, BigDecimal beforeAvailable, BigDecimal afterAvailable,
            String warehouseCode, Long reverseSourceId) {
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .materialId(reqDTO.getMaterialId())
                .projectId(reqDTO.getProjectId())
                .bizType(reqDTO.getBizType())
                .bizNo(reqDTO.getBizNo())
                .bizId(reqDTO.getBizId())
                .bizItemId(reqDTO.getBizItemId())
                .direction(direction)
                .warehouseCode(warehouseCode)
                .warehouseName(ProjectSingleWarehouse.NAME)
                .changeQty(changeQty)
                .beforeQty(beforeQty)
                .afterQty(afterQty)
                .beforeAvailableQty(beforeAvailable).afterAvailableQty(afterAvailable)
                .unitPrice(defaultDecimal(reqDTO.getUnitPrice()))
                .amount(defaultDecimal(reqDTO.getAmount()))
                .idempotencyKey(buildIdempotencyKey(reqDTO))
                .reverseFlag(Boolean.TRUE.equals(reqDTO.getReverseFlag()))
                .reverseSourceId(reverseSourceId)
                .build();
        unifiedStockService.recordScopedChange(ledger);
        ProjectStockLedgerAudit.fillOperator(ledger);
        ledger.setCreateTime(LocalDateTime.now());
        requireSingleRow(projectStockLedgerMapper.insert(ledger), "stock ledger insert");
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException(operation + " affected " + affectedRows + " rows; expected exactly 1");
        }
    }

    private String buildIdempotencyKey(ProjectStockAdjustReqDTO reqDTO) {
        if (StrUtil.isNotBlank(reqDTO.getIdempotencyKey())) {
            return reqDTO.getIdempotencyKey();
        }
        if (StrUtil.isBlank(reqDTO.getBizType()) || reqDTO.getBizId() == null || reqDTO.getBizItemId() == null) {
            return null;
        }
        return reqDTO.getBizType() + ":" + reqDTO.getBizId() + ":" + reqDTO.getBizItemId();
    }

    private Long resolveReverseSourceId(ProjectStockAdjustReqDTO reqDTO) {
        if (!Boolean.TRUE.equals(reqDTO.getReverseFlag())) {
            return null;
        }
        String sourceKey = reqDTO.getReverseSourceIdempotencyKey();
        ProjectStockLedgerDO source = StrUtil.isBlank(sourceKey)
                ? null : projectStockLedgerMapper.selectByIdempotencyKey(sourceKey);
        if (source == null || source.getId() == null) {
            throw new IllegalStateException("reverse source stock ledger not found: " + sourceKey);
        }
        ProjectSingleWarehouse.normalize(source.getWarehouseCode());
        return source.getId();
    }

    private void validatePositiveQty(BigDecimal qty) {
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("qty must be greater than zero");
        }
    }

    private String normalizeWarehouseCode(String warehouseCode) {
        return ProjectSingleWarehouse.normalize(warehouseCode);
    }

    private Integer nextVersion(Integer version) {
        return (version == null ? 0 : version) + 1;
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
