package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderItemRoleEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingVendorStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_DISABLED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_NOT_EXISTS;

@Service
@Validated
public class ProjectOutsourcingOrderServiceImpl implements ProjectOutsourcingOrderService {

    private static final String OBJECT_CODE = "project_outsourcing_order";
    private static final String BUSINESS_TYPE = "OUTSOURCING_ORDER";
    private static final String RELEASE_ACTION = "RELEASE_ORDER";
    private static final String CANCEL_ACTION = "CANCEL_ORDER";
    private static final BigDecimal ZERO_QUANTITY = new BigDecimal("0.0000");

    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;
    @Resource
    private ProjectOutsourcingOrderItemMapper itemMapper;
    @Resource
    private ProjectOutsourcingVendorMapper vendorMapper;
    @Resource
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Resource
    private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Resource
    private ProjectOutsourcingProjectProductService projectProductService;
    @Resource
    private ProjectOutsourcingPlanGateService planGateService;
    @Resource
    private ProjectOutsourcingStatePolicy statePolicy;
    @Resource
    private ProjectOutsourcingOrderPolicy orderPolicy;
    @Resource
    private ProjectOutsourcingRequestHasher requestHasher;
    @Resource
    private ProjectOperationLogService operationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(ProjectOutsourcingOrderSaveDTO request, Long operatorUserId) {
        orderPolicy.validateAndNormalizeSave(request, operatorUserId, false);
        validateOrderNoUnique(request.getOrderNo(), null);
        planGateService.validateApprovedOutsourcingPlanForUpdate(request.getPlanApprovalId(), request.getProjectId());
        ProjectOutsourcingVendorDO vendor = lockActiveVendor(request.getVendorId());
        ProjectOutsourcingOrderDO order = buildDraftOrder(request, vendor);
        projectProductService.snapshot(order);
        List<ProjectOutsourcingOrderItemDO> newItems;
        try {
            requireSingleRow(orderMapper.insert(order));
            if (order.getId() == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            newItems = saveItems(order.getId(), Collections.emptyList(), request.getItems(), order.getProductUnitSnapshot());
        } catch (DuplicateKeyException ex) {
            throw exception(OUTSOURCING_ORDER_NO_DUPLICATE);
        }
        createLog(order, "outsourcing_order_create", "创建外协订单", null, operatorUserId,
                Collections.emptyMap(), snapshot(order, newItems));
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrder(ProjectOutsourcingOrderSaveDTO request, Long operatorUserId) {
        orderPolicy.validateAndNormalizeSave(request, operatorUserId, true);
        ProjectOutsourcingOrderDO visible = requireVisibleOrder(request.getId());
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(visible);
        requireDraft(visible);
        validateOrderNoUnique(request.getOrderNo(), request.getId());
        planGateService.validateApprovedOutsourcingPlanForUpdate(request.getPlanApprovalId(), request.getProjectId());
        ProjectOutsourcingVendorDO vendor = lockActiveVendor(request.getVendorId());
        ProjectOutsourcingOrderDO locked = requireLockedOrder(request.getId());
        requireDraft(locked);
        List<ProjectOutsourcingOrderItemDO> oldItems = itemMapper.selectListByOrderIdForUpdate(locked.getId());
        Map<String, Object> before = snapshot(locked, oldItems);
        applyDraftOrder(locked, request, vendor);
        projectProductService.snapshot(locked);
        List<ProjectOutsourcingOrderItemDO> newItems;
        try {
            requireSingleRow(orderMapper.updateById(locked));
            newItems = saveItems(locked.getId(), oldItems, request.getItems(), locked.getProductUnitSnapshot());
        } catch (DuplicateKeyException ex) {
            throw exception(OUTSOURCING_ORDER_NO_DUPLICATE);
        }
        createLog(locked, "outsourcing_order_update", "更新外协订单", null, operatorUserId,
                before, snapshot(locked, newItems));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = orderPolicy.validateAndNormalizeAction(orderId, action, operatorUserId, false);
        ProjectOutsourcingOrderDO visible = requireVisibleOrder(orderId);
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(visible);
        requireDraft(visible);
        ProjectOutsourcingOrderDO locked = requireLockedOrder(orderId);
        requireDraft(locked);
        List<ProjectOutsourcingOrderItemDO> items = itemMapper.selectListByOrderIdForUpdate(orderId);
        Map<String, Object> before = snapshot(locked, items);
        requireExactRows(itemMapper.deleteByOrderId(orderId), items.size());
        requireSingleRow(orderMapper.deleteById(orderId));
        createLog(locked, "outsourcing_order_delete", "删除外协订单", reason, operatorUserId,
                before, Collections.emptyMap());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = orderPolicy.validateAndNormalizeAction(orderId, action, operatorUserId, true);
        ProjectOutsourcingOrderDO visible = requireVisibleOrder(orderId);
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(visible);
        String requestHash = hashAction(orderId, reason, operatorUserId, RELEASE_ACTION);
        ProjectOutsourcingCommandDedupDO command = beginCommand(
                action.getRequestId(), RELEASE_ACTION, orderId, requestHash, visible);
        if (isCompleted(command)) {
            return;
        }

        planGateService.validateApprovedOutsourcingPlanForUpdate(
                visible.getPlanApprovalId(), visible.getProjectId());
        ProjectOutsourcingVendorDO vendor = lockActiveVendor(visible.getVendorId());
        ProjectOutsourcingOrderDO locked = requireLockedOrder(orderId);
        requireSameContext(visible, locked);
        statePolicy.validateOrderTransition(locked.getStatus(),
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus());
        List<ProjectOutsourcingOrderItemDO> items = itemMapper.selectListByOrderIdForUpdate(orderId);
        orderPolicy.validateReleasableAggregate(locked, items);
        Map<String, Object> before = snapshot(locked, items);
        projectProductService.snapshot(locked);
        orderPolicy.freezeReleaseFacts(locked, items);
        for (ProjectOutsourcingOrderItemDO item : items) {
            requireSingleRow(itemMapper.updateById(item));
        }
        locked.setVendorCodeSnapshot(vendor.getVendorCode());
        locked.setVendorNameSnapshot(vendor.getVendorName());
        locked.setStatus(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus());
        locked.setReleasedBy(operatorUserId);
        locked.setReleasedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        requireSingleRow(orderMapper.updateById(locked));
        completeCommand(command, orderId, locked.getStatus(), locked.getReleasedAt());
        createLog(locked, "outsourcing_order_release", "发布外协订单", reason, operatorUserId,
                before, snapshot(locked, items));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = orderPolicy.validateAndNormalizeAction(orderId, action, operatorUserId, true);
        ProjectOutsourcingOrderDO visible = requireVisibleOrder(orderId);
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(visible);
        String requestHash = hashAction(orderId, reason, operatorUserId, CANCEL_ACTION);
        ProjectOutsourcingCommandDedupDO command = beginCommand(
                action.getRequestId(), CANCEL_ACTION, orderId, requestHash, visible);
        if (isCompleted(command)) {
            return;
        }
        ProjectOutsourcingOrderDO locked = requireLockedOrder(orderId);
        requireSameContext(visible, locked);
        List<ProjectOutsourcingOrderItemDO> items = itemMapper.selectListByOrderIdForUpdate(orderId);
        statePolicy.validateOrderTransition(locked.getStatus(),
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        if (ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus().equals(locked.getStatus())
                && childFactGuardMapper.hasConfirmedChildFactForUpdate(orderId)) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        Map<String, Object> before = snapshot(locked, items);
        locked.setStatus(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        locked.setCancelReason(reason);
        requireSingleRow(orderMapper.updateById(locked));
        completeCommand(command, orderId, locked.getStatus(), null);
        createLog(locked, "outsourcing_order_cancel", "取消外协订单", reason, operatorUserId,
                before, snapshot(locked, items));
    }

    @Override
    public ProjectOutsourcingOrderDO getOrder(Long id) {
        return orderMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ProjectOutsourcingOrderItemDO> getOrderItems(Long orderId) {
        ProjectOutsourcingOrderDO visible = requireVisibleOrder(orderId);
        ProjectOutsourcingOrderDO locked = requireLockedOrder(orderId);
        requireSameContext(visible, locked);
        return itemMapper.selectListByOrderIdForUpdate(orderId);
    }

    @Override
    public PageResult<ProjectOutsourcingOrderDO> getOrderPage(ProjectOutsourcingOrderPageDTO request) {
        return orderMapper.selectPage(request);
    }

    private void validateOrderNoUnique(String orderNo, Long selfId) {
        ProjectOutsourcingOrderDO existing = orderMapper.selectByOrderNo(orderNo);
        if (existing != null && !Objects.equals(existing.getId(), selfId)) {
            throw exception(OUTSOURCING_ORDER_NO_DUPLICATE);
        }
    }

    private ProjectOutsourcingVendorDO lockActiveVendor(Long vendorId) {
        ProjectOutsourcingVendorDO vendor = vendorMapper.selectByIdForUpdate(vendorId);
        if (vendor == null) {
            throw exception(OUTSOURCING_VENDOR_NOT_EXISTS);
        }
        if (!ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus().equals(vendor.getStatus())) {
            throw exception(OUTSOURCING_VENDOR_DISABLED);
        }
        return vendor;
    }

    private ProjectOutsourcingOrderDO buildDraftOrder(ProjectOutsourcingOrderSaveDTO request,
                                                       ProjectOutsourcingVendorDO vendor) {
        ProjectOutsourcingOrderDO order = new ProjectOutsourcingOrderDO();
        applyDraftOrder(order, request, vendor);
        order.setVirtualFlow(true);
        order.setCurrency("CNY");
        order.setStatus(ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus());
        return order;
    }

    private void applyDraftOrder(ProjectOutsourcingOrderDO order, ProjectOutsourcingOrderSaveDTO request,
                                 ProjectOutsourcingVendorDO vendor) {
        order.setOrderNo(request.getOrderNo());
        order.setProjectId(request.getProjectId());
        order.setPlanApprovalId(request.getPlanApprovalId());
        order.setVendorId(request.getVendorId());
        order.setVendorCodeSnapshot(vendor.getVendorCode());
        order.setVendorNameSnapshot(vendor.getVendorName());
        order.setOrderType(request.getOrderType());
        order.setPlannedStartDate(request.getPlannedStartDate());
        order.setPlannedEndDate(request.getPlannedEndDate());
        order.setRemark(request.getRemark());
    }

    private List<ProjectOutsourcingOrderItemDO> saveItems(Long orderId,
                                                              List<ProjectOutsourcingOrderItemDO> oldItems,
                                                              List<ProjectOutsourcingOrderItemDTO> requests,
                                                              String productUnit) {
        Map<Long, ProjectOutsourcingOrderItemDO> existing = new HashMap<>();
        for (ProjectOutsourcingOrderItemDO item : oldItems) {
            existing.put(item.getId(), item);
        }
        Set<Long> retainedIds = new HashSet<>();
        for (ProjectOutsourcingOrderItemDTO request : requests) {
            ProjectOutsourcingOrderItemDO saved = existing.get(request.getId());
            if (saved != null && (!saved.getItemRole().equals(request.getItemRole()) || !retainedIds.add(saved.getId()))) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            request.setTaxRate(ProjectTaxMoney.resolveRate(saved == null ? null : saved.getTaxRate(),
                    request.getTaxRate(), "外协维修订单参考税率"));
        }
        if (retainedIds.isEmpty()) {
            if (!oldItems.isEmpty()) {
                requireExactRows(itemMapper.deleteByOrderId(orderId), oldItems.size());
            }
        } else {
            for (ProjectOutsourcingOrderItemDO item : oldItems) {
                if (!retainedIds.contains(item.getId())) {
                    requireSingleRow(itemMapper.deleteById(item.getId()));
                }
            }
        }
        Map<Long, Long> persistedInputIds = new HashMap<>();
        List<ProjectOutsourcingOrderItemDO> newItems = new ArrayList<>();
        saveItemRole(orderId, requests, productUnit, persistedInputIds, retainedIds, newItems,
                ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole());
        saveItemRole(orderId, requests, productUnit, persistedInputIds, retainedIds, newItems,
                ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole());
        return newItems;
    }

    private void saveItemRole(Long orderId, List<ProjectOutsourcingOrderItemDTO> requests,
                                String productUnit, Map<Long, Long> persistedInputIds, Set<Long> retainedIds,
                                List<ProjectOutsourcingOrderItemDO> newItems, String role) {
        for (ProjectOutsourcingOrderItemDTO request : requests) {
            if (!role.equals(request.getItemRole())) {
                continue;
            }
            Long returnOfItemId = request.getReturnOfItemId() == null ? null
                    : persistedInputIds.get(request.getReturnOfItemId());
            if (request.getReturnOfItemId() != null && returnOfItemId == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            BigDecimal taxRate = request.getTaxRate();
            ProjectOutsourcingOrderItemDO item = ProjectOutsourcingOrderItemDO.builder()
                    .id(retainedIds.contains(request.getId()) ? request.getId() : null)
                    .orderId(orderId)
                    .itemRole(request.getItemRole())
                    .returnOfItemId(returnOfItemId)
                    .unitSnapshot(productUnit)
                    .plannedQuantity(request.getPlannedQuantity())
                    .cancelledQuantity(ZERO_QUANTITY)
                    .settlementBasis(request.getSettlementBasis())
                    .settlementQuantity(ZERO_QUANTITY)
                    .taxIncludedUnitPrice(request.getTaxIncludedUnitPrice())
                    .taxRate(taxRate)
                    .netUnitPrice(ProjectTaxMoney.net(request.getTaxIncludedUnitPrice(), taxRate))
                    .build();
            requireSingleRow(item.getId() == null ? itemMapper.insert(item) : itemMapper.updateById(item));
            if (item.getId() == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            newItems.add(item);
            if (ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(request.getItemRole())
                    && request.getId() != null) {
                persistedInputIds.put(request.getId(), item.getId());
            }
        }
    }

    private ProjectOutsourcingCommandDedupDO beginCommand(String requestId, String action, Long orderId,
                                                           String requestHash,
                                                           ProjectOutsourcingOrderDO visible) {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId)
                .action(action)
                .businessType(BUSINESS_TYPE)
                .businessId(orderId)
                .requestHash(requestHash)
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus())
                .build();
        try {
            requireSingleRow(commandDedupMapper.insert(command));
            if (command.getId() == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
            if (existing == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            validateExistingCommand(existing, orderId, visible, action, requestHash);
            return existing;
        }
    }

    private void validateExistingCommand(ProjectOutsourcingCommandDedupDO command,
                                         Long orderId, ProjectOutsourcingOrderDO visible, String action,
                                         String requestHash) {
        if (!BUSINESS_TYPE.equals(command.getBusinessType()) || !Objects.equals(orderId, command.getBusinessId())
                || !Objects.equals(requestHash, command.getRequestHash())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus())) {
            if (!Objects.equals(orderId, command.getResultId())) {
                throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
            }
            ProjectOutsourcingOrderDO current = requireLockedOrder(orderId);
            requireSameContext(visible, current);
            validateSucceededResult(command.getResultJson(), orderId, current, action);
            return;
        }
        throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
    }

    private void validateSucceededResult(Map<String, Object> result, Long orderId,
                                         ProjectOutsourcingOrderDO visible, String action) {
        if (result == null || !matchesOrderId(result.get("orderId"), orderId)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        String expectedStatus;
        Object expectedOccurredAt;
        if (RELEASE_ACTION.equals(action)) {
            expectedStatus = ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus();
            expectedOccurredAt = visible.getReleasedAt() == null ? null : visible.getReleasedAt().toString();
            if (expectedOccurredAt == null) {
                throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
            }
        } else if (CANCEL_ACTION.equals(action)) {
            expectedStatus = ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus();
            expectedOccurredAt = null;
        } else {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (!Objects.equals(expectedStatus, result.get("status"))
                || !result.containsKey("occurredAt")
                || !Objects.equals(expectedOccurredAt, result.get("occurredAt"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
    }

    private boolean matchesOrderId(Object value, Long orderId) {
        if (!(value instanceof Number) || orderId == null) {
            return false;
        }
        try {
            return new BigDecimal(value.toString()).compareTo(BigDecimal.valueOf(orderId)) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private boolean isCompleted(ProjectOutsourcingCommandDedupDO command) {
        return ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus());
    }

    private void completeCommand(ProjectOutsourcingCommandDedupDO command, Long orderId,
                                 String status, LocalDateTime occurredAt) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("status", status);
        result.put("occurredAt", occurredAt == null ? null : occurredAt.toString());
        requireSingleRow(commandDedupMapper.updatePendingToSucceeded(
                command.getId(), orderId, orderId, result));
        command.setStatus(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus());
        command.setResultId(orderId);
        command.setResultJson(result);
    }

    private String hashAction(Long orderId, String reason, Long operatorUserId, String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("orderId", orderId);
        payload.put("operatorUserId", operatorUserId);
        payload.put("reason", reason);
        return requestHasher.hash(payload);
    }

    private ProjectOutsourcingOrderDO requireVisibleOrder(Long orderId) {
        ProjectOutsourcingOrderDO order = orderMapper.selectById(orderId);
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        return order;
    }

    private ProjectOutsourcingOrderDO requireLockedOrder(Long orderId) {
        ProjectOutsourcingOrderDO order = orderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        return order;
    }

    private void requireDraft(ProjectOutsourcingOrderDO order) {
        if (!ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private void requireSameContext(ProjectOutsourcingOrderDO visible, ProjectOutsourcingOrderDO locked) {
        if (!Objects.equals(visible.getProjectId(), locked.getProjectId())
                || !Objects.equals(visible.getPlanApprovalId(), locked.getPlanApprovalId())
                || !Objects.equals(visible.getVendorId(), locked.getVendorId())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private void requireSingleRow(int affectedRows) {
        requireExactRows(affectedRows, 1);
    }

    private void requireExactRows(int affectedRows, int expectedRows) {
        if (affectedRows != expectedRows) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private void createLog(ProjectOutsourcingOrderDO order, String actionType, String actionName,
                           String reason, Long operatorUserId, Map<String, Object> before,
                           Map<String, Object> after) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(order.getId())
                .projectId(order.getProjectId())
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(before)
                .afterSnapshot(after)
                .remark(reason)
                .build());
    }

    private Map<String, Object> snapshot(ProjectOutsourcingOrderDO order,
                                         List<ProjectOutsourcingOrderItemDO> items) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("id", order.getId());
        value.put("orderNo", order.getOrderNo());
        value.put("projectId", order.getProjectId());
        value.put("productNameSnapshot", order.getProductNameSnapshot());
        value.put("productQtySnapshot", order.getProductQtySnapshot());
        value.put("productUnitSnapshot", order.getProductUnitSnapshot());
        value.put("planApprovalId", order.getPlanApprovalId());
        value.put("vendorId", order.getVendorId());
        value.put("vendorCodeSnapshot", order.getVendorCodeSnapshot());
        value.put("vendorNameSnapshot", order.getVendorNameSnapshot());
        value.put("orderType", order.getOrderType());
        value.put("currency", order.getCurrency());
        value.put("plannedStartDate", order.getPlannedStartDate());
        value.put("plannedEndDate", order.getPlannedEndDate());
        value.put("status", order.getStatus());
        value.put("releasedBy", order.getReleasedBy());
        value.put("releasedAt", order.getReleasedAt());
        value.put("reconciliationTime", order.getReconciliationTime());
        value.put("cancelReason", order.getCancelReason());
        value.put("remark", order.getRemark());
        List<Map<String, Object>> itemValues = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            itemValues.add(itemSnapshot(item));
        }
        value.put("items", itemValues);
        return value;
    }

    private Map<String, Object> itemSnapshot(ProjectOutsourcingOrderItemDO item) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("id", item.getId());
        value.put("orderId", item.getOrderId());
        value.put("itemRole", item.getItemRole());
        value.put("returnOfItemId", item.getReturnOfItemId());
        value.put("materialId", item.getMaterialId());
        value.put("materialCodeSnapshot", item.getMaterialCodeSnapshot());
        value.put("materialNameSnapshot", item.getMaterialNameSnapshot());
        value.put("specModelSnapshot", item.getSpecModelSnapshot());
        value.put("unitSnapshot", item.getUnitSnapshot());
        value.put("plannedQuantity", item.getPlannedQuantity());
        value.put("cancelledQuantity", item.getCancelledQuantity());
        value.put("settlementBasis", item.getSettlementBasis());
        value.put("settlementQuantity", item.getSettlementQuantity());
        value.put("taxIncludedUnitPrice", item.getTaxIncludedUnitPrice());
        value.put("taxRate", item.getTaxRate());
        value.put("netUnitPrice", item.getNetUnitPrice());
        value.put("remark", item.getRemark());
        return value;
    }

}
