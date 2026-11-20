package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Validated
public class ProjectFulfillmentProgressServiceImpl implements ProjectFulfillmentProgressService {

    private static final BigDecimal MAX_DECIMAL_18_4_EXCLUSIVE = new BigDecimal("100000000000000");

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectLifecycleService projectLifecycleService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void validateInboundReady(Long projectId, List<ProjectProductInboundItemDO> items) {
        Map<Long, BigDecimal> requestedByAcceptanceId = groupRequestedQuantities(items);
        ProjectBaseDO project = validateProjectExistsForUpdate(projectId);
        boolean repairUnderRework = isRepair(project) && ProjectMainStatusEnum.REWORKING.getStatus().equals(project.getStatus());
        if (!StrUtil.equalsAny(project.getStatus(), ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(),
                ProjectMainStatusEnum.PENDING_INBOUND.getStatus(),
                ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus()) && !repairUnderRework) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        for (Map.Entry<Long, BigDecimal> request : requestedByAcceptanceId.entrySet()) {
            ProjectAcceptanceRecordDO acceptance = projectAcceptanceRecordMapper
                    .selectByIdForUpdate(request.getKey());
            validateInboundAcceptance(projectId, acceptance);
            BigDecimal consumed = defaultDecimal(projectProductInboundItemMapper
                    .sumConfirmedQtyByAcceptanceRecordIdForUpdate(request.getKey()));
            BigDecimal available = acceptance.getQualifiedQty().subtract(consumed);
            if (consumed.compareTo(BigDecimal.ZERO) < 0 || available.compareTo(BigDecimal.ZERO) < 0
                    || request.getValue().compareTo(available) > 0) {
                throw exception(PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void validateOutboundReady(Long projectId) {
        ProjectBaseDO project = validateProjectExistsForUpdate(projectId);
        boolean repairCanShipEarly = isRepair(project) && StrUtil.equalsAny(project.getStatus(),
                ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), ProjectMainStatusEnum.REWORKING.getStatus(),
                ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus());
        if (!StrUtil.equalsAny(project.getStatus(), ProjectMainStatusEnum.PENDING_OUTBOUND.getStatus(),
                ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus()) && !repairCanShipEarly) {
            if (isRepair(project)) {
                throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(),
                        "成品出库确认失败：当前维修项目状态为“{}”，无法确认出库",
                        projectStatusName(project.getStatus()));
            }
            throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(),
                    "当前项目状态为“{}”，仅“待发货”或“部分发货”状态可确认出库，请先完成验收和成品入库",
                    projectStatusName(project.getStatus()));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockProjectForUpdate(Long projectId) {
        validateProjectExistsForUpdate(projectId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void validateOutboundQuantity(Long projectId, BigDecimal requestedQty) {
        ProjectBaseDO project = validateProjectExistsForUpdate(projectId);
        if (!isPositiveDecimal18Scale4(project.getProductQty())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        BigDecimal inboundQty = defaultDecimal(projectProductInboundMapper
                .sumConfirmedQtyByProjectIdForUpdate(projectId));
        BigDecimal outboundQty = defaultDecimal(projectProductOutboundMapper
                .sumConfirmedQtyByProjectIdForUpdate(projectId));
        validateAggregateQuantity(inboundQty, project.getProductQty());
        validateAggregateQuantity(outboundQty, inboundQty);
        BigDecimal remainingQty = inboundQty.subtract(outboundQty);
        if (requestedQty == null || requestedQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), "本次出库数量必须大于0");
        }
        if (requestedQty.compareTo(remainingQty) > 0) {
            throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(),
                    "本次出库数量{}超过剩余可出库数量{}（项目总量{}，已确认入库{}，已确认出库{}），请调整出库明细数量",
                    requestedQty.stripTrailingZeros().toPlainString(), remainingQty.stripTrailingZeros().toPlainString(),
                    project.getProductQty().stripTrailingZeros().toPlainString(),
                    inboundQty.stripTrailingZeros().toPlainString(), outboundQty.stripTrailingZeros().toPlainString());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcileAfterAcceptance(Long projectId, Long operatorUserId) {
        reconcile(projectId, operatorUserId, "acceptance_fulfillment_reconcile", "验收后履约状态回算", false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcileAfterRework(Long projectId, Long operatorUserId) {
        reconcile(projectId, operatorUserId, "rework_fulfillment_reconcile", "返修后履约状态回算", false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcileAfterInbound(Long projectId, Long operatorUserId) {
        reconcile(projectId, operatorUserId, "product_inbound_reconcile", "成品入库状态回算", true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reconcileAfterOutbound(Long projectId, Long operatorUserId) {
        reconcile(projectId, operatorUserId, "product_outbound_reconcile", "成品出库状态回算", false);
    }

    private Map<Long, BigDecimal> groupRequestedQuantities(List<ProjectProductInboundItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        }
        Map<Long, BigDecimal> grouped = new TreeMap<>();
        for (ProjectProductInboundItemDO item : items) {
            if (item == null || !isPositiveDecimal18Scale4(item.getQty())) {
                throw exception(PRODUCT_INBOUND_QUANTITY_INVALID);
            }
            if (item.getAcceptanceRecordId() == null) {
                throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
            }
            grouped.merge(item.getAcceptanceRecordId(), item.getQty(), BigDecimal::add);
        }
        return grouped;
    }

    private void validateInboundAcceptance(Long projectId, ProjectAcceptanceRecordDO acceptance) {
        if (acceptance == null || !projectId.equals(acceptance.getProjectId())
                || !isPositiveDecimal18Scale4(acceptance.getQualifiedQty())) {
            throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        }
        boolean qualified = ProjectAcceptanceStatusEnum.QUALIFIED.getStatus().equals(acceptance.getStatus())
                && ProjectAcceptanceResultEnum.QUALIFIED.getResult().equals(acceptance.getResult());
        boolean mixed = ProjectAcceptanceStatusEnum.MIXED.getStatus().equals(acceptance.getStatus())
                && ProjectAcceptanceResultEnum.MIXED.getResult().equals(acceptance.getResult());
        if (!qualified && !mixed) {
            throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        }
    }

    private void reconcile(Long projectId, Long operatorUserId, String actionType, String actionName,
            boolean inboundChanged) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
        ProjectBaseDO project = validateProjectExistsForUpdate(projectId);
        ProjectMainStatusEnum targetStatus = resolveTargetStatus(project, inboundChanged && isRepair(project));
        if (targetStatus.getStatus().equals(project.getStatus())) {
            return;
        }
        projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(projectId)
                .targetStatus(targetStatus.getStatus())
                .actionType(actionType)
                .actionName(actionName)
                .reason(actionName)
                .operatorUserId(operatorUserId)
                .build());
    }

    private ProjectMainStatusEnum resolveTargetStatus(ProjectBaseDO project, boolean checkRepairInboundCoverage) {
        ProjectMainStatusEnum qualityStatus = resolveOpenQualityStatus(project, checkRepairInboundCoverage);
        if (qualityStatus != null && !checkRepairInboundCoverage) {
            return qualityStatus;
        }
        if ((qualityStatus == null && !ProjectAcceptanceProgressEnum.COMPLETED.getProgress().equals(project.getAcceptanceStatus()))
                || !isPositiveDecimal18Scale4(project.getProductQty())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        BigDecimal inboundQty = defaultDecimal(projectProductInboundMapper
                .sumConfirmedQtyByProjectIdForUpdate(project.getId()));
        validateAggregateQuantity(inboundQty, project.getProductQty());
        if (qualityStatus != null || inboundQty.compareTo(project.getProductQty()) < 0) {
            // 维修项目验收未完成时也可发货。入库冲销仍须覆盖已经确认的出库数量。
            if (checkRepairInboundCoverage) {
                BigDecimal outboundQty = defaultDecimal(projectProductOutboundMapper
                        .sumConfirmedQtyByProjectIdForUpdate(project.getId()));
                if (outboundQty.compareTo(inboundQty) > 0) {
                    throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(),
                            "成品入库状态回算失败：已确认出库数量{}超过有效入库数量{}",
                            outboundQty.stripTrailingZeros().toPlainString(), inboundQty.stripTrailingZeros().toPlainString());
                }
                validateAggregateQuantity(outboundQty, inboundQty);
            }
            if (qualityStatus != null) {
                return qualityStatus;
            }
            return inboundQty.signum() == 0 ? ProjectMainStatusEnum.PENDING_INBOUND : ProjectMainStatusEnum.PARTIAL_INBOUND;
        }
        BigDecimal outboundQty = defaultDecimal(projectProductOutboundMapper
                .sumConfirmedQtyByProjectIdForUpdate(project.getId()));
        validateAggregateQuantity(outboundQty, inboundQty);
        if (outboundQty.compareTo(BigDecimal.ZERO) == 0) {
            return ProjectMainStatusEnum.PENDING_OUTBOUND;
        }
        return outboundQty.compareTo(inboundQty) < 0
                ? ProjectMainStatusEnum.PARTIAL_OUTBOUND : ProjectMainStatusEnum.DELIVERED;
    }

    private ProjectMainStatusEnum resolveOpenQualityStatus(ProjectBaseDO project, boolean repairInboundChanged) {
        // 维修入库及其冲销不改变返工状态，沿用已锁项目状态，避免读到加锁前的事务快照。
        boolean reworking = repairInboundChanged
                ? ProjectMainStatusEnum.REWORKING.getStatus().equals(project.getStatus())
                : projectReworkRecordMapper.existsActiveRectificationByProjectId(project.getId());
        if (reworking) {
            return ProjectMainStatusEnum.REWORKING;
        }
        if (StrUtil.equalsAny(project.getAcceptanceStatus(), ProjectAcceptanceProgressEnum.PENDING.getProgress(),
                ProjectAcceptanceProgressEnum.PARTIAL.getProgress())) {
            return ProjectMainStatusEnum.PENDING_ACCEPTANCE;
        }
        return null;
    }

    private boolean isRepair(ProjectBaseDO project) {
        return ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType());
    }

    private void validateAggregateQuantity(BigDecimal actual, BigDecimal maximum) {
        if (actual.compareTo(BigDecimal.ZERO) < 0 || actual.compareTo(maximum) > 0) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private ProjectBaseDO validateProjectExistsForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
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

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String projectStatusName(String status) {
        return Arrays.stream(ProjectMainStatusEnum.values())
                .filter(item -> item.getStatus().equals(status))
                .map(ProjectMainStatusEnum::getName)
                .findFirst()
                .orElse(status);
    }

}
