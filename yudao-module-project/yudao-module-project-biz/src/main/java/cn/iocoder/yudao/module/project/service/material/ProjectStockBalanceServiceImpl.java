package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.ai.ProjectInventoryWarningEvent;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.STOCK_LEDGER_IDEMPOTENCY_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PRODUCT_OUTBOUND;

@Slf4j
@Service
@Validated
public class ProjectStockBalanceServiceImpl implements ProjectStockBalanceService {

    @Resource private ProjectUnifiedStockService unifiedStockService;
    @Resource private ProjectWarehouseService warehouseService;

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
        // 零数量仅属于首次库存确认，仍写入余额和流水事实；其他入库及反向操作保持正数量规则。
        if ("STOCK_INITIALIZATION".equals(reqDTO.getBizType()) && !Boolean.TRUE.equals(reqDTO.getReverseFlag())) {
            if (reqDTO.getQty() == null || reqDTO.getQty().signum() < 0)
                throw failure("库存初始化记账失败：数量不能为空且不能小于零");
        } else {
            validatePositiveQty(reqDTO.getQty());
        }
        String warehouseCode = resolveWarehouse(reqDTO);
        unifiedStockService.lockMaterial(reqDTO.getMaterialId());
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectByScopeForUpdate(reqDTO.getMaterialId(),
                ProjectSingleWarehouse.PROJECT_ID, warehouseCode);
        if (isIdempotent(reqDTO, DIRECTION_IN)) {
            return;
        }
        Long reverseSourceId = resolveReverseSourceId(reqDTO, DIRECTION_IN);
        BigDecimal qty = reqDTO.getQty();
        if (balance == null) {
            ProjectStockBalanceDO newBalance = ProjectStockBalanceDO.builder()
                    .materialId(reqDTO.getMaterialId())
                    .projectId(ProjectSingleWarehouse.PROJECT_ID)
                    .warehouseCode(warehouseCode)
                    .warehouseName(reqDTO.getWarehouseName())
                    .currentQty(qty)
                    .availableQty(qty)
                    .lockedQty(BigDecimal.ZERO)
                    .unit(reqDTO.getUnit())
                    .version(1)
                    .build();
            requireSingleRow(projectStockBalanceMapper.insert(newBalance), "余额新增");
            insertLedger(reqDTO, DIRECTION_IN, qty, BigDecimal.ZERO, qty, BigDecimal.ZERO, qty, warehouseCode, reverseSourceId);
            return;
        }
        BigDecimal beforeQty = defaultDecimal(balance.getCurrentQty());
        BigDecimal beforeAvailable = defaultDecimal(balance.getAvailableQty());
        BigDecimal afterQty = beforeQty.add(qty);
        balance.setCurrentQty(afterQty);
        balance.setAvailableQty(defaultDecimal(balance.getAvailableQty()).add(qty));
        balance.setVersion(nextVersion(balance.getVersion()));
        requireSingleRow(projectStockBalanceMapper.updateById(balance), "余额更新");
        insertLedger(reqDTO, DIRECTION_IN, qty, beforeQty, afterQty, beforeAvailable, balance.getAvailableQty(), warehouseCode, reverseSourceId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void decreaseStock(ProjectStockAdjustReqDTO reqDTO) {
        validatePositiveQty(reqDTO.getQty());
        String warehouseCode = resolveWarehouse(reqDTO);
        unifiedStockService.lockMaterial(reqDTO.getMaterialId());
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectByScopeForUpdate(reqDTO.getMaterialId(),
                ProjectSingleWarehouse.PROJECT_ID, warehouseCode);
        if (isIdempotent(reqDTO, DIRECTION_OUT)) {
            return;
        }
        Long reverseSourceId = resolveReverseSourceId(reqDTO, DIRECTION_OUT);
        BigDecimal qty = reqDTO.getQty();
        if (balance == null || defaultDecimal(balance.getCurrentQty()).compareTo(qty) < 0
                || defaultDecimal(balance.getAvailableQty()).compareTo(qty) < 0) {
            log.warn("库存记账失败：所选仓库库存不足，物料={}，仓库={}", reqDTO.getMaterialId(), warehouseCode);
            throw new ServiceException(MATERIAL_STOCK_NOT_ENOUGH.getCode(), "库存记账失败：所选仓库库存不足");
        }
        BigDecimal beforeQty = defaultDecimal(balance.getCurrentQty());
        BigDecimal beforeAvailable = defaultDecimal(balance.getAvailableQty());
        BigDecimal afterQty = beforeQty.subtract(qty);
        balance.setCurrentQty(afterQty);
        balance.setAvailableQty(defaultDecimal(balance.getAvailableQty()).subtract(qty));
        balance.setVersion(nextVersion(balance.getVersion()));
        requireSingleRow(projectStockBalanceMapper.updateById(balance), "余额更新");
        insertLedger(reqDTO, DIRECTION_OUT, qty.negate(), beforeQty, afterQty, beforeAvailable, balance.getAvailableQty(), warehouseCode, reverseSourceId);
        applicationEventPublisher.publishEvent(new ProjectInventoryWarningEvent(reqDTO.getMaterialId()));
    }

    private boolean isIdempotent(ProjectStockAdjustReqDTO reqDTO, String direction) {
        String idempotencyKey = buildIdempotencyKey(reqDTO);
        if (StrUtil.isBlank(idempotencyKey)) {
            return false;
        }
        ProjectStockLedgerDO existing = selectPostingFact(reqDTO, idempotencyKey);
        if (existing == null) return false;
        BigDecimal change = DIRECTION_OUT.equals(direction) ? reqDTO.getQty().negate() : reqDTO.getQty();
        if (!Objects.equals(existing.getMaterialId(), reqDTO.getMaterialId())
                || !Objects.equals(existing.getWarehouseCode(), reqDTO.getWarehouseCode())
                || !Objects.equals(existing.getProjectId(), reqDTO.getProjectId())
                || !Objects.equals(existing.getDirection(), direction)
                || !Objects.equals(existing.getBizType(), reqDTO.getBizType())
                || !Objects.equals(existing.getBizId(), reqDTO.getBizId())
                || !Objects.equals(existing.getBizItemId(), reqDTO.getBizItemId())
                || !decimalEquals(existing.getChangeQty(), change)
                || !nullableDecimalEquals(existing.getUnitPrice(), postingPrice(reqDTO))
                || !nullableDecimalEquals(existing.getAmount(), postingAmount(reqDTO))
                || !nullableDecimalEquals(existing.getTaxRate(), reqDTO.getTaxRate())
                || !nullableDecimalEquals(existing.getNetUnitPrice(), reqDTO.getNetUnitPrice())
                || !nullableDecimalEquals(existing.getNetAmount(), reqDTO.getNetAmount())
                || Boolean.TRUE.equals(existing.getReverseFlag()) != Boolean.TRUE.equals(reqDTO.getReverseFlag())) {
            log.warn("库存幂等校验失败：相同请求的仓库、物料或业务内容不一致，幂等键={}", idempotencyKey);
            throw new ServiceException(STOCK_LEDGER_IDEMPOTENCY_DUPLICATE.getCode(), "库存幂等校验失败：相同请求的仓库、物料或业务内容不一致");
        }
        if (Boolean.TRUE.equals(reqDTO.getReverseFlag())
                && !Objects.equals(existing.getReverseSourceId(), resolveReverseSourceId(reqDTO, direction))) {
            throw failure("库存幂等校验失败：冲销原流水与已记账请求不一致");
        }
        return true;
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
                .warehouseName(reqDTO.getWarehouseName())
                .changeQty(changeQty)
                .beforeQty(beforeQty)
                .afterQty(afterQty)
                .beforeAvailableQty(beforeAvailable).afterAvailableQty(afterAvailable)
                .unitPrice(postingPrice(reqDTO))
                .amount(postingAmount(reqDTO))
                .taxRate(reqDTO.getTaxRate()).netUnitPrice(reqDTO.getNetUnitPrice()).netAmount(reqDTO.getNetAmount())
                .idempotencyKey(buildIdempotencyKey(reqDTO))
                .reverseFlag(Boolean.TRUE.equals(reqDTO.getReverseFlag()))
                .reverseSourceId(reverseSourceId)
                .build();
        unifiedStockService.recordScopedChange(ledger);
        if (reqDTO.getOperatorUserId() != null) {
            ProjectStockLedgerAudit.fillOperator(ledger, reqDTO.getOperatorUserId());
        } else {
            ProjectStockLedgerAudit.fillOperator(ledger);
        }
        ledger.setCreateTime(LocalDateTime.now());
        requireSingleRow(projectStockLedgerMapper.insert(ledger), "流水写入");
        log.info("库存记账完成：物料={}，仓库={}，方向={}，数量={}", reqDTO.getMaterialId(), warehouseCode, direction, changeQty);
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw failure("库存记账失败：" + operation + "受影响行数异常，已取消操作");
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

    private Long resolveReverseSourceId(ProjectStockAdjustReqDTO reqDTO, String direction) {
        if (!Boolean.TRUE.equals(reqDTO.getReverseFlag())) {
            return null;
        }
        String sourceKey = reqDTO.getReverseSourceIdempotencyKey();
        ProjectStockLedgerDO source = StrUtil.isBlank(sourceKey)
                ? null : selectPostingFact(reqDTO, sourceKey);
        if (source == null || source.getId() == null) {
            throw failure("库存冲销失败：未找到原流水");
        }
        BigDecimal change = DIRECTION_OUT.equals(direction) ? reqDTO.getQty().negate() : reqDTO.getQty();
        if (!Objects.equals(source.getMaterialId(), reqDTO.getMaterialId())
                || !Objects.equals(source.getWarehouseCode(), reqDTO.getWarehouseCode())
                || !Objects.equals(source.getProjectId(), reqDTO.getProjectId())
                || Boolean.TRUE.equals(source.getReverseFlag())
                || Objects.equals(source.getDirection(), direction)
                || !decimalEquals(source.getChangeQty(), change.negate())) {
            throw failure("库存冲销失败：所选仓库、物料或数量与原流水不一致");
        }
        return source.getId();
    }

    private void validatePositiveQty(BigDecimal qty) {
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw failure("库存记账失败：数量必须大于零");
        }
    }

    private ProjectStockLedgerDO selectPostingFact(ProjectStockAdjustReqDTO request, String key) {
        if (request.getProjectId() == null && PURCHASE_INBOUND.equals(request.getBizType()))
            return projectStockLedgerMapper.selectCompanyPurchasePostingFact(TenantContextHolder.getRequiredTenantId(),
                    key, request.getBizId(), request.getBizItemId());
        return projectStockLedgerMapper.selectByIdempotencyKey(key);
    }

    private String resolveWarehouse(ProjectStockAdjustReqDTO reqDTO) {
        ProjectWarehouseDO warehouse = warehouseService.requireAvailableByCode(
                ProjectSingleWarehouse.normalize(reqDTO.getWarehouseCode()), "库存记账");
        reqDTO.setWarehouseCode(warehouse.getCode());
        reqDTO.setWarehouseName(warehouse.getName());
        return warehouse.getCode();
    }

    private BigDecimal postingPrice(ProjectStockAdjustReqDTO request) {
        return unpriced(request) ? null : defaultDecimal(request.getUnitPrice());
    }
    private BigDecimal postingAmount(ProjectStockAdjustReqDTO request) {
        return unpriced(request) ? null : defaultDecimal(request.getAmount());
    }
    private boolean unpriced(ProjectStockAdjustReqDTO request) {
        return request.getUnitPrice() == null && request.getAmount() == null
                && ("STOCK_INITIALIZATION".equals(request.getBizType()) || PRODUCT_OUTBOUND.equals(request.getBizType()));
    }
    private boolean nullableDecimalEquals(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : decimalEquals(first, second);
    }
    private boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first != null && second != null && first.compareTo(second) == 0;
    }

    private ServiceException failure(String message) {
        log.warn(message);
        return new ServiceException(BAD_REQUEST.getCode(), message);
    }

    private Integer nextVersion(Integer version) {
        return (version == null ? 0 : version) + 1;
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
