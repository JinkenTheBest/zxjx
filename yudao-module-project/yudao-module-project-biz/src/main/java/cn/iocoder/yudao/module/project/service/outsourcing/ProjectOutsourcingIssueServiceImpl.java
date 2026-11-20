package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderItemRoleEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssuePageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;

@Service
@Validated
public class ProjectOutsourcingIssueServiceImpl implements ProjectOutsourcingIssueService {

    private static final String OBJECT_CODE = "project_outsourcing_issue";
    private static final String CREATE_ACTION = "CREATE_ISSUE";
    private static final String UPDATE_ACTION = "UPDATE_ISSUE";
    private static final String DELETE_ACTION = "DELETE_ISSUE";
    private static final String CONFIRM_ACTION = "CONFIRM_ISSUE";
    private static final String REVERSE_ACTION = "REVERSE_ISSUE";
    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String REVERSED = "REVERSED";
    private static final String DELETED = "DELETED";
    private static final String RELEASED = "RELEASED";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";

    @Resource private ProjectOutsourcingIssueMapper issueMapper;
    @Resource private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Resource private ProjectOutsourcingQuantityPolicy quantityPolicy;
    @Resource private ProjectOutsourcingStatePolicy statePolicy;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private ProjectOutsourcingIssueCommandValidator commandValidator;
    @Resource private ProjectOutsourcingIssueSnapshotAssembler snapshotAssembler;
    @Resource private ProjectOutsourcingIssueDedupCoordinator dedupCoordinator;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createIssue(ProjectOutsourcingIssueCreateDTO request, Long operatorUserId) {
        commandValidator.validateCreate(request, operatorUserId);
        ProjectOutsourcingOrderDO visibleOrder = requireVisibleOrder(request.getOrderId());
        String requestHash = dedupCoordinator.hashCreate(request, operatorUserId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDraftCommand(
                request.getRequestId(), CREATE_ACTION, null, requestHash);
        if (dedupCoordinator.isCompleted(command)) {
            return command.getResultId();
        }
        validateIssueNoUnique(request.getIssueNo(), null);
        ProjectOutsourcingOrderDO order = requireLockedOrder(request.getOrderId());
        requireSameOrderContext(visibleOrder, order);
        requireIssueableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems);
        validateItemsAgainstOrder(request.getItems(), orderItemById);
        validateDraftFractionalQuantities(request.getItems(), orderItemById, Collections.emptyList());
        List<ProjectOutsourcingIssueItemDO> preparedItems = prepareItems(
                request.getItems(), order, orderItemById);

        ProjectOutsourcingIssueDO issue = ProjectOutsourcingIssueDO.builder()
                .issueNo(request.getIssueNo()).orderId(order.getId()).projectId(order.getProjectId())
                .status(DRAFT).remark(request.getRemark()).build();
        issue.setTenantId(TenantContextHolder.getRequiredTenantId());
        try {
            requireSingleRow(issueMapper.insert(issue));
            requireGeneratedId(issue.getId());
            replaceItems(issue.getId(), Collections.emptyList(), preparedItems);
        } catch (DuplicateKeyException ex) {
            throw exception(OUTSOURCING_ISSUE_NO_DUPLICATE);
        }
        createLog(issue, "outsourcing_issue_create", "创建外协发出", null,
                operatorUserId, Collections.emptyMap(),
                snapshotAssembler.snapshot(issue, issueItemMapper.selectListByIssueId(issue.getId())));
        dedupCoordinator.completeDraftCommand(command, issue.getId());
        return issue.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateIssue(ProjectOutsourcingIssueUpdateDTO request, Long operatorUserId) {
        commandValidator.validateUpdate(request, operatorUserId);
        ProjectOutsourcingIssueDO visible = requireVisibleIssue(request.getId());
        String requestHash = dedupCoordinator.hashUpdate(request, operatorUserId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDraftCommand(
                request.getRequestId(), UPDATE_ACTION, request.getId(), requestHash);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingIssueDO issue = requireLockedIssue(request.getId());
        requireSameIssueContext(visible, issue);
        requireDraft(issue);
        requireIssueOrderContext(issue, order);
        requireIssueableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems);
        validateItemsAgainstOrder(request.getItems(), orderItemById);
        List<ProjectOutsourcingIssueItemDO> oldItems = issueItemMapper.selectListByIssueIdForUpdate(issue.getId());
        validateDraftFractionalQuantities(request.getItems(), orderItemById, oldItems);
        Map<String, Object> before = snapshotAssembler.snapshot(issue, oldItems);
        List<ProjectOutsourcingIssueItemDO> preparedItems = prepareItems(
                request.getItems(), order, orderItemById);
        issue.setRemark(request.getRemark());
        requireSingleRow(issueMapper.updateById(issue));
        List<ProjectOutsourcingIssueItemDO> newItems = replaceItems(issue.getId(), oldItems, preparedItems);
        createLog(issue, "outsourcing_issue_update", "修改外协发出", null,
                operatorUserId, before, snapshotAssembler.snapshot(issue, newItems));
        dedupCoordinator.completeDraftCommand(command, issue.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(issueId, action, operatorUserId, true);
        ProjectOutsourcingIssueDO visible = requireDeleteVisibleIssue(issueId);
        String requestHash = dedupCoordinator.hashAction(issueId, reason, operatorUserId, DELETE_ACTION);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginDeleteCommand(
                action.getRequestId(), issueId, requestHash);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingIssueDO issue = requireLockedIssue(issueId);
        requireSameIssueContext(visible, issue);
        requireDraft(issue);
        requireIssueOrderContext(issue, order);
        List<ProjectOutsourcingIssueItemDO> items = issueItemMapper.selectListByIssueIdForUpdate(issueId);
        Map<String, Object> before = snapshotAssembler.snapshot(issue, items);
        requireExactRows(issueItemMapper.deleteByIssueId(issueId), items.size());
        requireSingleRow(issueMapper.deleteById(issueId));
        createLog(issue, "outsourcing_issue_delete", "删除外协发出", reason,
                operatorUserId, before, Collections.emptyMap());
        dedupCoordinator.completeCommand(command, issueId, DELETED);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(issueId, action, operatorUserId, true);
        ProjectOutsourcingIssueDO visible = requireVisibleIssue(issueId);
        String requestHash = dedupCoordinator.hashAction(issueId, reason, operatorUserId, CONFIRM_ACTION);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginCommand(
                action.getRequestId(), CONFIRM_ACTION, issueId, requestHash, visible);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingIssueDO issue = requireLockedIssue(issueId);
        requireSameIssueContext(visible, issue);
        requireIssueOrderContext(issue, order);
        statePolicy.validateIssueTransition(issue.getStatus(), CONFIRMED);
        requireIssueableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems =
                orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        List<ProjectOutsourcingIssueItemDO> items = issueItemMapper.selectListByIssueIdForUpdate(issueId);
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems);
        validatePersistedItems(items, orderItemById, order);
        validateConfirmedQuantities(items, orderItemById, order.getProductNameSnapshot());
        Map<String, Object> before = snapshotAssembler.snapshot(issue, items);
        LocalDateTime confirmedAt = LocalDateTime.now();
        requireSingleRow(issueMapper.markConfirmed(issueId, action.getRequestId(), operatorUserId, confirmedAt));
        issue.setStatus(CONFIRMED);
        issue.setRequestId(action.getRequestId());
        issue.setConfirmedBy(operatorUserId);
        issue.setConfirmedAt(confirmedAt);
        if (RELEASED.equals(order.getStatus())) {
            statePolicy.validateOrderTransition(RELEASED, IN_PROGRESS);
            requireSingleRow(orderMapper.updateStatus(order.getId(), RELEASED, IN_PROGRESS));
            order.setStatus(IN_PROGRESS);
        }
        dedupCoordinator.completeCommand(command, issueId, CONFIRMED);
        createLog(issue, "outsourcing_issue_confirm", "确认外协发出", reason,
                operatorUserId, before, snapshotAssembler.snapshot(issue, items));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        String reason = commandValidator.validateAction(issueId, action, operatorUserId, true);
        ProjectOutsourcingIssueDO visible = requireVisibleIssue(issueId);
        String requestHash = dedupCoordinator.hashAction(issueId, reason, operatorUserId, REVERSE_ACTION);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginCommand(
                action.getRequestId(), REVERSE_ACTION, issueId, requestHash, visible);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingIssueDO issue = requireLockedIssue(issueId);
        requireSameIssueContext(visible, issue);
        requireIssueOrderContext(issue, order);
        statePolicy.validateIssueTransition(issue.getStatus(), REVERSED);
        List<ProjectOutsourcingIssueItemDO> items = issueItemMapper.selectListByIssueIdForUpdate(issueId);
        requireReversible(items);
        if (!issueMapper.isLatestConfirmedIssueForUpdate(order.getId(), issueId)
                || childFactGuardMapper.hasConfirmedReceiptOrReconciliationForUpdate(order.getId())) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        Map<String, Object> before = snapshotAssembler.snapshot(issue, items);
        LocalDateTime reversedAt = LocalDateTime.now();
        requireSingleRow(issueMapper.markReversed(
                issueId, action.getRequestId(), operatorUserId, reversedAt, reason));
        issue.setStatus(REVERSED);
        issue.setReverseRequestId(action.getRequestId());
        issue.setReversedBy(operatorUserId);
        issue.setReversedAt(reversedAt);
        issue.setReverseReason(reason);
        if (IN_PROGRESS.equals(order.getStatus())
                && issueMapper.countOtherConfirmedIssuesForUpdate(order.getId(), issueId) == 0L) {
            statePolicy.validateOrderTransition(IN_PROGRESS, RELEASED);
            requireSingleRow(orderMapper.updateStatus(order.getId(), IN_PROGRESS, RELEASED));
            order.setStatus(RELEASED);
        }
        dedupCoordinator.completeCommand(command, issueId, REVERSED);
        createLog(issue, "outsourcing_issue_reverse", "冲销外协发出", reason,
                operatorUserId, before, snapshotAssembler.snapshot(issue, items));
    }

    @Override
    public ProjectOutsourcingIssueDO getIssue(Long id) {
        return issueMapper.selectVisibleById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectOutsourcingIssueDetailDTO getIssueDetail(Long id) {
        ProjectOutsourcingIssueDO issue = issueMapper.selectVisibleById(id);
        if (issue == null) {
            return null;
        }
        List<ProjectOutsourcingIssueItemDO> items = issueItemMapper.selectListByIssueId(id);
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(
                orderItemMapper.selectListByOrderId(issue.getOrderId()));
        List<Long> orderItemIds = new ArrayList<>(orderItemById.keySet());
        Map<Long, BigDecimal> confirmedByItem = issueItemMapper.sumConfirmedNetQuantityByOrderItemIds(
                orderItemIds);
        List<ProjectOutsourcingIssueDetailDTO.Item> details = new ArrayList<>(items.size());
        for (ProjectOutsourcingIssueItemDO item : items) {
            ProjectOutsourcingOrderItemDO orderItem = orderItemById.get(item.getOrderItemId());
            if (orderItem == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            BigDecimal cancelled = orderItem.getCancelledQuantity() == null
                    ? BigDecimal.ZERO : orderItem.getCancelledQuantity();
            BigDecimal confirmed = confirmedByItem.getOrDefault(item.getOrderItemId(), BigDecimal.ZERO);
            details.add(ProjectOutsourcingIssueDetailDTO.Item.builder().item(item)
                    .plannedQuantity(orderItem.getPlannedQuantity())
                    .cancelledQuantity(cancelled)
                    .confirmedNetQuantity(confirmed)
                    .remainingIssueQuantity(orderItem.getPlannedQuantity().subtract(cancelled).subtract(confirmed))
                    .build());
        }
        return ProjectOutsourcingIssueDetailDTO.builder().issue(issue).items(details).build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getFractionalOrderItemIds(Long orderId) {
        ProjectOutsourcingOrderDO order = requireVisibleOrder(orderId);
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(order);
        List<ProjectOutsourcingOrderItemDO> inputs = orderItemMapper.selectListByOrderId(order.getId()).stream()
                .filter(item -> ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(item.getItemRole()))
                .collect(Collectors.toList());
        if (inputs.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> inputIds = inputs.stream().map(ProjectOutsourcingOrderItemDO::getId).collect(Collectors.toList());
        Map<Long, BigDecimal> confirmedByItem = issueItemMapper.sumConfirmedNetQuantityByOrderItemIds(inputIds);
        return inputs.stream()
                .filter(item -> hasFractionalOrderFacts(item, confirmedByItem.get(item.getId())))
                .map(item -> item.getId().toString())
                .collect(Collectors.toList());
    }

    private static boolean hasFractionalOrderFacts(ProjectOutsourcingOrderItemDO item, BigDecimal confirmedNet) {
        return hasFraction(item.getPlannedQuantity()) || hasFraction(item.getCancelledQuantity())
                || hasFraction(confirmedNet);
    }

    private static boolean hasFraction(BigDecimal value) {
        return value != null && value.stripTrailingZeros().scale() > 0;
    }

    @Override
    public List<ProjectOutsourcingIssueItemDO> getIssueItems(Long issueId) {
        if (issueMapper.selectVisibleById(issueId) == null) {
            return Collections.emptyList();
        }
        return issueItemMapper.selectListByIssueId(issueId);
    }

    @Override
    public PageResult<ProjectOutsourcingIssueDO> getIssuePage(ProjectOutsourcingIssuePageDTO request) {
        return issueMapper.selectPage(request);
    }

    private void validateIssueNoUnique(String issueNo, Long selfId) {
        ProjectOutsourcingIssueDO existing = issueMapper.selectByIssueNo(issueNo);
        if (existing != null && !Objects.equals(existing.getId(), selfId)) {
            throw exception(OUTSOURCING_ISSUE_NO_DUPLICATE);
        }
    }

    private void requireIssueableOrder(ProjectOutsourcingOrderDO order) {
        if (!RELEASED.equals(order.getStatus()) && !IN_PROGRESS.equals(order.getStatus())
                && !PARTIALLY_RECEIVED.equals(order.getStatus())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexOrderItems(
            List<ProjectOutsourcingOrderItemDO> orderItems) {
        Map<Long, ProjectOutsourcingOrderItemDO> values = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            values.put(item.getId(), item);
        }
        return values;
    }

    private void validateItemsAgainstOrder(List<ProjectOutsourcingIssueItemDTO> requests,
                                           Map<Long, ProjectOutsourcingOrderItemDO> orderItems) {
        List<ProjectOutsourcingQuantityPolicy.Candidate> candidates = new ArrayList<>();
        for (ProjectOutsourcingIssueItemDTO request : requests) {
            ProjectOutsourcingOrderItemDO orderItem = orderItems.get(request.getOrderItemId());
            if (orderItem == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            candidates.add(new ProjectOutsourcingQuantityPolicy.Candidate(orderItem.getId(),
                    orderItem.getItemRole(), request.getSourceWarehouseCode(), request.getQuantity()));
        }
        quantityPolicy.validateAndAggregateCandidates(candidates);
    }

    private void validateDraftFractionalQuantities(List<ProjectOutsourcingIssueItemDTO> requests,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItems, List<ProjectOutsourcingIssueItemDO> oldItems) {
        List<ProjectOutsourcingIssueItemDTO> fractionalRequests = requests.stream()
                .filter(item -> hasFraction(item.getQuantity())).collect(Collectors.toList());
        if (fractionalRequests.isEmpty()) {
            return;
        }
        Map<Long, Map<BigDecimal, Integer>> oldFractionsByItem = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueItemDO item : oldItems) {
            if (hasFraction(item.getQuantity())) {
                oldFractionsByItem.computeIfAbsent(item.getOrderItemId(), id -> new LinkedHashMap<>())
                        .merge(item.getQuantity().stripTrailingZeros(), 1, Integer::sum);
            }
        }

        TreeSet<Long> needsConfirmedFacts = new TreeSet<>();
        for (ProjectOutsourcingIssueItemDTO request : fractionalRequests) {
            Long itemId = request.getOrderItemId();
            if (!hasFractionalOrderFacts(orderItems.get(itemId), null)
                    && !consumeDraftFraction(request, oldFractionsByItem)) {
                needsConfirmedFacts.add(itemId);
            }
        }
        if (needsConfirmedFacts.isEmpty()) {
            return;
        }

        Map<Long, BigDecimal> confirmed = issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                new ArrayList<>(needsConfirmedFacts));
        if (needsConfirmedFacts.stream().anyMatch(id -> !hasFraction(confirmed.get(id)))) {
            throw new ServiceException(OUTSOURCING_QUANTITY_INVALID.getCode(),
                    "外协发料草稿保存失败：普通订单明细的发料数量须为正整数");
        }
    }

    private static boolean consumeDraftFraction(ProjectOutsourcingIssueItemDTO request,
            Map<Long, Map<BigDecimal, Integer>> oldFractionsByItem) {
        Map<BigDecimal, Integer> amounts = oldFractionsByItem.getOrDefault(
                request.getOrderItemId(), Collections.emptyMap());
        BigDecimal quantity = request.getQuantity().stripTrailingZeros();
        Integer count = amounts.get(quantity);
        if (count == null || count == 0) {
            return false;
        }
        amounts.put(quantity, count - 1);
        return true;
    }

    private List<ProjectOutsourcingIssueItemDO> prepareItems(List<ProjectOutsourcingIssueItemDTO> requests,
            ProjectOutsourcingOrderDO order, Map<Long, ProjectOutsourcingOrderItemDO> orderItems) {
        List<ProjectOutsourcingIssueItemDO> values = new ArrayList<>();
        for (ProjectOutsourcingIssueItemDTO request : requests) {
            ProjectOutsourcingOrderItemDO source = orderItems.get(request.getOrderItemId());
            ProjectOutsourcingIssueItemDO item = ProjectOutsourcingIssueItemDO.builder()
                    .orderItemId(source.getId()).materialId(source.getMaterialId())
                    .materialCodeSnapshot(source.getMaterialCodeSnapshot())
                    .materialNameSnapshot(source.getMaterialNameSnapshot())
                    .specModelSnapshot(source.getSpecModelSnapshot()).unitSnapshot(source.getUnitSnapshot())
                    .quantity(request.getQuantity()).build();
            item.setTenantId(TenantContextHolder.getRequiredTenantId());
            values.add(item);
        }
        return values;
    }

    private List<ProjectOutsourcingIssueItemDO> replaceItems(Long issueId,
            List<ProjectOutsourcingIssueItemDO> oldItems, List<ProjectOutsourcingIssueItemDO> values) {
        if (!oldItems.isEmpty()) {
            requireExactRows(issueItemMapper.deleteByIssueId(issueId), oldItems.size());
        }
        for (ProjectOutsourcingIssueItemDO item : values) {
            item.setIssueId(issueId);
            requireSingleRow(issueItemMapper.insert(item));
            requireGeneratedId(item.getId());
        }
        return values;
    }

    private void validatePersistedItems(List<ProjectOutsourcingIssueItemDO> items,
                                        Map<Long, ProjectOutsourcingOrderItemDO> orderItems,
                                        ProjectOutsourcingOrderDO order) {
        if (items == null || items.isEmpty()) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        List<ProjectOutsourcingQuantityPolicy.Candidate> candidates = new ArrayList<>();
        for (ProjectOutsourcingIssueItemDO item : items) {
            ProjectOutsourcingOrderItemDO orderItem = orderItems.get(item.getOrderItemId());
            if (orderItem == null || !Objects.equals(item.getMaterialId(), orderItem.getMaterialId())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            candidates.add(new ProjectOutsourcingQuantityPolicy.Candidate(orderItem.getId(),
                    orderItem.getItemRole(), item.getSourceWarehouseCode(), item.getQuantity()));
        }
        quantityPolicy.validateAndAggregateCandidates(candidates);
    }

    private void validateConfirmedQuantities(List<ProjectOutsourcingIssueItemDO> items,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItems, String productName) {
        // 上一步已拒绝重复的订单明细。锁定明细与详情页顺序一致，保留各行的位置。
        Map<Long, Integer> rowIndexes = new LinkedHashMap<>();
        for (int index = 0; index < items.size(); index++) {
            rowIndexes.put(items.get(index).getOrderItemId(), index);
        }
        List<Long> ids = new ArrayList<>(new TreeSet<>(rowIndexes.keySet()));
        Map<Long, BigDecimal> confirmed = issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                ids);
        String displayName = StrUtil.blankToDefault(productName, "未命名产品");
        for (Long id : ids) {
            int index = rowIndexes.get(id);
            String rowLabel = "发出明细第 " + (index + 1) + " 行（" + displayName + "）";
            quantityPolicy.validateIssueCandidate(orderItems.get(id),
                    confirmed.getOrDefault(id, BigDecimal.ZERO), items.get(index).getQuantity(), rowLabel);
        }
    }

    private void requireReversible(List<ProjectOutsourcingIssueItemDO> items) {
        if (items == null || items.isEmpty()) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
    }
    private ProjectOutsourcingIssueDO requireVisibleIssue(Long id) {
        ProjectOutsourcingIssueDO issue = issueMapper.selectVisibleById(id);
        if (issue == null) {
            throw exception(OUTSOURCING_ISSUE_NOT_EXISTS);
        }
        return issue;
    }

    private ProjectOutsourcingIssueDO requireDeleteVisibleIssue(Long id) {
        ProjectOutsourcingIssueDO issue = issueMapper.selectVisibleById(id);
        if (issue == null) {
            issue = issueMapper.selectVisibleByIdIncludingDeleted(id);
        }
        if (issue == null) {
            throw exception(OUTSOURCING_ISSUE_NOT_EXISTS);
        }
        return issue;
    }

    private ProjectOutsourcingIssueDO requireLockedIssue(Long id) {
        ProjectOutsourcingIssueDO issue = issueMapper.selectByIdForUpdate(id);
        if (issue == null) {
            throw exception(OUTSOURCING_ISSUE_NOT_EXISTS);
        }
        return issue;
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

    private void requireSameOrderContext(ProjectOutsourcingOrderDO visible, ProjectOutsourcingOrderDO locked) {
        if (!Objects.equals(visible.getId(), locked.getId())
                || !Objects.equals(visible.getTenantId(), locked.getTenantId())
                || !Objects.equals(visible.getProjectId(), locked.getProjectId())
                || !Objects.equals(visible.getPlanApprovalId(), locked.getPlanApprovalId())
                || !Objects.equals(visible.getVendorId(), locked.getVendorId())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    private void requireSameIssueContext(ProjectOutsourcingIssueDO visible, ProjectOutsourcingIssueDO locked) {
        if (!Objects.equals(visible.getOrderId(), locked.getOrderId())
                || !Objects.equals(visible.getProjectId(), locked.getProjectId())) {
            throw exception(OUTSOURCING_ISSUE_STATUS_INVALID);
        }
    }

    private void requireIssueOrderContext(ProjectOutsourcingIssueDO issue, ProjectOutsourcingOrderDO order) {
        if (!Objects.equals(issue.getOrderId(), order.getId())
                || !Objects.equals(issue.getProjectId(), order.getProjectId())) {
            throw exception(OUTSOURCING_ISSUE_STATUS_INVALID);
        }
    }

    private void requireDraft(ProjectOutsourcingIssueDO issue) {
        if (!DRAFT.equals(issue.getStatus())) {
            throw exception(OUTSOURCING_ISSUE_STATUS_INVALID);
        }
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

    private void createLog(ProjectOutsourcingIssueDO issue, String actionType, String actionName,
            String reason, Long operatorUserId, Map<String, Object> before, Map<String, Object> after) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(issue.getId()).projectId(issue.getProjectId())
                .actionType(actionType).actionName(actionName).reason(reason).operatorUserId(operatorUserId)
                .beforeSnapshot(before).afterSnapshot(after).remark(reason).build());
    }

}
