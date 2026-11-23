package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_PARAMETER_INVALID;

@Service
@Validated
@Slf4j
public class ProjectProductInboundServiceImpl implements ProjectProductInboundService {

    private static final String OPERATION_LOG_OBJECT_CODE = "project_product_inbound";
    private static final int MAX_REASON_LENGTH = 500;
    private static final BigDecimal MAX_DECIMAL_18_4_EXCLUSIVE = new BigDecimal("100000000000000");

    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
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
    @Resource
    private ProjectStockInboundBatchService inboundBatchService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProductInbound(ProjectProductInboundSaveReqVO createReqVO) {
        projectFulfillmentProgressService.lockProjectForUpdate(createReqVO.getProjectId());
        validateInboundNoUnique(null, createReqVO.getInboundNo());
        validateInboundItems(createReqVO.getItems());
        Long currentWarehouseId = requireCurrentWarehouse(createReqVO.getWarehouseId(), "验收入库保存").getId();
        List<ProjectProductInboundItemDO> items = buildItemList(null, createReqVO.getItems(), currentWarehouseId, null);
        ProjectProductInboundDO inbound = BeanUtils.toBean(createReqVO, ProjectProductInboundDO.class);
        inbound.setStatus(ProjectInboundStatusEnum.DRAFT.getStatus());
        inbound.setWarehouseCode(null);
        inbound.setWarehouseName(null);
        inbound.setTotalQty(sumQty(createReqVO.getItems()));
        requireSingleRowWrite("createProductInbound.insertInbound", projectProductInboundMapper.insert(inbound));
        items.forEach(item -> item.setInboundId(inbound.getId()));
        insertItems("createProductInbound.insertItems", items);
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.PRODUCT_INBOUND, inbound.getId(),
                createReqVO.getCustomData());
        return inbound.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProductInbound(ProjectProductInboundSaveReqVO updateReqVO) {
        ProjectProductInboundDO dbInbound = validateProductInboundExistsForUpdate(updateReqVO.getId());
        projectFulfillmentProgressService.lockProjectForUpdate(updateReqVO.getProjectId());
        validateDraft(dbInbound);
        validateInboundNoUnique(updateReqVO.getId(), updateReqVO.getInboundNo());
        validateInboundItems(updateReqVO.getItems());
        Long currentWarehouseId = requireCurrentWarehouse(updateReqVO.getWarehouseId(), "验收入库编辑").getId();
        List<ProjectProductInboundItemDO> oldItems =
                projectProductInboundItemMapper.selectListByInboundId(updateReqVO.getId());
        validateItemNotEmpty(oldItems);
        for (ProjectProductInboundItemDO oldItem : oldItems) {
            validateCurrentWarehouseMatch(oldItem.getWarehouseId(), currentWarehouseId, "验收入库编辑原单");
        }
        validateItemWarehouses(oldItems, "验收入库编辑原单");
        boolean hasSubmittedIds = updateReqVO.getItems().stream().anyMatch(item -> item.getId() != null);
        Map<Long, ProjectProductInboundItemDO> remaining = ProjectProductDraftRows.originals(oldItems,
                ProjectProductInboundItemDO::getId, ProjectProductInboundItemDO::getTaxRate, hasSubmittedIds, "验收入库明细保存");
        List<ProjectProductInboundItemDO> items = buildItemList(updateReqVO.getId(), updateReqVO.getItems(),
                currentWarehouseId, remaining);
        ProjectProductInboundDO updateObj = BeanUtils.toBean(updateReqVO, ProjectProductInboundDO.class);
        updateObj.setStatus(dbInbound.getStatus());
        updateObj.setWarehouseCode(null);
        updateObj.setWarehouseName(null);
        updateObj.setTotalQty(sumQty(updateReqVO.getItems()));
        requireSingleRowWrite("updateProductInbound.updateInbound",
                projectProductInboundMapper.update(updateObj, new LambdaUpdateWrapper<ProjectProductInboundDO>()
                        .eq(ProjectProductInboundDO::getId, updateObj.getId())
                        .set(ProjectProductInboundDO::getWarehouseCode, null)
                        .set(ProjectProductInboundDO::getWarehouseName, null)));
        if (!hasSubmittedIds) {
            requireAffectedRows("updateProductInbound.deleteItems",
                    projectProductInboundItemMapper.deleteByInboundId(updateReqVO.getId()), oldItems.size());
            insertItems("updateProductInbound.insertItems", items);
        } else {
            for (Long removedId : remaining.keySet()) {
                requireSingleRowWrite("updateProductInbound.deleteItems", projectProductInboundItemMapper.deleteById(removedId));
            }
            for (ProjectProductInboundItemDO item : items) {
                if (item.getId() == null) {
                    requireSingleRowWrite("updateProductInbound.insertItems", projectProductInboundItemMapper.insert(item));
                } else {
                    requireSingleRowWrite("updateProductInbound.updateItems", projectProductInboundItemMapper.updateById(item));
                }
            }
        }
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.PRODUCT_INBOUND, updateReqVO.getId(),
                updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProductInbound(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProductInboundDO dbInbound = validateProductInboundExistsForUpdate(id);
        validateDraft(dbInbound);
        List<ProjectProductInboundItemDO> items = projectProductInboundItemMapper.selectListByInboundId(id);
        Map<String, Object> beforeSnapshot = buildInboundSnapshot(dbInbound, items);
        requireAffectedRows("deleteProductInbound.deleteItems",
                projectProductInboundItemMapper.deleteByInboundId(id), items.size());
        requireSingleRowWrite("deleteProductInbound.deleteInbound", projectProductInboundMapper.deleteById(id));
        projectCustomIndexService.deleteIndex(ProjectBizTypeConstants.PRODUCT_INBOUND, id);
        createOperationLog(dbInbound, operatorUserId, "product_inbound_delete", "删除成品入库草稿",
                null, beforeSnapshot, Collections.singletonMap("deleted", true));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmProductInbound(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProductInboundDO snapshot = validateProductInboundExists(id);
        if (ObjectUtil.notEqual(ProjectInboundStatusEnum.CONFIRMED.getStatus(), snapshot.getStatus())) validateDraft(snapshot);
        projectFulfillmentProgressService.lockProjectForUpdate(snapshot.getProjectId());
        ProjectProductInboundDO inbound = validateProductInboundExistsForUpdate(id);
        if (ObjectUtil.notEqual(snapshot.getProjectId(), inbound.getProjectId())) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        if (ObjectUtil.equal(ProjectInboundStatusEnum.CONFIRMED.getStatus(), inbound.getStatus())) {
            List<ProjectProductInboundItemDO> existingItems = projectProductInboundItemMapper.selectListByInboundId(id);
            validateItemNotEmpty(existingItems);
            inboundBatchService.requireExistingForInbound(ProjectBizTypeConstants.PRODUCT_INBOUND, id,
                    existingItems.get(0).getWarehouseId());
            return;
        }
        validateDraft(inbound);
        List<ProjectProductInboundItemDO> items = projectProductInboundItemMapper.selectListByInboundId(id);
        validateItemNotEmpty(items);
        projectFulfillmentProgressService.validateInboundReady(inbound.getProjectId(), items);
        validateItemWarehouses(items, "验收入库确认");
        for (ProjectProductInboundItemDO item : items) {
            validateCurrentWarehouseMatch(item.getWarehouseId(), items.get(0).getWarehouseId(), "验收入库确认");
            validateUnitPrice(item.getUnitPrice());
            if (item.getAmount() == null || item.getQty().multiply(item.getUnitPrice()).compareTo(item.getAmount()) != 0) {
                throw inboundPriceFailure("原明细金额与数量乘单价不一致，请核对原单精度");
            }
        }
        // 先持全部物料锁，再写任何库存流水；同仓各单采用稳定物料顺序。
        items.sort(Comparator.comparing(ProjectProductInboundItemDO::getMaterialId).thenComparing(ProjectProductInboundItemDO::getId));
        for (Long materialId : items.stream().map(ProjectProductInboundItemDO::getMaterialId).distinct().collect(Collectors.toList())) {
            if (projectMaterialMapper.selectByIdForUpdate(materialId) == null) throw exception(MATERIAL_NOT_EXISTS);
        }
        Map<String, Object> beforeSnapshot = buildInboundSnapshot(inbound, items);
        for (ProjectProductInboundItemDO item : items) {
            inboundProduct(inbound, item, operatorUserId);
        }
        LocalDateTime confirmTime = LocalDateTime.now();
        String idempotencyKey = ProjectBizTypeConstants.PRODUCT_INBOUND + ":" + id;
        int updatedRows = projectProductInboundMapper.updateById(ProjectProductInboundDO.builder()
                .id(id)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .confirmUserId(operatorUserId)
                .confirmTime(confirmTime)
                .idempotencyKey(idempotencyKey)
                .build());
        if (updatedRows != 1) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        inboundBatchService.createForNewlyConfirmedInbound(ProjectBizTypeConstants.PRODUCT_INBOUND, id,
                items.get(0).getWarehouseId());
        projectFulfillmentProgressService.reconcileAfterInbound(inbound.getProjectId(), operatorUserId);
        Map<String, Object> afterSnapshot = buildInboundSnapshot(inbound, items);
        afterSnapshot.put("status", ProjectInboundStatusEnum.CONFIRMED.getStatus());
        afterSnapshot.put("confirmUserId", operatorUserId);
        afterSnapshot.put("confirmTime", confirmTime);
        afterSnapshot.put("idempotencyKey", idempotencyKey);
        createOperationLog(inbound, operatorUserId, "product_inbound_confirm", "确认成品入库",
                null, beforeSnapshot, afterSnapshot);
    }

    private void inboundProduct(ProjectProductInboundDO inbound, ProjectProductInboundItemDO item, Long operatorUserId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(item.getMaterialId());
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
        projectStockBalanceService.increaseStock(ProjectStockAdjustReqDTO.builder()
                .materialId(item.getMaterialId())
                .projectId(inbound.getProjectId())
                .bizType(ProjectBizTypeConstants.PRODUCT_INBOUND)
                .bizNo(inbound.getInboundNo())
                .bizId(inbound.getId())
                .bizItemId(item.getId())
                .warehouseCode(item.getWarehouseCode())
                .warehouseName(item.getWarehouseName())
                .unit(item.getUnit())
                .qty(defaultDecimal(item.getQty()))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .taxRate(item.getTaxRate())
                .netUnitPrice(item.getNetUnitPrice())
                .netAmount(stockNetAmount(item))
                .operatorUserId(operatorUserId)
                .idempotencyKey(buildStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_INBOUND, inbound.getId(),
                        item))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseProductInbound(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        if (StrUtil.isBlank(reason) || reason.codePointCount(0, reason.length()) > MAX_REASON_LENGTH) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        ProjectProductInboundDO snapshot = validateProductInboundExists(id);
        if (ObjectUtil.equal(ProjectInboundStatusEnum.REVERSED.getStatus(), snapshot.getStatus())) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        if (ObjectUtil.notEqual(ProjectInboundStatusEnum.CONFIRMED.getStatus(), snapshot.getStatus())) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        projectFulfillmentProgressService.lockProjectForUpdate(snapshot.getProjectId());
        ProjectProductInboundDO inbound = validateProductInboundExistsForUpdate(id);
        if (ObjectUtil.notEqual(snapshot.getProjectId(), inbound.getProjectId())
                || ObjectUtil.equal(ProjectInboundStatusEnum.REVERSED.getStatus(), inbound.getStatus())
                || ObjectUtil.notEqual(ProjectInboundStatusEnum.CONFIRMED.getStatus(), inbound.getStatus())) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        List<ProjectProductInboundItemDO> items = projectProductInboundItemMapper.selectListByInboundId(id);
        validateItemNotEmpty(items);
        validateItemWarehouses(items, "验收入库冲销");
        Map<String, Object> beforeSnapshot = buildInboundSnapshot(inbound, items);
        for (ProjectProductInboundItemDO item : items) {
            reverseInboundProduct(inbound, item, operatorUserId);
        }
        int updatedRows = projectProductInboundMapper.updateById(ProjectProductInboundDO.builder()
                .id(id)
                .status(ProjectInboundStatusEnum.REVERSED.getStatus())
                .reversed(true)
                .reverseReason(reason)
                .build());
        if (updatedRows != 1) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
        projectFulfillmentProgressService.reconcileAfterInbound(inbound.getProjectId(), operatorUserId);
        Map<String, Object> afterSnapshot = buildInboundSnapshot(inbound, items);
        afterSnapshot.put("status", ProjectInboundStatusEnum.REVERSED.getStatus());
        afterSnapshot.put("reversed", true);
        afterSnapshot.put("reverseReason", reason);
        createOperationLog(inbound, operatorUserId, "product_inbound_reverse", "冲销成品入库",
                reason, beforeSnapshot, afterSnapshot);
    }

    private void reverseInboundProduct(ProjectProductInboundDO inbound, ProjectProductInboundItemDO item,
            Long operatorUserId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(item.getMaterialId());
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
        projectStockBalanceService.decreaseStock(ProjectStockAdjustReqDTO.builder()
                .materialId(item.getMaterialId())
                .projectId(inbound.getProjectId())
                .bizType(ProjectBizTypeConstants.PRODUCT_INBOUND)
                .bizNo(inbound.getInboundNo())
                .bizId(inbound.getId())
                .bizItemId(item.getId())
                .warehouseCode(item.getWarehouseCode())
                .warehouseName(item.getWarehouseName())
                .unit(item.getUnit())
                .qty(defaultDecimal(item.getQty()))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .taxRate(item.getTaxRate())
                .netUnitPrice(item.getNetUnitPrice())
                .netAmount(stockNetAmount(item))
                .idempotencyKey(buildReverseStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_INBOUND,
                        inbound.getId(), item))
                .reverseFlag(true)
                .operatorUserId(operatorUserId)
                .reverseSourceIdempotencyKey(buildStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_INBOUND,
                        inbound.getId(), item))
                .build());
    }

    private List<ProjectProductInboundItemDO> buildItemList(Long inboundId,
            List<ProjectProductInboundSaveReqVO.Item> items, Long currentWarehouseId,
            Map<Long, ProjectProductInboundItemDO> originals) {
        return items.stream().map(item -> {
            String node = "验收入库明细保存";
            ProjectProductInboundItemDO original = ProjectProductDraftRows.takeOriginal(originals, item.getId(), node);
            validateCurrentWarehouseMatch(item.getWarehouseId(), currentWarehouseId, node);
            ProjectWarehouseDO warehouse = warehouseService.requireAvailable(item.getWarehouseId(), node);
            ProjectMaterialDO material = validateMaterialExists(item.getMaterialId());
            BigDecimal submittedRate = item.getTaxRate();
            BigDecimal storedRate = original == null ? null : original.getTaxRate();
            BigDecimal unitPrice = item.getUnitPrice();
            if (Boolean.TRUE.equals(item.getReferencePriceSelected())) {
                BigDecimal referencePrice = material.getReferencePrice();
                if (referencePrice == null) {
                    throw inboundPriceFailure("物料参考价不存在，请重新选择物料或填写本行单价");
                }
                if (unitPrice != null && unitPrice.compareTo(referencePrice) != 0) {
                    throw inboundPriceFailure("参考单价与物料档案不一致，请重新选择物料");
                }
                unitPrice = referencePrice;
                BigDecimal referenceRate = ProjectTaxMoney.rate(material.getTaxRate(), node);
                if (submittedRate != null && ProjectTaxMoney.rate(submittedRate, node).compareTo(referenceRate) != 0) {
                    throw inboundPriceFailure("参考税率与物料档案不一致，请重新选择物料");
                }
                submittedRate = referenceRate;
            } else if (unitPrice == null) {
                unitPrice = original == null ? material.getReferencePrice() : original.getUnitPrice();
                if (original == null && unitPrice != null && submittedRate == null) {
                    submittedRate = material.getTaxRate();
                }
                unitPrice = defaultDecimal(unitPrice);
            }
            BigDecimal taxRate = ProjectTaxMoney.resolveRate(storedRate, submittedRate, node);
            validateUnitPrice(unitPrice);
            BigDecimal amount = calculateAmount(item.getQty(), unitPrice);
            ProjectProductInboundItemDO itemDO = BeanUtils.toBean(item, ProjectProductInboundItemDO.class);
            itemDO.setId(original == null ? null : original.getId());
            itemDO.setInboundId(inboundId);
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

    private void validateItemWarehouses(List<ProjectProductInboundItemDO> items, String node) {
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                items.stream().map(ProjectProductInboundItemDO::getWarehouseId).collect(Collectors.toList()), node);
        for (int index = 0; index < items.size(); index++) {
            ProjectProductInboundItemDO item = items.get(index);
            String itemNode = node + "第" + (index + 1) + "行";
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            if (!ObjectUtil.equal(warehouse.getCode(), item.getWarehouseCode())) {
                log.warn("{}失败：明细仓库标识不一致，明细编号={}", itemNode, item.getId());
                throw exception(WAREHOUSE_PARAMETER_INVALID, itemNode, "明细仓库标识不一致，请重新核对单据");
            }
        }
    }

    private void insertItems(String operation, List<ProjectProductInboundItemDO> items) {
        for (ProjectProductInboundItemDO item : items) {
            requireSingleRowWrite(operation, projectProductInboundItemMapper.insert(item));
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

    private void validateInboundNoUnique(Long id, String inboundNo) {
        ProjectProductInboundDO inbound = projectProductInboundMapper.selectByInboundNo(inboundNo);
        if (inbound == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(inbound.getId(), id)) {
            throw exception(PRODUCT_INBOUND_NO_DUPLICATE);
        }
    }

    private void validateDraft(ProjectProductInboundDO inbound) {
        if (ObjectUtil.notEqual(ProjectInboundStatusEnum.DRAFT.getStatus(), inbound.getStatus())) {
            throw exception(PRODUCT_INBOUND_STATUS_INVALID);
        }
    }

    private void validateItemNotEmpty(List<?> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(PRODUCT_INBOUND_ITEM_EMPTY);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private Map<String, Object> buildInboundSnapshot(ProjectProductInboundDO inbound,
            List<ProjectProductInboundItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", inbound.getId());
        snapshot.put("inboundNo", inbound.getInboundNo());
        snapshot.put("projectId", inbound.getProjectId());
        snapshot.put("deliveryUnit", inbound.getDeliveryUnit());
        snapshot.put("inboundDate", inbound.getInboundDate());
        snapshot.put("warehouseCode", inbound.getWarehouseCode());
        snapshot.put("warehouseName", inbound.getWarehouseName());
        snapshot.put("totalQty", inbound.getTotalQty());
        snapshot.put("status", inbound.getStatus());
        snapshot.put("confirmUserId", inbound.getConfirmUserId());
        snapshot.put("confirmTime", inbound.getConfirmTime());
        snapshot.put("reversed", inbound.getReversed());
        snapshot.put("reverseSourceId", inbound.getReverseSourceId());
        snapshot.put("reverseReason", inbound.getReverseReason());
        snapshot.put("idempotencyKey", inbound.getIdempotencyKey());
        snapshot.put("customData", inbound.getCustomData());
        snapshot.put("remark", inbound.getRemark());
        snapshot.put("items", items.stream().map(this::buildInboundItemSnapshot).collect(Collectors.toList()));
        return snapshot;
    }

    private Map<String, Object> buildInboundItemSnapshot(ProjectProductInboundItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("inboundId", item.getInboundId());
        snapshot.put("acceptanceRecordId", item.getAcceptanceRecordId());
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

    private void createOperationLog(ProjectProductInboundDO inbound, Long operatorUserId, String actionType,
            String actionName, String reason, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OPERATION_LOG_OBJECT_CODE)
                .bizId(inbound.getId())
                .projectId(inbound.getProjectId())
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    private void validateInboundItems(List<ProjectProductInboundSaveReqVO.Item> items) {
        validateItemNotEmpty(items);
        for (ProjectProductInboundSaveReqVO.Item item : items) {
            if (item == null || !isPositiveDecimal18Scale4(item.getQty())) {
                throw exception(PRODUCT_INBOUND_QUANTITY_INVALID);
            }
            if (item.getAcceptanceRecordId() == null) {
                throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
            }
        }
    }

    private ProjectMaterialDO validateMaterialExists(Long materialId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(materialId);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    private ProjectProductInboundDO validateProductInboundExists(Long id) {
        ProjectProductInboundDO inbound = projectProductInboundMapper.selectById(id);
        if (inbound == null) {
            throw exception(PRODUCT_INBOUND_NOT_EXISTS);
        }
        return inbound;
    }

    private ProjectProductInboundDO validateProductInboundExistsForUpdate(Long id) {
        ProjectProductInboundDO inbound = projectProductInboundMapper.selectByIdForUpdate(id);
        if (inbound == null) {
            throw exception(PRODUCT_INBOUND_NOT_EXISTS);
        }
        return inbound;
    }

    private boolean isPositiveDecimal18Scale4(BigDecimal quantity) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0
                || quantity.compareTo(MAX_DECIMAL_18_4_EXCLUSIVE) >= 0) {
            return false;
        }
        try {
            quantity.setScale(4, RoundingMode.UNNECESSARY);
            return true;
        } catch (ArithmeticException ex) {
            return false;
        }
    }

    private BigDecimal calculateAmount(BigDecimal qty, BigDecimal unitPrice) {
        return defaultDecimal(qty).multiply(defaultDecimal(unitPrice));
    }

    private BigDecimal stockNetAmount(ProjectProductInboundItemDO item) {
        return item.getNetUnitPrice() == null ? null : item.getQty().multiply(item.getNetUnitPrice());
    }

    private void validateUnitPrice(BigDecimal price) {
        if (price == null || price.signum() < 0 || price.scale() > 8
                || price.compareTo(new BigDecimal("10000000000000000")) >= 0) {
            throw inboundPriceFailure("单价必须非负，最多16位整数和8位小数");
        }
    }

    private ServiceException inboundPriceFailure(String reason) {
        log.warn("验收入库计价失败：{}", reason);
        return new ServiceException(400, "验收入库计价失败：" + reason);
    }

    private BigDecimal defaultUnitPrice(BigDecimal unitPrice, BigDecimal referencePrice) {
        return unitPrice != null ? unitPrice : defaultDecimal(referencePrice);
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

    private BigDecimal sumQty(List<ProjectProductInboundSaveReqVO.Item> items) {
        return items.stream()
                .map(ProjectProductInboundSaveReqVO.Item::getQty)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String buildStockIdempotencyKey(String bizType, Long bizId, ProjectProductInboundItemDO item) {
        Long itemScope = item.getId() != null ? item.getId() : item.getMaterialId();
        return bizType + ":" + bizId + ":" + itemScope;
    }

    private String buildReverseStockIdempotencyKey(String bizType, Long bizId, ProjectProductInboundItemDO item) {
        Long itemScope = item.getId() != null ? item.getId() : item.getMaterialId();
        return "reverse:" + bizType + ":" + bizId + ":" + itemScope;
    }

    @Override
    public ProjectProductInboundDO getProductInbound(Long id) {
        return projectProductInboundMapper.selectById(id);
    }

    @Override
    public ProjectProductInboundDO validateProductInbound(Long id) {
        return validateProductInboundExists(id);
    }

    @Override
    public List<ProjectProductInboundItemDO> getProductInboundItemList(Long inboundId) {
        return projectProductInboundItemMapper.selectListByInboundId(inboundId);
    }

    @Override
    public PageResult<ProjectProductInboundDO> getProductInboundPage(ProjectProductInboundPageReqVO pageReqVO) {
        return projectProductInboundMapper.selectPage(pageReqVO);
    }

}
