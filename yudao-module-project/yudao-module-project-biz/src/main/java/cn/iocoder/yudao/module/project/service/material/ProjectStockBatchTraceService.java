package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchPriceRevisionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchConsumptionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchPriceRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchFactsMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.*;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 批次事实的内部双向追溯；不选择FIFO、不改变库存或价格、不接入成本入账。 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class ProjectStockBatchTraceService {
    @Resource private ProjectStockBatchMapper batchMapper;
    @Resource private ProjectStockBatchConsumptionMapper consumptionMapper;
    @Resource private ProjectStockBatchPriceRevisionMapper priceRevisionMapper;
    @Resource private ProjectStockBatchFactsMapper factsMapper;
    @Resource private ProjectWarehouseMapper warehouseMapper;

    /** 一条领料/成品出库行可以返回多个批次；只返回该行实际耗用事实。 */
    public List<ProjectStockBatchTraceDTO> traceBusinessLine(Long warehouseId, String bizType, Long bizId, Long bizItemId) {
        return read(() -> {
            Long tenantId = tenantId();
            requireWarehouse(tenantId, warehouseId);
            requireOutboundType(bizType);
            if (bizId == null || bizItemId == null) throw failure("业务单或明细编号不能为空");
            Map<Long, ProjectStockBatchDO> batches = new LinkedHashMap<>();
            Map<Long, List<ProjectStockBatchConsumptionDO>> groups = new LinkedHashMap<>();
            for (ProjectStockBatchConsumptionDO consumption : consumptionMapper.selectByBusinessLine(tenantId, bizType, bizId, bizItemId)) {
                ProjectStockBatchDO batch = requireBatch(tenantId, consumption.getBatchId());
                // 先核验稳定关联，再筛仓，避免把错误仓库关系静默过滤为空结果。
                validateConsumption(tenantId, batch, consumption);
                if (!Objects.equals(batch.getWarehouseId(), warehouseId)) continue;
                batches.put(batch.getId(), batch);
                groups.computeIfAbsent(batch.getId(), ignored -> new ArrayList<>()).add(consumption);
            }
            List<ProjectStockBatchTraceDTO> result = new ArrayList<>();
            for (ProjectStockBatchDO batch : batches.values()) result.add(assemble(tenantId, batch, groups.get(batch.getId())));
            return result;
        });
    }

    public ProjectStockBatchTraceDTO traceBatch(Long warehouseId, Long batchId) {
        return read(() -> {
            Long tenantId = tenantId();
            requireWarehouse(tenantId, warehouseId);
            ProjectStockBatchDO batch = requireBatch(tenantId, batchId);
            if (!Objects.equals(batch.getWarehouseId(), warehouseId)) throw failure("批次不属于当前仓库");
            return assemble(tenantId, batch, consumptionMapper.selectByBatchId(tenantId, batchId));
        });
    }

    public ProjectStockBatchTraceDTO traceSource(Long warehouseId, String sourceType, Long sourceId) {
        return read(() -> {
            Long tenantId = tenantId();
            requireWarehouse(tenantId, warehouseId);
            if (sourceType == null || sourceId == null) throw failure("入库来源类型和编号不能为空");
            ProjectStockBatchDO batch = batchMapper.selectBySource(tenantId, warehouseId, sourceType, sourceId);
            if (batch == null) throw failure("入库来源对应的批次不存在或不属于当前仓库");
            return assemble(tenantId, batch, consumptionMapper.selectByBatchId(tenantId, batch.getId()));
        });
    }

    public List<ProjectStockBatchTraceDTO> tracePurchasePlanItem(Long warehouseId, Long purchasePlanItemId) {
        return read(() -> {
            Long tenantId = tenantId();
            requireWarehouse(tenantId, warehouseId);
            if (purchasePlanItemId == null) throw failure("采购明细编号不能为空");
            List<ProjectStockBatchTraceDTO> result = new ArrayList<>();
            for (ProjectStockBatchDO batch : batchMapper.selectByPurchasePlanItem(tenantId, warehouseId, purchasePlanItemId)) {
                result.add(assemble(tenantId, batch, consumptionMapper.selectByBatchId(tenantId, batch.getId())));
            }
            return result;
        });
    }

    /** 从已保存的调整单版本关系反查耗用，不执行价格生效或成本重算。 */
    public List<ProjectStockBatchTraceDTO> traceCostAdjustment(Long warehouseId, Long costAdjustmentId) {
        return read(() -> {
            Long tenantId = tenantId();
            requireWarehouse(tenantId, warehouseId);
            if (costAdjustmentId == null) throw failure("成本调整单编号不能为空");
            List<ProjectStockBatchTraceDTO> result = new ArrayList<>();
            for (ProjectStockBatchPriceRevisionDO revision : priceRevisionMapper.selectByCostAdjustmentId(tenantId, costAdjustmentId)) {
                ProjectStockBatchDO batch = requireBatch(tenantId, revision.getBatchId());
                validateBatchWarehouse(tenantId, batch);
                if (!Objects.equals(batch.getWarehouseId(), warehouseId)) continue;
                result.add(assemble(tenantId, batch, consumptionMapper.selectByBatchId(tenantId, batch.getId())));
            }
            return result;
        });
    }

    private ProjectStockBatchTraceDTO assemble(Long tenantId, ProjectStockBatchDO batch,
                                               List<ProjectStockBatchConsumptionDO> consumptions) {
        validateBatchWarehouse(tenantId, batch);
        ProjectStockLedgerDO inbound = requireLedger(tenantId, batch.getStockLedgerId(), "入库流水");
        validateWarehouseMaterial(batch, inbound);
        boolean initialization = ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType());
        String ledgerType = initialization ? "STOCK_INITIALIZATION" : batch.getSourceType();
        if (!"in".equals(inbound.getDirection()) || Boolean.TRUE.equals(inbound.getReverseFlag())
                || !Objects.equals(ledgerType, inbound.getBizType())) throw failure("批次入库来源与原入库流水不一致");
        boolean purchase = ProjectBizTypeConstants.PURCHASE_INBOUND.equals(batch.getSourceType());
        boolean product = ProjectBizTypeConstants.PRODUCT_INBOUND.equals(batch.getSourceType());
        if (!purchase && !product && !ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())) {
            throw failure("批次入库来源类型不正确");
        }
        if (!Objects.equals(batch.getSourceId(), inbound.getBizItemId())
                || !Objects.equals(batch.getSourceDocumentId(), inbound.getBizId())) throw failure("批次入库来源单或明细与原流水不一致");
        if (initialization) validateInitialization(tenantId, batch);
        if (!purchase && batch.getPurchasePlanItemId() != null) throw failure("非采购批次不能关联采购明细");
        if (batch.getPriceVersion() == null || ((batch.getOriginalUnitPrice() == null || batch.getEffectiveUnitPrice() == null)
                && !(initialization && batch.getOriginalUnitPrice() == null && batch.getEffectiveUnitPrice() == null && batch.getPriceVersion() == 0))) {
            throw failure("批次价格或价格版本缺失");
        }
        for (ProjectStockBatchConsumptionDO consumption : consumptions) validateConsumption(tenantId, batch, consumption);
        return new ProjectStockBatchTraceDTO(batch, consumptions, priceRevisionMapper.selectByBatchId(tenantId, batch.getId()));
    }

    private void validateConsumption(Long tenantId, ProjectStockBatchDO batch, ProjectStockBatchConsumptionDO consumption) {
        validateBatchWarehouse(tenantId, batch);
        ProjectStockLedgerDO outbound = requireLedger(tenantId, consumption.getStockLedgerId(), "出库流水");
        validateWarehouseMaterial(batch, outbound);
        requireOutboundType(consumption.getBizType());
        if (!Objects.equals(consumption.getBatchId(), batch.getId())
                || !Objects.equals(consumption.getBizType(), outbound.getBizType())
                || !Objects.equals(consumption.getBizId(), outbound.getBizId())
                || !Objects.equals(consumption.getBizItemId(), outbound.getBizItemId())
                || !"out".equals(outbound.getDirection()) || Boolean.TRUE.equals(outbound.getReverseFlag())) {
            throw failure("批次耗用与出库流水的业务单或明细不一致");
        }
        boolean unknown = ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(consumption.getBizType())
                && ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())
                && batch.getOriginalUnitPrice() == null && batch.getEffectiveUnitPrice() == null
                && Integer.valueOf(0).equals(consumption.getPriceVersion())
                && consumption.getUnitPrice() == null && consumption.getAmount() == null
                && outbound.getUnitPrice() == null && outbound.getAmount() == null;
        if (consumption.getPriceVersion() == null || (!unknown && (consumption.getUnitPrice() == null || consumption.getAmount() == null))) {
            throw failure("原始耗用价格、金额或价格版本缺失");
        }
        if (consumption.getQty() == null || consumption.getQty().signum() <= 0
                || !ProjectStockFifoFacts.taxMatches(consumption,outbound)
                || (!unknown && consumption.getQty().multiply(consumption.getUnitPrice()).compareTo(consumption.getAmount()) != 0)) {
            throw failure("原始耗用数量或金额不一致");
        }
    }

    private void validateWarehouseMaterial(ProjectStockBatchDO batch, ProjectStockLedgerDO ledger) {
        if (batch.getMaterialId() == null || batch.getWarehouseCode() == null
                || !Objects.equals(batch.getMaterialId(), ledger.getMaterialId())
                || !Objects.equals(batch.getWarehouseCode(), ledger.getWarehouseCode())) throw failure("批次与库存流水的仓库或物料不一致");
    }

    private void validateBatchWarehouse(Long tenantId, ProjectStockBatchDO batch) {
        ProjectWarehouseDO warehouse = requireWarehouse(tenantId, batch.getWarehouseId());
        if (!Objects.equals(warehouse.getCode(), batch.getWarehouseCode())) throw failure("批次仓库编号与仓编码不一致");
    }

    private ProjectStockBatchDO requireBatch(Long tenantId, Long id) {
        if (id == null) throw failure("批次编号不能为空");
        ProjectStockBatchDO batch = batchMapper.selectByTenantAndId(tenantId, id);
        if (batch == null) throw failure("批次不存在或不属于当前租户");
        return batch;
    }

    private ProjectStockLedgerDO requireLedger(Long tenantId, Long id, String node) {
        if (id == null) throw failure(node + "关联编号缺失");
        ProjectStockLedgerDO ledger = factsMapper.selectLedger(tenantId, id);
        if (ledger == null) throw failure(node + "不存在或不属于当前租户");
        return ledger;
    }

    private void validateInitialization(Long tenantId, ProjectStockBatchDO batch) {
        ProjectOperationLogDO source = factsMapper.selectInitialization(tenantId, batch.getSourceId());
        if (source == null || !Objects.equals(batch.getSourceId(), batch.getSourceDocumentId())
                || !"project_stock_initialization".equals(source.getObjectCode())
                || !"stock_initialization_confirm".equals(source.getActionType())
                || !Objects.equals(batch.getMaterialId(), source.getBizId())
                || source.getAfterSnapshot() == null || source.getOperateTime() == null) {
            throw failure("批次初始化来源记录缺失或关联不一致");
        }
        Map<String, Object> snapshot = source.getAfterSnapshot();
        if (!batch.getWarehouseId().toString().equals(snapshot.get("warehouseId"))
                || !batch.getWarehouseCode().equals(snapshot.get("warehouseCode"))
                || !batch.getMaterialId().toString().equals(snapshot.get("materialId"))) {
            throw failure("批次初始化来源记录缺失或关联不一致");
        }
    }

    private ProjectWarehouseDO requireWarehouse(Long tenantId, Long id) {
        if (id == null) throw failure("仓库编号不能为空");
        ProjectWarehouseDO warehouse = warehouseMapper.selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getTenantId, tenantId).eq(ProjectWarehouseDO::getId, id));
        if (warehouse == null) throw failure("仓库不存在或不属于当前租户");
        return warehouse;
    }

    private void requireOutboundType(String type) {
        if (!ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(type) && !ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(type)) {
            throw failure("耗用业务类型必须为领料或成品出库");
        }
    }

    private Long tenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) throw failure("当前租户信息缺失");
        return tenantId;
    }

    private <T> T read(Supplier<T> query) {
        try { return query.get(); }
        catch (DataAccessException error) {
            log.error("批次追溯查询失败：批次、耗用或价格版本数据库读取异常", error);
            ServiceException failure = failure("数据库读取失败，请联系管理员");
            failure.initCause(error);
            throw failure;
        }
    }

    private ServiceException failure(String reason) {
        String message = "批次追溯查询失败：" + reason;
        log.warn(message);
        return new ServiceException(BAD_REQUEST.getCode(), message);
    }
}
