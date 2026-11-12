package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptConsumptionMappingMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;

@Service
@Validated
public class ProjectOutsourcingReceiptServiceImpl implements ProjectOutsourcingReceiptService {

    private static final String OBJECT_CODE = "project_outsourcing_receipt";
    private static final String CREATE_ACTION = "CREATE_RECEIPT";
    private static final String UPDATE_ACTION = "UPDATE_RECEIPT";
    private static final String DELETE_ACTION = "DELETE_RECEIPT";
    private static final String CONFIRM_ACTION = "CONFIRM_RECEIPT";
    private static final String REVERSE_ACTION = "REVERSE_RECEIPT";
    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String REVERSED = "REVERSED";
    private static final String DELETED = "DELETED";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";
    private static final String PENDING_RECONCILIATION = "PENDING_RECONCILIATION";
    private static final String RELEASED = "RELEASED";

    @Resource private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingReceiptConsumptionMappingMapper consumptionMappingMapper;
    @Resource private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Resource private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Resource private ProjectOutsourcingRepairQuantityService repairQuantityService;
    @Resource private ProjectOutsourcingReceiptDedupCoordinator dedupCoordinator;
    @Resource private ProjectOutsourcingReceiptCommandValidator commandValidator;
    @Resource private ProjectOutsourcingReceiptDraftPersistence draftPersistence;
    @Resource private ProjectOutsourcingReceiptSnapshotAssembler snapshotAssembler;
    @Resource private ProjectOperationLogService operationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceipt(ProjectOutsourcingReceiptCreateDTO request, Long operatorUserId) {
        commandValidator.validateCreateRequest(request, operatorUserId);
        ProjectOutsourcingOrderDO visibleOrder = requireVisibleOrder(request.getOrderId());
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDraftCommand(
                request.getRequestId(), CREATE_ACTION, null,
                dedupCoordinator.hashCreate(request, operatorUserId));
        if (dedupCoordinator.isCompleted(command)) {
            return command.getResultId();
        }
        if (receiptMapper.selectByReceiptNo(request.getReceiptNo()) != null) {
            throw exception(OUTSOURCING_RECEIPT_NO_DUPLICATE);
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(request.getOrderId());
        requireSameContext(visibleOrder, order);
        requireReceivableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems);
        commandValidator.validateItems(request.getItems(), orderItemById);

        ProjectOutsourcingReceiptDO receipt = ProjectOutsourcingReceiptDO.builder()
                .receiptNo(request.getReceiptNo()).orderId(order.getId()).projectId(order.getProjectId())
                .status(DRAFT).remark(request.getRemark()).build();
        receipt.setTenantId(TenantContextHolder.getRequiredTenantId());
        List<ProjectOutsourcingReceiptItemDO> items;
        try {
            requireSingleRow(receiptMapper.insert(receipt));
            requireGeneratedId(receipt.getId());
            items = draftPersistence.replaceItems(receipt.getId(), request.getItems(), order, orderItemById);
        } catch (DuplicateKeyException ex) {
            throw exception(OUTSOURCING_RECEIPT_NO_DUPLICATE);
        }
        List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receipt.getId());
        createLog(receipt, "outsourcing_receipt_create", "创建外协返回", null,
                operatorUserId, Collections.emptyMap(), snapshotAssembler.snapshot(receipt, items, mappings,
                        Collections.emptyList(), Collections.emptyList()));
        dedupCoordinator.completeDraftCommand(command, receipt.getId());
        return receipt.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceipt(ProjectOutsourcingReceiptUpdateDTO request, Long operatorUserId) {
        commandValidator.validateUpdateRequest(request, operatorUserId);
        ProjectOutsourcingReceiptDO visible = requireVisibleReceipt(request.getId());
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDraftCommand(
                request.getRequestId(), UPDATE_ACTION, request.getId(),
                dedupCoordinator.hashUpdate(request, operatorUserId));
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReceiptDO receipt = requireLockedReceipt(request.getId());
        requireSameContext(visible, receipt, order);
        requireDraft(receipt);
        requireReceivableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems);
        commandValidator.validateItems(request.getItems(), orderItemById);
        List<ProjectOutsourcingReceiptItemDO> oldItems = receiptItemMapper.selectListByReceiptIdForUpdate(receipt.getId());
        List<ProjectOutsourcingReceiptConsumptionMappingDO> oldMappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receipt.getId());
        Map<String, Object> before = snapshotAssembler.snapshot(receipt, oldItems, oldMappings,
                Collections.emptyList(), Collections.emptyList());
        receipt.setRemark(request.getRemark());
        requireSingleRow(receiptMapper.updateById(receipt));
        requireExactRows(consumptionMappingMapper.deleteByReceiptId(receipt.getId()), oldMappings.size());
        requireExactRows(receiptItemMapper.deleteByReceiptId(receipt.getId()), oldItems.size());
        List<ProjectOutsourcingReceiptItemDO> newItems =
                draftPersistence.replaceItems(receipt.getId(), request.getItems(), order, orderItemById);
        List<ProjectOutsourcingReceiptConsumptionMappingDO> newMappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receipt.getId());
        createLog(receipt, "outsourcing_receipt_update", "修改外协返回", null,
                operatorUserId, before, snapshotAssembler.snapshot(receipt, newItems, newMappings,
                        Collections.emptyList(), Collections.emptyList()));
        dedupCoordinator.completeDraftCommand(command, receipt.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReceipt(Long receiptId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(receiptId, action, operatorUserId);
        ProjectOutsourcingReceiptDO visible = requireDeleteVisibleReceipt(receiptId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDeleteCommand(
                action.getRequestId(), receiptId,
                dedupCoordinator.hashAction(receiptId, reason, operatorUserId, DELETE_ACTION));
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReceiptDO receipt = requireLockedReceipt(receiptId);
        requireSameContext(visible, receipt, order);
        requireDraft(receipt);
        List<ProjectOutsourcingReceiptItemDO> items = receiptItemMapper.selectListByReceiptIdForUpdate(receiptId);
        List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receiptId);
        requireExactRows(consumptionMappingMapper.deleteByReceiptId(receiptId), mappings.size());
        requireExactRows(receiptItemMapper.deleteByReceiptId(receiptId), items.size());
        requireSingleRow(receiptMapper.deleteById(receiptId));
        createLog(receipt, "outsourcing_receipt_delete", "删除外协返回", reason,
                operatorUserId, snapshotAssembler.snapshot(receipt, items, mappings,
                        Collections.emptyList(), Collections.emptyList()), Collections.emptyMap());
        dedupCoordinator.completeCommand(command, receiptId, DELETED);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReceipt(Long receiptId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(receiptId, action, operatorUserId);
        ProjectOutsourcingReceiptDO visible = requireVisibleReceipt(receiptId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginActionCommand(
                action.getRequestId(), CONFIRM_ACTION, receiptId,
                dedupCoordinator.hashAction(receiptId, reason, operatorUserId, CONFIRM_ACTION), CONFIRMED);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReceiptDO receipt = requireLockedReceipt(receiptId);
        requireSameContext(visible, receipt, order);
        requireDraft(receipt);
        requireReceivableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems =
                orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        List<ProjectOutsourcingReceiptItemDO> receiptItems =
                receiptItemMapper.selectListByReceiptIdForUpdate(receiptId);
        List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receiptId);
        if (receiptItems.isEmpty()) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        repairQuantityService.validateReturn(orderItems, receiptItems);
        Map<String, Object> before = snapshotAssembler.snapshot(receipt, receiptItems, mappings,
                Collections.emptyList(), Collections.emptyList());
        // 虚拟返回只登记维修数量；不生成库存、材料耗用或产出估值记录。
        List<ProjectOutsourcingVirtualOutflowAllocationDO> persistedAllocations = Collections.emptyList();
        List<ProjectOutsourcingOutputCostAllocationDO> outputCosts = Collections.emptyList();
        LocalDateTime now = LocalDateTime.now();
        requireSingleRow(receiptMapper.markConfirmed(receiptId, action.getRequestId(), operatorUserId, now));
        receipt.setStatus(CONFIRMED);
        receipt.setRequestId(action.getRequestId());
        receipt.setConfirmedBy(operatorUserId);
        receipt.setConfirmedAt(now);
        repairQuantityService.refreshOrderStatus(order, orderItems);
        createLog(receipt, "outsourcing_receipt_confirm", "确认外协返回", reason,
                operatorUserId, before, snapshotAssembler.snapshotWithStatus(
                        receipt, CONFIRMED, receiptItems, mappings,
                        persistedAllocations, outputCosts));
        dedupCoordinator.completeCommand(command, receiptId, CONFIRMED);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseReceipt(Long receiptId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(receiptId, action, operatorUserId);
        ProjectOutsourcingReceiptDO visible = requireVisibleReceipt(receiptId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginActionCommand(
                action.getRequestId(), REVERSE_ACTION, receiptId,
                dedupCoordinator.hashAction(receiptId, reason, operatorUserId, REVERSE_ACTION), REVERSED);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireConfirmed(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReceiptDO receipt = requireLockedReceipt(receiptId);
        requireSameContext(visible, receipt, order);
        requireConfirmed(receipt);
        if (childFactGuardMapper.hasConfirmedReconciliationForUpdate(order.getId())) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        if (!receiptMapper.isLatestConfirmedReceiptForUpdate(order.getId(), receiptId)) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        List<ProjectOutsourcingOrderItemDO> orderItems =
                orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        List<ProjectOutsourcingReceiptItemDO> receiptItems =
                receiptItemMapper.selectListByReceiptIdForUpdate(receiptId);
        List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings =
                consumptionMappingMapper.selectListByReceiptIdForUpdate(receiptId);
        List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations =
                virtualAllocationMapper.selectListByReceiptIdForUpdate(receiptId);
        List<ProjectOutsourcingOutputCostAllocationDO> outputCosts =
                outputCostAllocationMapper.selectListByReceiptIdForUpdate(receiptId);
        Map<String, Object> before = snapshotAssembler.snapshot(receipt, receiptItems, mappings, allocations, outputCosts);
        LocalDateTime now = LocalDateTime.now();
        requireSingleRow(receiptMapper.markReversed(
                receiptId, action.getRequestId(), operatorUserId, now, reason));
        receipt.setStatus(REVERSED);
        receipt.setReverseRequestId(action.getRequestId());
        receipt.setReversedBy(operatorUserId);
        receipt.setReversedAt(now);
        receipt.setReverseReason(reason);
        repairQuantityService.refreshOrderStatus(order, orderItems);
        createLog(receipt, "outsourcing_receipt_reverse", "冲销外协返回", reason,
                operatorUserId, before, snapshotAssembler.snapshotWithStatus(
                        receipt, REVERSED, receiptItems, mappings, allocations, outputCosts));
        dedupCoordinator.completeCommand(command, receiptId, REVERSED);
    }

    @Override
    public ProjectOutsourcingReceiptDO getReceipt(Long id) {
        return receiptMapper.selectVisibleById(id);
    }

    @Override
    public List<ProjectOutsourcingReceiptItemDO> getReceiptItems(Long receiptId) {
        return receiptMapper.selectVisibleById(receiptId) == null
                ? Collections.emptyList() : receiptItemMapper.selectListByReceiptId(receiptId);
    }

    @Override
    public ProjectOutsourcingOrderDO getReceiptOrder(Long receiptId) {
        ProjectOutsourcingReceiptDO receipt = receiptMapper.selectVisibleById(receiptId);
        return receipt == null ? null : orderMapper.selectById(receipt.getOrderId());
    }

    @Override
    public List<ProjectOutsourcingReceiptConsumptionMappingDO> getReceiptConsumptionMappings(Long receiptId) {
        return receiptMapper.selectVisibleById(receiptId) == null
                ? Collections.emptyList() : consumptionMappingMapper.selectListByReceiptId(receiptId);
    }

    @Override
    public List<ProjectOutsourcingOutputCostAllocationDO> getReceiptOutputCostAllocations(Long receiptId) {
        return receiptMapper.selectVisibleById(receiptId) == null
                ? Collections.emptyList() : outputCostAllocationMapper.selectListByReceiptId(receiptId);
    }

    @Override
    public PageResult<ProjectOutsourcingReceiptDO> getReceiptPage(ProjectOutsourcingReceiptPageDTO request) {
        return receiptMapper.selectPage(request);
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexOrderItems(List<ProjectOutsourcingOrderItemDO> items) {
        Map<Long, ProjectOutsourcingOrderItemDO> result = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (result.put(item.getId(), item) != null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
        return result;
    }

    private ProjectOutsourcingOrderDO requireLockedOrder(Long id) {
        ProjectOutsourcingOrderDO order = orderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(order);
        return order;
    }

    private ProjectOutsourcingOrderDO requireVisibleOrder(Long id) {
        ProjectOutsourcingOrderDO order = orderMapper.selectById(id);
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        return order;
    }

    private ProjectOutsourcingReceiptDO requireVisibleReceipt(Long id) {
        ProjectOutsourcingReceiptDO receipt = receiptMapper.selectVisibleById(id);
        if (receipt == null) {
            throw exception(OUTSOURCING_RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    private ProjectOutsourcingReceiptDO requireDeleteVisibleReceipt(Long id) {
        ProjectOutsourcingReceiptDO receipt = receiptMapper.selectVisibleById(id);
        if (receipt == null) {
            receipt = receiptMapper.selectVisibleByIdIncludingDeleted(id);
        }
        if (receipt == null) {
            throw exception(OUTSOURCING_RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    private ProjectOutsourcingReceiptDO requireLockedReceipt(Long id) {
        ProjectOutsourcingReceiptDO receipt = receiptMapper.selectByIdForUpdate(id);
        if (receipt == null) {
            throw exception(OUTSOURCING_RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    private void requireReceivableOrder(ProjectOutsourcingOrderDO order) {
        if (!IN_PROGRESS.equals(order.getStatus()) && !PARTIALLY_RECEIVED.equals(order.getStatus())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private void requireDraft(ProjectOutsourcingReceiptDO receipt) {
        if (!DRAFT.equals(receipt.getStatus())) {
            throw exception(OUTSOURCING_RECEIPT_STATUS_INVALID);
        }
    }

    private void requireConfirmed(ProjectOutsourcingReceiptDO receipt) {
        if (!CONFIRMED.equals(receipt.getStatus())) {
            throw exception(OUTSOURCING_RECEIPT_STATUS_INVALID);
        }
    }

    private void requireSameContext(ProjectOutsourcingReceiptDO visible,
            ProjectOutsourcingReceiptDO locked, ProjectOutsourcingOrderDO order) {
        if (!Objects.equals(visible.getOrderId(), locked.getOrderId())
                || !Objects.equals(visible.getProjectId(), locked.getProjectId())
                || !Objects.equals(locked.getOrderId(), order.getId())
                || !Objects.equals(locked.getProjectId(), order.getProjectId())) {
            throw exception(OUTSOURCING_RECEIPT_STATUS_INVALID);
        }
    }

    private void requireSameContext(ProjectOutsourcingOrderDO visible, ProjectOutsourcingOrderDO locked) {
        if (!Objects.equals(visible.getProjectId(), locked.getProjectId())
                || !Objects.equals(visible.getPlanApprovalId(), locked.getPlanApprovalId())
                || !Objects.equals(visible.getVendorId(), locked.getVendorId())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private void createLog(ProjectOutsourcingReceiptDO receipt, String actionType, String actionName,
            String reason, Long operatorUserId, Map<String, Object> before, Map<String, Object> after) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(receipt.getId()).projectId(receipt.getProjectId())
                .actionType(actionType).actionName(actionName).reason(reason).operatorUserId(operatorUserId)
                .beforeSnapshot(before).afterSnapshot(after).remark(reason).build());
    }

    private void requireGeneratedId(Long id) {
        if (id == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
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

}
