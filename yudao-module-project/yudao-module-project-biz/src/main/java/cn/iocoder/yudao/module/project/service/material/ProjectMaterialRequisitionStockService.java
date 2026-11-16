package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 领料审批的选仓核验与库存记账；审批状态和成本入账仍由原应用服务负责。 */
@Service
@Slf4j
public class ProjectMaterialRequisitionStockService {
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectStockBalanceService stockService;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectWarehouseStockQueryService stockQueryService;

    /** 保存和提交核对可发批次与余额，同仓同物料合计，终审仍加锁复核并扣减。 */
    public void validateAvailableStock(List<ProjectMaterialRequisitionItemDO> items, String node) {
        validateWarehouses(items, node);
        Map<String, BigDecimal> quantities = new LinkedHashMap<>();
        Map<String, ProjectMaterialRequisitionItemDO> scopes = new LinkedHashMap<>();
        for (ProjectMaterialRequisitionItemDO item : items) {
            if (item.getMaterialId() == null || item.getMaterialId() <= 0
                    || item.getQty() == null || item.getQty().signum() <= 0) {
                throw failure(node + "失败：明细物料或数量不正确");
            }
            String scope = item.getWarehouseId() + ":" + item.getMaterialId();
            quantities.merge(scope, item.getQty(), BigDecimal::add);
            scopes.putIfAbsent(scope, item);
        }
        for (Map.Entry<String, ProjectMaterialRequisitionItemDO> entry : scopes.entrySet()) {
            ProjectMaterialRequisitionItemDO item = entry.getValue();
            ProjectWarehouseStockRespVO stock = stockQueryService.getRequisitionStock(item.getWarehouseId(), item.getMaterialId());
            if (stock == null || stock.getAvailableStock() == null
                    || !Objects.equals(stock.getWarehouseId(), item.getWarehouseId())
                    || !Objects.equals(stock.getMaterialId(), item.getMaterialId())) {
                throw failure(node + "失败：所选仓库物料的库存数据不完整");
            }
            BigDecimal quantity = quantities.get(entry.getKey());
            if (quantity.compareTo(stock.getAvailableStock()) > 0) {
                throw failure(node + "失败：仓库“" + item.getWarehouseName() + "”物料编号"
                        + item.getMaterialId() + "库存不足，申请合计" + quantity.stripTrailingZeros().toPlainString()
                        + "，可用库存" + stock.getAvailableStock().stripTrailingZeros().toPlainString());
            }
        }
    }

    public void validateWarehouses(List<ProjectMaterialRequisitionItemDO> items, String node) {
        if (items == null || items.isEmpty()) throw failure(node + "失败：领料明细不能为空");
        List<Long> warehouseIds = new ArrayList<>(items.size());
        for (ProjectMaterialRequisitionItemDO item : items) {
            if (item == null) throw failure(node + "失败：领料明细不能为空");
            warehouseIds.add(item.getWarehouseId());
        }
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(warehouseIds, node);
        for (ProjectMaterialRequisitionItemDO item : items) {
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            if (!warehouse.getCode().equals(item.getWarehouseCode())) {
                throw failure(node + "失败：明细仓库信息不一致，请核对后重试");
            }
        }
    }

    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void post(ProjectMaterialRequisitionDO requisition, List<ProjectMaterialRequisitionItemDO> items,
                     Long operatorUserId) {
        if (operatorUserId == null) throw failure("领料审批失败：库存变更缺少操作人，已取消操作");
        validateWarehouses(items,"领料审批");
        List<ProjectMaterialRequisitionItemDO> ordered = new ArrayList<>(items);
        for (ProjectMaterialRequisitionItemDO item : ordered) {
            if (item.getId() == null || item.getMaterialId() == null || item.getQty() == null || item.getQty().signum() <= 0) {
                throw failure("领料审批失败：明细编号、物料或数量不正确");
            }
        }
        // 所有入口先锁物料，再锁仓余额；同单重复物料各行独立记账。
        ordered.sort(Comparator.comparing(ProjectMaterialRequisitionItemDO::getMaterialId)
                .thenComparing(ProjectMaterialRequisitionItemDO::getWarehouseCode)
                .thenComparing(ProjectMaterialRequisitionItemDO::getId));
        try {
            for (ProjectMaterialRequisitionItemDO item : ordered) {
                ProjectMaterialDO material = materialMapper.selectByIdForUpdate(item.getMaterialId());
                if (material == null) throw failure("领料审批失败：明细物料不存在或不属于当前租户");
                BigDecimal price = item.getUnitPrice() != null ? item.getUnitPrice()
                        : material.getReferencePrice() != null ? material.getReferencePrice() : BigDecimal.ZERO;
                BigDecimal amount = item.getAmount() != null ? item.getAmount()
                        : item.getQty().multiply(price).setScale(2,RoundingMode.HALF_UP);
                ProjectStockAdjustReqDTO request = ProjectStockAdjustReqDTO.builder()
                        .materialId(item.getMaterialId()).projectId(requisition.getProjectId())
                        .warehouseCode(item.getWarehouseCode()).warehouseName(item.getWarehouseName())
                        .unit(material.getUnit()).qty(item.getQty()).unitPrice(price).amount(amount)
                        .bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION).bizNo(requisition.getRequisitionNo())
                        .bizId(requisition.getId()).bizItemId(item.getId())
                        .operatorUserId(operatorUserId)
                        .idempotencyKey(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY + ":" + requisition.getId() + ":" + item.getId())
                        .build();
                stockService.decreaseStock(request);
            }
        } catch (DataAccessException error) {
            log.error("领料审批失败：仓库库存记账数据库异常，单据编号={}",requisition.getId(),error);
            ServiceException failure = failure("领料审批失败：库存记账未完成，已取消本次操作，请重试或联系管理员");
            failure.initCause(error);
            throw failure;
        }
        log.info("领料审批库存记账完成：单据编号={}，明细数={}，操作人={}",requisition.getId(),items.size(),operatorUserId);
    }

    public void validateExisting(ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items, List<ProjectStockLedgerDO> ledgers) {
        validateWarehouses(items,"领料审批重试");
        if (ledgers == null || items.size() != ledgers.size()) throw inconsistent(requisition.getId());
        Map<Long,ProjectMaterialRequisitionItemDO> byId = new HashMap<>();
        for (ProjectMaterialRequisitionItemDO item : items) {
            if (item.getId() == null || byId.put(item.getId(),item) != null) throw inconsistent(requisition.getId());
        }
        Set<Long> seen = new HashSet<>();
        for (ProjectStockLedgerDO ledger : ledgers) {
            ProjectMaterialRequisitionItemDO item = items.size() == 1 && ledger.getBizItemId() == null
                    ? items.get(0) : byId.get(ledger.getBizItemId());
            if (item == null || !seen.add(item.getId())
                    || !Objects.equals(ledger.getMaterialId(),item.getMaterialId())
                    || !Objects.equals(ledger.getWarehouseCode(),item.getWarehouseCode())
                    || !Objects.equals(ledger.getProjectId(),requisition.getProjectId())
                    || !Objects.equals(ledger.getBizId(),requisition.getId())
                    || !ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(ledger.getBizType())
                    || !"out".equals(ledger.getDirection()) || item.getQty() == null
                    || !decimalEquals(ledger.getChangeQty(),item.getQty().negate())
                    || (item.getUnitPrice() != null && !decimalEquals(ledger.getUnitPrice(),item.getUnitPrice()))
                    || (item.getAmount() != null && !decimalEquals(ledger.getAmount(),item.getAmount()))) {
                throw inconsistent(requisition.getId());
            }
        }
    }
    private boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first != null && second != null && first.compareTo(second) == 0;
    }
    private ServiceException inconsistent(Long id) {
        log.warn("领料审批重试失败：库存流水与明细数量、仓库或业务内容不一致，单据编号={}",id);
        return failure("领料审批重试失败：库存流水与明细数量、仓库或业务内容不一致，请核对原单");
    }
    private ServiceException failure(String message) {
        log.warn(message); return new ServiceException(BAD_REQUEST.getCode(),message);
    }
}
