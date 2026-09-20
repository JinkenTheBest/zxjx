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
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

@Service
@Validated
public class ProjectProductOutboundServiceImpl implements ProjectProductOutboundService {

    private static final String DEFAULT_WAREHOUSE_CODE = "default";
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProductOutbound(ProjectProductOutboundSaveReqVO createReqVO) {
        projectFulfillmentProgressService.lockProjectForUpdate(createReqVO.getProjectId());
        validateOutboundNoUnique(null, createReqVO.getOutboundNo());
        validateItemNotEmpty(createReqVO.getItems());
        ProjectProductOutboundDO outbound = BeanUtils.toBean(createReqVO, ProjectProductOutboundDO.class);
        outbound.setStatus(ProjectOutboundStatusEnum.DRAFT.getStatus());
        outbound.setWarehouseCode(normalizeWarehouseCode(outbound.getWarehouseCode()));
        outbound.setTotalQty(sumQty(createReqVO.getItems()));
        projectFulfillmentProgressService.validateOutboundQuantity(outbound.getProjectId(), outbound.getTotalQty());
        requireSingleRowWrite("createProductOutbound.insertOutbound", projectProductOutboundMapper.insert(outbound));
        insertItems("createProductOutbound.insertItems",
                buildItemList(outbound.getId(), createReqVO.getItems()));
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
        ProjectProductOutboundDO updateObj = BeanUtils.toBean(updateReqVO, ProjectProductOutboundDO.class);
        updateObj.setStatus(dbOutbound.getStatus());
        updateObj.setWarehouseCode(normalizeWarehouseCode(updateObj.getWarehouseCode()));
        updateObj.setTotalQty(sumQty(updateReqVO.getItems()));
        projectFulfillmentProgressService.validateOutboundQuantity(updateObj.getProjectId(), updateObj.getTotalQty());
        requireSingleRowWrite("updateProductOutbound.updateOutbound",
                projectProductOutboundMapper.updateById(updateObj));
        List<ProjectProductOutboundItemDO> oldItems =
                projectProductOutboundItemMapper.selectListByOutboundId(updateReqVO.getId());
        requireAffectedRows("updateProductOutbound.deleteItems",
                projectProductOutboundItemMapper.deleteByOutboundId(updateReqVO.getId()), oldItems.size());
        insertItems("updateProductOutbound.insertItems",
                buildItemList(updateReqVO.getId(), updateReqVO.getItems()));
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
    @Transactional(rollbackFor = Exception.class)
    public void confirmProductOutbound(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProductOutboundDO snapshot = validateProductOutboundExists(id);
        if (ObjectUtil.equal(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), snapshot.getStatus())) {
            return;
        }
        validateDraft(snapshot);
        projectFulfillmentProgressService.lockProjectForUpdate(snapshot.getProjectId());
        ProjectProductOutboundDO outbound = validateProductOutboundExistsForUpdate(id);
        if (ObjectUtil.notEqual(snapshot.getProjectId(), outbound.getProjectId())) {
            throw exception(PRODUCT_OUTBOUND_STATUS_INVALID);
        }
        if (ObjectUtil.equal(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), outbound.getStatus())) {
            return;
        }
        validateDraft(outbound);
        projectFulfillmentProgressService.validateOutboundReady(outbound.getProjectId());
        List<ProjectProductOutboundItemDO> items = projectProductOutboundItemMapper.selectListByOutboundId(id);
        validateItemNotEmpty(items);
        Map<String, Object> beforeSnapshot = buildProductOutboundSnapshot(outbound, items);
        projectFulfillmentProgressService.validateOutboundQuantity(outbound.getProjectId(),
                items.stream().map(ProjectProductOutboundItemDO::getQty).reduce(BigDecimal.ZERO, BigDecimal::add));
        for (ProjectProductOutboundItemDO item : items) {
            outboundProduct(outbound, item);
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

    private void outboundProduct(ProjectProductOutboundDO outbound, ProjectProductOutboundItemDO item) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(item.getMaterialId());
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
        projectStockBalanceService.decreaseStock(ProjectStockAdjustReqDTO.builder()
                .materialId(item.getMaterialId())
                .projectId(outbound.getProjectId())
                .bizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND)
                .bizNo(outbound.getOutboundNo())
                .bizId(outbound.getId())
                .bizItemId(item.getId())
                .warehouseCode(normalizeWarehouseCode(outbound.getWarehouseCode()))
                .warehouseName(outbound.getWarehouseName())
                .unit(item.getUnit())
                .qty(defaultDecimal(item.getQty()))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .idempotencyKey(buildStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND, outbound.getId(),
                        item))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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
        Map<String, Object> beforeSnapshot = buildProductOutboundSnapshot(outbound, items);
        for (ProjectProductOutboundItemDO item : items) {
            reverseOutboundProduct(outbound, item);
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

    private void reverseOutboundProduct(ProjectProductOutboundDO outbound, ProjectProductOutboundItemDO item) {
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
                .warehouseCode(normalizeWarehouseCode(outbound.getWarehouseCode()))
                .warehouseName(outbound.getWarehouseName())
                .unit(item.getUnit())
                .qty(defaultDecimal(item.getQty()))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .idempotencyKey(buildReverseStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND,
                        outbound.getId(), item))
                .reverseFlag(true)
                .reverseSourceIdempotencyKey(buildStockIdempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND,
                        outbound.getId(), item))
                .build());
    }

    private List<ProjectProductOutboundItemDO> buildItemList(Long outboundId,
            List<ProjectProductOutboundSaveReqVO.Item> items) {
        return items.stream().map(item -> {
            ProjectMaterialDO material = validateMaterialExists(item.getMaterialId());
            BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
            ProjectProductOutboundItemDO itemDO = BeanUtils.toBean(item, ProjectProductOutboundItemDO.class);
            itemDO.setId(null);
            itemDO.setOutboundId(outboundId);
            itemDO.setUnitPrice(unitPrice);
            itemDO.setAmount(calculateAmount(item.getQty(), unitPrice));
            return itemDO;
        }).collect(Collectors.toList());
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
        snapshot.put("productName", item.getProductName());
        snapshot.put("specModel", item.getSpecModel());
        snapshot.put("unit", item.getUnit());
        snapshot.put("qty", item.getQty());
        snapshot.put("unitPrice", item.getUnitPrice());
        snapshot.put("amount", item.getAmount());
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

    private BigDecimal sumQty(List<ProjectProductOutboundSaveReqVO.Item> items) {
        return items.stream()
                .map(ProjectProductOutboundSaveReqVO.Item::getQty)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String normalizeWarehouseCode(String warehouseCode) {
        return warehouseCode == null || warehouseCode.trim().isEmpty() ? DEFAULT_WAREHOUSE_CODE : warehouseCode;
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
