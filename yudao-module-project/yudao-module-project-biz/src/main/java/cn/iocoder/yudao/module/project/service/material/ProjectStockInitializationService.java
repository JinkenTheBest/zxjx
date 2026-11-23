package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 首次库存确认应用编排：真实来源、库存记账与批次在同一事务中提交。 */
@Slf4j
@Service
public class ProjectStockInitializationService {

    private static final String OBJECT = "project_stock_initialization";
    private static final String ACTION = "stock_initialization_confirm";
    private static final String BIZ_TYPE = "STOCK_INITIALIZATION";
    private static final String INCOMPLETE = "初始化来源记录不完整或关联不一致，请核对";
    private static final String HISTORY = "所选仓库物料已有库存业务记录，不能重复初始化";

    @Resource
    private ProjectWarehouseService warehouseService;
    @Resource
    private ProjectUnifiedStockService unifiedStockService;
    @Resource
    private ProjectStockBalanceService stockBalanceService;
    @Resource
    private ProjectOperationLogService operationLogService;
    @Resource
    private ProjectStockBatchMapper stockBatchMapper;
    @Resource
    private ProjectStockInitializationMapper initializationMapper;
    @Resource private ProjectInitializationMaterialService initializationMaterialService;

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ProjectStockInitializationRespVO confirm(ProjectStockInitializationReqVO request) {
        try {
            if (request == null) {
                throw failure("请选择具体仓库");
            }
            Long warehouseId = positiveId(request.getWarehouseId(), "请选择具体仓库");

            validateDecimal(request.getQuantity(), 14, 4, "初始数量", true);
            if (request.getUnitPrice() != null) validateDecimal(request.getUnitPrice(), 16, 8, "初始单价", false);
            BigDecimal rate=ProjectTaxMoney.rate(request.getTaxRate(),"库存初始化");
            if(request.getUnitPrice()==null && rate.signum()>0)throw failure("未定价库存不能填写税率");
            BigDecimal taxRate=request.getUnitPrice()==null?null:rate;
            BigDecimal netUnitPrice=ProjectTaxMoney.net(request.getUnitPrice(),taxRate);
            BigDecimal netAmount=multiply(request.getQuantity(),netUnitPrice);
            Long tenantId = TenantContextHolder.getTenantId();
            Long operator = SecurityFrameworkUtils.getLoginUserId();
            if (tenantId == null || tenantId < 0 || operator == null || operator <= 0) {
                throw failure("当前登录信息缺失");
            }
            // 所有初始化入口固定先仓S、再物料X；等待后当前读看到已提交的确认事实。
            ProjectWarehouseDO warehouse = warehouseService.requireAvailable(warehouseId, "库存初始化");
            if (!Boolean.FALSE.equals(warehouse.getInitialPriceRequired()) && request.getUnitPrice() == null)
                throw failure("本仓库初始单价必填且必须大于零");
            ProjectMaterialDO material = request.getMaterialName() == null
                    ? unifiedStockService.lockMaterial(positiveId(request.getMaterialId(), "请填写名称或选择具体物料"))
                    : initializationMaterialService.resolve(request, tenantId, operator);
            Long materialId = material.getId();
            String key = "stock_initialization:" + warehouseId + ":" + materialId;
            List<ProjectStockLedgerDO> existing = initializationMapper.selectLedgers(tenantId, key);
            if (!existing.isEmpty()) {
                if (existing.size() != 1) {
                    throw failure(INCOMPLETE);
                }
                return verifiedResponse(tenantId, warehouse, materialId, request, existing.get(0));
            }
            requireFirstConfirmation(tenantId, warehouse, materialId);
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("warehouseId", warehouseId.toString());
            snapshot.put("warehouseCode", warehouse.getCode());
            snapshot.put("materialId", materialId.toString());
            snapshot.put("quantity", plain(request.getQuantity()));
            snapshot.put("unitPrice", plain(request.getUnitPrice()));
            snapshot.put("taxRate", plain(taxRate));
            snapshot.put("netUnitPrice", plain(netUnitPrice));
            snapshot.put("netAmount", plain(netAmount));
            snapshot.put("pricingStatus", request.getUnitPrice() == null ? "UNPRICED" : "PRICED");
            Long sourceId = operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode(OBJECT)
                    .bizId(materialId)
                    .actionType(ACTION)
                    .actionName("首次库存初始化")
                    .operatorUserId(operator)
                    .beforeSnapshot(Collections.emptyMap())
                    .afterSnapshot(snapshot)
                    .build());
            if (sourceId == null || sourceId <= 0) {
                throw failure(INCOMPLETE);
            }
            ProjectOperationLogDO source = initializationMapper.selectConfirmation(tenantId, sourceId);
            if (source == null || source.getOperateTime() == null) {
                throw failure(INCOMPLETE);
            }
            BigDecimal amount = multiply(request.getQuantity(), request.getUnitPrice());
            stockBalanceService.increaseStock(ProjectStockAdjustReqDTO.builder()
                    .materialId(materialId)
                    .projectId(ProjectSingleWarehouse.PROJECT_ID)
                    .warehouseCode(warehouse.getCode())
                    .warehouseName(warehouse.getName())
                    .unit(material.getUnit())
                    .qty(request.getQuantity())
                    .unitPrice(request.getUnitPrice())
                    .amount(amount)
                    .taxRate(taxRate).netUnitPrice(netUnitPrice).netAmount(netAmount)
                    .bizType(BIZ_TYPE)
                    .bizId(sourceId)
                    .bizItemId(sourceId)
                    .operatorUserId(operator)
                    .idempotencyKey(key)
                    .build());
            List<ProjectStockLedgerDO> written = initializationMapper.selectLedgers(tenantId, key);
            if (written.size() != 1) {
                throw failure(INCOMPLETE);
            }
            ProjectStockLedgerDO ledger = written.get(0);
            if (!decimalEquals(ledger.getChangeQty(), request.getQuantity())
                    || !decimalEquals(ledger.getUnitPrice(), request.getUnitPrice())
                    || !decimalEquals(ledger.getAmount(), amount)) {
                throw failure("库存记录精度与确认金额不一致，请完成初始化精度迁移后重试");
            }
            ProjectStockBatchDO batch = ProjectStockBatchDO.builder()
                    .sourceType(ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION)
                    .sourceId(sourceId)
                    .sourceDocumentId(sourceId)
                    .stockLedgerId(ledger.getId())
                    .warehouseId(warehouseId)
                    .warehouseCode(warehouse.getCode())
                    .warehouseName(warehouse.getName())
                    .materialId(materialId)
                    .materialCode(material.getMaterialCode())
                    .materialName(material.getMaterialName())
                    .specModel(material.getSpecModel())
                    .unit(material.getUnit())
                    .inboundTime(source.getOperateTime())
                    .inboundQty(request.getQuantity())
                    .remainingQty(request.getQuantity())
                    .originalUnitPrice(request.getUnitPrice())
                    .originalTaxRate(taxRate).originalNetUnitPrice(netUnitPrice)
                    .effectiveGrossUnitPrice(request.getUnitPrice()).effectiveTaxRate(taxRate).effectiveNetUnitPrice(netUnitPrice)
                    .effectiveUnitPrice(ProjectTaxMoney.effective(request.getUnitPrice(),netUnitPrice))
                    .priceVersion(0)
                    .build();
            batch.setTenantId(tenantId);
            if (stockBatchMapper.insert(batch) != 1) {
                throw failure("库存或确认记录写入失败，已取消操作");
            }
            ProjectStockInitializationRespVO response = verifiedResponse(tenantId, warehouse, materialId, request, ledger);
            log.info("库存初始化完成：仓库={}，物料={}，确认记录={}，数量={}",
                    warehouseId, materialId, sourceId, request.getQuantity());
            return response;
        } catch (ServiceException ex) {
            log.warn("库存初始化失败：{}", ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("库存初始化失败：")) {
                throw ex;
            }
            throw new ServiceException(ex.getCode(), "库存初始化失败：" + ex.getMessage());
        } catch (RuntimeException ex) {
            log.error("库存初始化失败：库存或确认记录写入异常，事务已取消", ex);
            throw failure("库存或确认记录写入失败，已取消操作");
        }
    }

    private void requireFirstConfirmation(Long tenant, ProjectWarehouseDO warehouse, Long material) {
        if (initializationMapper.countLedgerHistory(tenant, material, warehouse.getCode()) > 0
                || initializationMapper.countBatchHistory(tenant, material, warehouse.getId()) > 0
                || initializationMapper.countConfirmationHistory(tenant, material,
                        warehouse.getId().toString(), warehouse.getCode()) > 0) {
            throw failure(HISTORY);
        }
        for (ProjectStockBalanceDO balance : initializationMapper.selectBalances(tenant, material, warehouse.getCode())) {
            if (Boolean.TRUE.equals(balance.getDeleted())) {
                throw failure(HISTORY);
            }
            if (!Objects.equals(ProjectSingleWarehouse.PROJECT_ID, balance.getProjectId())
                    || !isZero(balance.getCurrentQty())
                    || !isZero(balance.getAvailableQty())
                    || !isZero(balance.getLockedQty())) {
                throw failure("库存余额异常，请核对后再初始化");
            }
        }
    }

    private ProjectStockInitializationRespVO verifiedResponse(Long tenant, ProjectWarehouseDO warehouse, Long material,
            ProjectStockInitializationReqVO request, ProjectStockLedgerDO ledger) {
        ProjectOperationLogDO source = ledger.getBizId() == null
                ? null : initializationMapper.selectConfirmation(tenant, ledger.getBizId());
        List<ProjectStockBatchDO> batches = initializationMapper.selectBatches(tenant, ledger.getId());
        if (source == null || batches.size() != 1) {
            throw failure(INCOMPLETE);
        }
        ProjectStockBatchDO batch = batches.get(0);
        if (!Objects.equals(tenant, source.getTenantId())
                || !OBJECT.equals(source.getObjectCode())
                || !ACTION.equals(source.getActionType())
                || !Objects.equals(material, source.getBizId())
                || source.getOperatorUserId() == null
                || source.getOperatorUserId() <= 0
                || source.getOperateTime() == null
                || source.getBeforeSnapshot() == null
                || source.getAfterSnapshot() == null) {
            throw failure(INCOMPLETE);
        }
        Map<String, Object> snapshot = source.getAfterSnapshot();
        if (!warehouse.getId().toString().equals(snapshot.get("warehouseId"))
                || !warehouse.getCode().equals(snapshot.get("warehouseCode"))
                || !material.toString().equals(snapshot.get("materialId"))) {
            throw failure(INCOMPLETE);
        }
        BigDecimal quantity = snapshotDecimal(snapshot, "quantity", true);
        boolean unpriced = "UNPRICED".equals(snapshot.get("pricingStatus"));
        if (unpriced && snapshot.get("unitPrice") != null) throw failure(INCOMPLETE);
        BigDecimal price = unpriced ? null : snapshotDecimal(snapshot, "unitPrice", false);
        BigDecimal amount = multiply(quantity, price);
        BigDecimal taxRate=optionalSnapshotDecimal(snapshot,"taxRate");
        BigDecimal netUnitPrice=optionalSnapshotDecimal(snapshot,"netUnitPrice");
        BigDecimal netAmount=optionalSnapshotDecimal(snapshot,"netAmount");
        if (!Objects.equals(tenant, ledger.getTenantId())
                || !Objects.equals(material, ledger.getMaterialId())
                || !BIZ_TYPE.equals(ledger.getBizType())
                || !Objects.equals(source.getId(), ledger.getBizId())
                || !Objects.equals(source.getId(), ledger.getBizItemId())
                || !"in".equals(ledger.getDirection())
                || Boolean.TRUE.equals(ledger.getReverseFlag())
                || ledger.getReverseSourceId() != null
                || !Objects.equals(ProjectSingleWarehouse.PROJECT_ID, ledger.getProjectId())
                || !warehouse.getCode().equals(ledger.getWarehouseCode())
                || !decimalEquals(quantity, ledger.getChangeQty())
                || !decimalEquals(price, ledger.getUnitPrice())
                || !decimalEquals(amount, ledger.getAmount())
                || !decimalEquals(taxRate,ledger.getTaxRate()) || !decimalEquals(netUnitPrice,ledger.getNetUnitPrice())
                || !decimalEquals(netAmount,ledger.getNetAmount())
                || !decimalEquals(netUnitPrice,ProjectTaxMoney.net(price,taxRate))
                || !decimalEquals(netAmount,multiply(quantity,netUnitPrice))
                || !Objects.equals(tenant, batch.getTenantId())
                || !Objects.equals(material, batch.getMaterialId())
                || !ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())
                || !Objects.equals(source.getId(), batch.getSourceId())
                || !Objects.equals(source.getId(), batch.getSourceDocumentId())
                || !Objects.equals(ledger.getId(), batch.getStockLedgerId())
                || !Objects.equals(warehouse.getId(), batch.getWarehouseId())
                || !warehouse.getCode().equals(batch.getWarehouseCode())
                || batch.getPurchasePlanItemId() != null
                || !decimalEquals(quantity, batch.getInboundQty())
                || !decimalEquals(price, batch.getOriginalUnitPrice())
                || !decimalEquals(taxRate,batch.getOriginalTaxRate()) || !decimalEquals(netUnitPrice,batch.getOriginalNetUnitPrice())) {
            throw failure(INCOMPLETE);
        }
        BigDecimal originalRate=taxRate==null?BigDecimal.ZERO:taxRate;
        if (!decimalEquals(quantity, request.getQuantity()) || !decimalEquals(price, request.getUnitPrice())
                || request.getTaxRate()!=null && !decimalEquals(originalRate,request.getTaxRate())) {
            throw failure("重复确认的数量、单价或税率与首次确认不一致");
        }
        ProjectStockInitializationRespVO result = new ProjectStockInitializationRespVO();
        result.setInitializationId(source.getId().toString());
        result.setWarehouseId(warehouse.getId().toString());
        result.setMaterialId(material.toString());
        result.setBatchId(batch.getId().toString());
        result.setStockLedgerId(ledger.getId().toString());
        result.setQuantity(plain(quantity));
        result.setUnitPrice(plain(price));
        result.setAmount(plain(amount));
        result.setTaxRate(plain(taxRate));
        result.setNetUnitPrice(plain(netUnitPrice));
        result.setNetAmount(plain(netAmount==null?null:ProjectTaxMoney.detail(netAmount)));
        result.setOperatorUserId(source.getOperatorUserId().toString());
        result.setOperateTime(source.getOperateTime());
        return result;
    }

    private BigDecimal snapshotDecimal(Map<String, Object> snapshot, String key, boolean allowZero) {
        Object value = snapshot.get(key);
        if (!(value instanceof String)) {
            throw failure(INCOMPLETE);
        }
        try {
            BigDecimal decimal = new BigDecimal((String) value);
            if (decimal.signum() < 0 || !allowZero && decimal.signum() == 0) {
                throw failure(INCOMPLETE);
            }
            return decimal;
        } catch (NumberFormatException ex) {
            throw failure(INCOMPLETE);
        }
    }
    private BigDecimal optionalSnapshotDecimal(Map<String,Object> snapshot,String key) {
        return snapshot.get(key)==null?null:snapshotDecimal(snapshot,key,true);
    }

    private Long positiveId(String value, String reason) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) {
            throw failure(reason);
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw failure(reason);
        }
    }

    private void validateDecimal(BigDecimal value, int integers, int fractions, String field, boolean allowZero) {
        if (value == null || value.signum() < 0 || !allowZero && value.signum() == 0) {
            throw failure(field + (allowZero ? "不能为空且不能小于零" : "必须大于零"));
        }
        if (value.scale() > fractions || (long) value.precision() - value.scale() > integers) {
            throw failure(field + "最多" + integers + "位整数和" + fractions + "位小数");
        }
    }

    private boolean decimalEquals(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    private boolean isZero(BigDecimal value) {
        return value != null && value.signum() == 0;
    }

    private String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private BigDecimal multiply(BigDecimal quantity, BigDecimal price) {
        return price == null ? null : quantity.multiply(price);
    }

    private ServiceException failure(String reason) {
        return new ServiceException(BAD_REQUEST.getCode(), "库存初始化失败：" + reason);
    }
}
