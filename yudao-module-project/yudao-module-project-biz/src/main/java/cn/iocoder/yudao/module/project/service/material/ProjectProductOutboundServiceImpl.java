package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_PARAMETER_INVALID;

@Service
@Validated
@Slf4j
public class ProjectProductOutboundServiceImpl implements ProjectProductOutboundService {

    private static final String OBJECT_CODE = "project_product_outbound";
    private static final int MAX_REASON_LENGTH = 500;

    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectProductOutboundItemMapper projectProductOutboundItemMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectStockBalanceService projectStockBalanceService;
    @Resource
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectWarehouseService warehouseService;
    @Resource private ProjectStockFifoService fifoService;
    @Resource private ProjectStockFifoReversalService fifoReversalService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProductOutbound(ProjectProductOutboundSaveReqVO createReqVO) {
        projectFulfillmentProgressService.lockProjectForUpdate(createReqVO.getProjectId());
        validateOutboundNoUnique(null, createReqVO.getOutboundNo());
        validateItemNotEmpty(createReqVO.getItems());
        ProjectWarehouseDO warehouse = requireCurrentWarehouse(createReqVO.getWarehouseId(), "成品出库新增");
        List<ProjectProductOutboundItemDO> items = buildItemList(null, createReqVO.getItems(), warehouse.getId(), null);
        ProjectProductOutboundDO outbound = BeanUtils.toBean(createReqVO, ProjectProductOutboundDO.class);
        outbound.setStatus(ProjectOutboundStatusEnum.DRAFT.getStatus());
        outbound.setWarehouseCode(null);
        outbound.setWarehouseName(null);
        outbound.setTotalQty(sumQty(createReqVO.getItems()));
        projectFulfillmentProgressService.validateOutboundQuantity(outbound.getProjectId(), outbound.getTotalQty());
        requireSingleRowWrite("createProductOutbound.insertOutbound", projectProductOutboundMapper.insert(outbound));
        items.forEach(item -> item.setOutboundId(outbound.getId()));
        insertItems("createProductOutbound.insertItems", items);
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.PRODUCT_OUTBOUND, outbound.getId(),
                createReqVO.getCustomData());
        return outbound.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProductOutbound(ProjectProductOutboundSaveReqVO updateReqVO) {
        ProjectProductOutboundDO dbOutbound = validateProductOutboundExistsForUpdate(updateReqVO.getId());
        projectFulfillmentProgressService.lockProjectForUpdate(updateReqVO.getProjectId());
        validateDraft(dbOutbound);
        validateOutboundNoUnique(updateReqVO.getId(), updateReqVO.getOutboundNo());
        validateItemNotEmpty(updateReqVO.getItems());
        ProjectWarehouseDO warehouse = requireCurrentWarehouse(updateReqVO.getWarehouseId(), "成品出库编辑");
        List<ProjectProductOutboundItemDO> oldItems =
                projectProductOutboundItemMapper.selectListByOutboundId(updateReqVO.getId());
        validateItemNotEmpty(oldItems);
        for (ProjectProductOutboundItemDO item : oldItems) {
            validateCurrentWarehouseMatch(item.getWarehouseId(), warehouse.getId(), "成品出库编辑原明细");
        }
        boolean hasSubmittedIds = updateReqVO.getItems().stream().anyMatch(item -> item.getId() != null);
        Map<Long, ProjectProductOutboundItemDO> remaining = ProjectProductDraftRows.originals(oldItems,
                ProjectProductOutboundItemDO::getId, ProjectProductOutboundItemDO::getTaxRate, hasSubmittedIds, "成品出库明细保存");
        List<ProjectProductOutboundItemDO> items = buildItemList(updateReqVO.getId(), updateReqVO.getItems(),
                warehouse.getId(), remaining);
        ProjectProductOutboundDO updateObj = BeanUtils.toBean(updateReqVO, ProjectProductOutboundDO.class);
        updateObj.setStatus(dbOutbound.getStatus());
        updateObj.setWarehouseCode(null);
        updateObj.setWarehouseName(null);
        updateObj.setTotalQty(sumQty(updateReqVO.getItems()));
        projectFulfillmentProgressService.validateOutboundQuantity(updateObj.getProjectId(), updateObj.getTotalQty());
        requireSingleRowWrite("updateProductOutbound.updateOutbound",
                projectProductOutboundMapper.update(updateObj, new LambdaUpdateWrapper<ProjectProductOutboundDO>()
                        .eq(ProjectProductOutboundDO::getId, updateReqVO.getId())
                        .set(ProjectProductOutboundDO::getWarehouseCode, null)
                        .set(ProjectProductOutboundDO::getWarehouseName, null)));
        if (!hasSubmittedIds) {
            requireAffectedRows("updateProductOutbound.deleteItems",
                    projectProductOutboundItemMapper.deleteByOutboundId(updateReqVO.getId()), oldItems.size());
            insertItems("updateProductOutbound.insertItems", items);
        } else {
            for (Long removedId : remaining.keySet()) {
                requireSingleRowWrite("updateProductOutbound.deleteItems", projectProductOutboundItemMapper.deleteById(removedId));
            }
            for (ProjectProductOutboundItemDO item : items) {
                if (item.getId() == null) {
                    requireSingleRowWrite("updateProductOutbound.insertItems", projectProductOutboundItemMapper.insert(item));
                } else {
                    requireSingleRowWrite("updateProductOutbound.updateItems", projectProductOutboundItemMapper.updateById(item));
                }
            }
        }
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.PRODUCT_OUTBOUND, updateReqVO.getId(),
                updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProductOutbound(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProductOutboundDO dbOutbound = validateProductOutboundExistsForUpdate(id);
        validateDraft(dbOutbound);
        List<ProjectProductOutboundItemDO> items = projectProductOutboundItemMapper.selectListByOutboundId(id);
        Map<String, Object> beforeSnapshot = buildProductOutboundSnapshot(dbOutbound, items);
        requireAffectedRows("deleteProductOutbound.deleteItems",
                projectProductOutboundItemMapper.deleteByOutboundId(id), items.size());
        requireSingleRowWrite("deleteProductOutbound.deleteOutbound", projectProductOutboundMapper.deleteById(id));
        projectCustomIndexService.deleteIndex(ProjectBizTypeConstants.PRODUCT_OUTBOUND, id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .projectId(dbOutbound.getProjectId())
                .actionType("product_outbound_delete")
                .actionName("删除成品出库草稿")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmProductOutbound(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProductOutboundDO snapshot = validateProductOutboundExists(id);
        if (!ObjectUtil.equal(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), snapshot.getStatus())) validateDraft(snapshot);
        projectFulfillmentProgressService.lockProjectForUpdate(snapshot.getProjectId());
        ProjectProductOutboundDO outbound = validateProductOutboundExistsForUpdate(id);
        if (ObjectUtil.notEqual(snapshot.getProjectId(), outbound.getProjectId())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        if (ObjectUtil.equal(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), outbound.getStatus())) {
            List<ProjectProductOutboundItemDO> recorded = projectProductOutboundItemMapper.selectListByOutboundId(id);
            validateItemNotEmpty(recorded);
            fifoReversalService.requireConfirmed(fifoRequest(outbound, recorded, operatorUserId));
            return;
        }
        validateDraft(outbound);
        projectFulfillmentProgressService.validateOutboundReady(outbound.getProjectId());
        List<ProjectProductOutboundItemDO> items = projectProductOutboundItemMapper.selectListByOutboundId(id);
        validateItemNotEmpty(items);
        validateItemWarehouses(items, "成品出库确认");
        if (items.stream().anyMatch(item -> ObjectUtil.notEqual(items.get(0).getWarehouseId(), item.getWarehouseId()))) {
            log.warn("成品出库确认失败：单据明细不属于同一仓库，单据编号={}", id);
            throw exception(WAREHOUSE_PARAMETER_INVALID, "成品出库确认", "单据明细必须属于同一仓库，请核对原单");
        }
        Map<String, Object> beforeSnapshot = buildProductOutboundSnapshot(outbound, items);
        projectFulfillmentProgressService.validateOutboundQuantity(outbound.getProjectId(),
                items.stream().map(ProjectProductOutboundItemDO::getQty).reduce(BigDecimal.ZERO, BigDecimal::add));
        ProjectStockFifoReqDTO request = fifoRequest(outbound, items, operatorUserId);
        fifoReversalService.requireUnposted(request);
        try {
            fifoService.consume(request);
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException error) {
            if (error.getMessage() != null && (error.getMessage().contains("真实批次数量不足") || error.getMessage().contains("所选仓库库存不足"))) {
                throw new cn.iocoder.yudao.framework.common.exception.ServiceException(
                        cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH.getCode(),
                        "成品出库确认失败：所选仓库库存或真实批次数量不足");
            }
            throw error;
        }
        LocalDateTime confirmTime = LocalDateTime.now();
        int updatedRows = projectProductOutboundMapper.updateById(ProjectProductOutboundDO.builder()
                .id(id)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .confirmUserId(operatorUserId)
                .confirmTime(confirmTime)
                .idempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND + ":" + id)
                .build());
        if (updatedRows != 1) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        projectFulfillmentProgressService.reconcileAfterOutbound(outbound.getProjectId(), operatorUserId);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("status", ProjectOutboundStatusEnum.CONFIRMED.getStatus());
        afterSnapshot.put("confirmUserId", operatorUserId);
        afterSnapshot.put("confirmTime", confirmTime);
        afterSnapshot.put("idempotencyKey", ProjectBizTypeConstants.PRODUCT_OUTBOUND + ":" + id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .projectId(outbound.getProjectId())
                .actionType("product_outbound_confirm")
                .actionName("确认成品出库")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    private ProjectStockFifoReqDTO fifoRequest(ProjectProductOutboundDO outbound,
            List<ProjectProductOutboundItemDO> items, Long operator) {
        return ProjectStockFifoReqDTO.builder().bizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND)
                .bizId(outbound.getId()).bizNo(outbound.getOutboundNo()).projectId(outbound.getProjectId()).operatorUserId(operator)
                .lines(items.stream().map(item -> ProjectStockFifoReqDTO.Line.builder().bizItemId(item.getId())
                        .warehouseId(item.getWarehouseId()).materialId(item.getMaterialId()).qty(item.getQty()).build())
                        .collect(Collectors.toList())).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void reverseProductOutbound(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        validateReverseReason(reason);
        ProjectProductOutboundDO snapshot = validateProductOutboundExists(id);
        if (ObjectUtil.equal(ProjectOutboundStatusEnum.REVERSED.getStatus(), snapshot.getStatus())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        if (ObjectUtil.notEqual(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), snapshot.getStatus())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        projectFulfillmentProgressService.lockProjectForUpdate(snapshot.getProjectId());
        ProjectProductOutboundDO outbound = validateProductOutboundExistsForUpdate(id);
        if (ObjectUtil.notEqual(snapshot.getProjectId(), outbound.getProjectId())
                || ObjectUtil.equal(ProjectOutboundStatusEnum.REVERSED.getStatus(), outbound.getStatus())
                || ObjectUtil.notEqual(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), outbound.getStatus())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        List<ProjectProductOutboundItemDO> items = projectProductOutboundItemMapper.selectListByOutboundId(id);
        validateItemNotEmpty(items);
        validateItemWarehouses(items, "成品出库冲销");
        Map<String, Object> beforeSnapshot = buildProductOutboundSnapshot(outbound, items);
        if (!fifoReversalService.restore(fifoRequest(outbound, items, operatorUserId))) {
            for (ProjectProductOutboundItemDO item : items) reverseOutboundProduct(outbound, item, operatorUserId);
        }
        int updatedRows = projectProductOutboundMapper.updateById(ProjectProductOutboundDO.builder()
                .id(id)
                .status(ProjectOutboundStatusEnum.REVERSED.getStatus())
                .reversed(true)
                .reverseReason(reason)
                .build());
        if (updatedRows != 1) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        projectFulfillmentProgressService.reconcileAfterOutbound(outbound.getProjectId(), operatorUserId);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("status", ProjectOutboundStatusEnum.REVERSED.getStatus());
        afterSnapshot.put("reversed", true);
        afterSnapshot.put("reverseReason", reason);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .projectId(outbound.getProjectId())
                .actionType("product_outbound_reverse")
                .actionName("冲销成品出库")
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    private void reverseOutboundProduct(ProjectProductOutboundDO outbound, ProjectProductOutboundItemDO item, Long operatorUserId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(item.getMaterialId());
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
        projectStockBalanceService.increaseStock(ProjectStockAdjustReqDTO.builder()
                .materialId(item.getMaterialId())
                .projectId(outbound.getProjectId())
                .bizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND)
                .bizNo(outbound.getOutboundNo())
                .bizId(outbound.getId())
                .bizItemId(item.getId())
                .warehouseCode(item.getWarehouseCode())
                .warehouseName(item.getWarehouseName())
                .unit(item.getUnit())
                .qty(defaultDecimal(item.getQty()))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .idempotencyKey(buildReverseStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND,
                        outbound.getId(), item))
                .reverseFlag(true)
                .operatorUserId(operatorUserId)
                .reverseSourceIdempotencyKey(buildStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND,
                        outbound.getId(), item))
                .build());
    }

    private List<ProjectProductOutboundItemDO> buildItemList(Long outboundId,
            List<ProjectProductOutboundSaveReqVO.Item> items, Long currentWarehouseId,
            Map<Long, ProjectProductOutboundItemDO> originals) {
        return items.stream().map(item -> {
            String node = "成品出库明细保存";
            ProjectProductOutboundItemDO original = ProjectProductDraftRows.takeOriginal(originals, item.getId(), node);
            validateCurrentWarehouseMatch(item.getWarehouseId(), currentWarehouseId, node);
            ProjectWarehouseDO warehouse = warehouseService.requireAvailable(item.getWarehouseId(), node);
            ProjectMaterialDO material = validateMaterialExists(item.getMaterialId());
            BigDecimal savedPrice = original == null ? material.getReferencePrice() : original.getUnitPrice();
            BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), savedPrice);
            BigDecimal taxRate = ProjectTaxMoney.resolveRate(original == null ? null : original.getTaxRate(),
                    item.getTaxRate(), node);
            BigDecimal amount = calculateAmount(item.getQty(), unitPrice);
            ProjectProductOutboundItemDO itemDO = BeanUtils.toBean(item, ProjectProductOutboundItemDO.class);
            itemDO.setId(original == null ? null : original.getId());
            itemDO.setOutboundId(outboundId);
            itemDO.setWarehouseId(warehouse.getId());
            itemDO.setWarehouseCode(warehouse.getCode());
            itemDO.setWarehouseName(warehouse.getName());
            itemDO.setUnitPrice(unitPrice);
            itemDO.setAmount(amount);
            itemDO.setTaxRate(taxRate);
            itemDO.setNetUnitPrice(ProjectTaxMoney.net(unitPrice, taxRate));
            itemDO.setNetAmount(ProjectTaxMoney.net(amount, taxRate));
            return itemDO;
        }).collect(Collectors.toList());
    }

    private ProjectWarehouseDO requireCurrentWarehouse(String warehouseId, String node) {
        if (StrUtil.isBlank(warehouseId)) {
            log.warn("{}失败：未选择当前仓库", node);
            throw exception(WAREHOUSE_PARAMETER_INVALID, node, "请选择当前仓库");
        }
        Long currentWarehouseId;
        try {
            currentWarehouseId = Long.valueOf(warehouseId);
        } catch (NumberFormatException ex) {
            log.warn("{}失败：当前仓库编号格式不正确", node);
            throw exception(WAREHOUSE_PARAMETER_INVALID, node, "当前仓库编号格式不正确");
        }
        return warehouseService.requireAvailable(currentWarehouseId, node);
    }

    private void validateCurrentWarehouseMatch(Long warehouseId, Long currentWarehouseId, String node) {
        if (ObjectUtil.notEqual(warehouseId, currentWarehouseId)) {
            log.warn("{}失败：明细仓库与当前仓库不一致", node);
            throw exception(WAREHOUSE_PARAMETER_INVALID, node, "明细仓库与当前仓库不一致，请核对原单");
        }
    }

    private void validateItemWarehouses(List<ProjectProductOutboundItemDO> items, String node) {
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                items.stream().map(ProjectProductOutboundItemDO::getWarehouseId).collect(Collectors.toList()), node);
        for (int index = 0; index < items.size(); index++) {
            ProjectProductOutboundItemDO item = items.get(index);
            String itemNode = node + "第" + (index + 1) + "行";
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            if (!ObjectUtil.equal(warehouse.getCode(), item.getWarehouseCode())) {
                log.warn("{}失败：明细仓库标识不一致，明细编号={}", itemNode, item.getId());
                throw exception(WAREHOUSE_PARAMETER_INVALID, itemNode, "明细仓库标识不一致，请重新核对单据");
            }
        }
    }

    private void insertItems(String operation, List<ProjectProductOutboundItemDO> items) {
        for (ProjectProductOutboundItemDO item : items) {
            requireSingleRowWrite(operation, projectProductOutboundItemMapper.insert(item));
        }
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        requireAffectedRows(operation, actualRows, 1);
    }

    private void requireAffectedRows(String operation, int actualRows, int expectedRows) {
        if (actualRows != expectedRows) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
        }
    }

    private void validateOutboundNoUnique(Long id, String outboundNo) {
        ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectByOutboundNo(outboundNo);
        if (outbound == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(outbound.getId(), id)) {
            throw exception(PRODUCT_OUTBOUND_NO_DUPLICATE);
        }
    }

    private void validateDraft(ProjectProductOutboundDO outbound) {
        if (ObjectUtil.notEqual(ProjectOutboundStatusEnum.DRAFT.getStatus(), outbound.getStatus())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateReverseReason(String reason) {
        if (StrUtil.isBlank(reason) || reason.codePointCount(0, reason.length()) > MAX_REASON_LENGTH) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
    }

    private Map<String, Object> buildProductOutboundSnapshot(ProjectProductOutboundDO outbound,
            List<ProjectProductOutboundItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", outbound.getId());
        snapshot.put("outboundNo", outbound.getOutboundNo());
        snapshot.put("projectId", outbound.getProjectId());
        snapshot.put("customerName", outbound.getCustomerName());
        snapshot.put("outboundDate", outbound.getOutboundDate());
        snapshot.put("vehicleNo", outbound.getVehicleNo());
        snapshot.put("warehouseCode", outbound.getWarehouseCode());
        snapshot.put("warehouseName", outbound.getWarehouseName());
        snapshot.put("totalQty", outbound.getTotalQty());
        snapshot.put("status", outbound.getStatus());
        snapshot.put("confirmUserId", outbound.getConfirmUserId());
        snapshot.put("confirmTime", outbound.getConfirmTime());
        snapshot.put("reversed", outbound.getReversed());
        snapshot.put("reverseSourceId", outbound.getReverseSourceId());
        snapshot.put("reverseReason", outbound.getReverseReason());
        snapshot.put("idempotencyKey", outbound.getIdempotencyKey());
        snapshot.put("signoffStatus", outbound.getSignoffStatus());
        snapshot.put("signoffTime", outbound.getSignoffTime());
        snapshot.put("warrantyStartDate", outbound.getWarrantyStartDate());
        snapshot.put("warrantyEndDate", outbound.getWarrantyEndDate());
        snapshot.put("customData", outbound.getCustomData());
        snapshot.put("remark", outbound.getRemark());
        List<ProjectProductOutboundItemDO> snapshotItems = items != null ? items : Collections.emptyList();
        snapshot.put("items", snapshotItems.stream()
                .map(this::buildProductOutboundItemSnapshot)
                .collect(Collectors.toList()));
        return snapshot;
    }

    private Map<String, Object> buildProductOutboundItemSnapshot(ProjectProductOutboundItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("outboundId", item.getOutboundId());
        snapshot.put("materialId", item.getMaterialId());
        snapshot.put("warehouseId", item.getWarehouseId());
        snapshot.put("warehouseCode", item.getWarehouseCode());
        snapshot.put("warehouseName", item.getWarehouseName());
        snapshot.put("productName", item.getProductName());
        snapshot.put("specModel", item.getSpecModel());
        snapshot.put("unit", item.getUnit());
        snapshot.put("qty", item.getQty());
        snapshot.put("unitPrice", item.getUnitPrice());
        snapshot.put("amount", item.getAmount());
        snapshot.put("taxRate", item.getTaxRate());
        snapshot.put("netUnitPrice", item.getNetUnitPrice());
        snapshot.put("netAmount", item.getNetAmount());
        snapshot.put("remark", item.getRemark());
        return snapshot;
    }

    private void validateItemNotEmpty(List<?> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(PRODUCT_OUTBOUND_ITEM_EMPTY);
        }
    }

    private ProjectMaterialDO validateMaterialExists(Long materialId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(materialId);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    private ProjectProductOutboundDO validateProductOutboundExists(Long id) {
        ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectById(id);
        if (outbound == null) {
            throw exception(PRODUCT_OUTBOUND_NOT_EXISTS);
        }
        return outbound;
    }

    private ProjectProductOutboundDO validateProductOutboundExistsForUpdate(Long id) {
        ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectByIdForUpdate(id);
        if (outbound == null) {
            throw exception(PRODUCT_OUTBOUND_NOT_EXISTS);
        }
        return outbound;
    }

    private BigDecimal calculateAmount(BigDecimal qty, BigDecimal unitPrice) {
        return defaultDecimal(qty).multiply(defaultDecimal(unitPrice)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultUnitPrice(BigDecimal unitPrice, BigDecimal referencePrice) {
        return (unitPrice != null ? unitPrice : defaultDecimal(referencePrice)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultAmount(BigDecimal amount, BigDecimal qty, BigDecimal unitPrice) {
        if (amount != null) {
            return amount;
        }
        return calculateAmount(qty, unitPrice);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal sumQty(List<ProjectProductOutboundSaveReqVO.Item> items) {
        return items.stream()
                .map(ProjectProductOutboundSaveReqVO.Item::getQty)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String buildStockIdempotencyKey(String bizType, Long bizId, ProjectProductOutboundItemDO item) {
        Long itemScope = item.getId() != null ? item.getId() : item.getMaterialId();
        return bizType + ":" + bizId + ":" + itemScope;
    }

    private String buildReverseStockIdempotencyKey(String bizType, Long bizId, ProjectProductOutboundItemDO item) {
        Long itemScope = item.getId() != null ? item.getId() : item.getMaterialId();
        return "reverse:" + bizType + ":" + bizId + ":" + itemScope;
    }

    @Override
    public ProjectProductOutboundDO getProductOutbound(Long id) {
        return projectProductOutboundMapper.selectById(id);
    }

    @Override
    public ProjectProductOutboundDO validateProductOutbound(Long id) {
        return validateProductOutboundExists(id);
    }

    @Override
    public List<ProjectProductOutboundItemDO> getProductOutboundItemList(Long outboundId) {
        return projectProductOutboundItemMapper.selectListByOutboundId(outboundId);
    }

    @Override
    public PageResult<ProjectProductOutboundDO> getProductOutboundPage(ProjectProductOutboundPageReqVO pageReqVO) {
        return projectProductOutboundMapper.selectPage(pageReqVO);
    }

}
