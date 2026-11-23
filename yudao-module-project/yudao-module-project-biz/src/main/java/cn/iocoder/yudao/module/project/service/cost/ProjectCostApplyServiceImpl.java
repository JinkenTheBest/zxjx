package cn.iocoder.yudao.module.project.service.cost;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectApplicationSubmittedEvent;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalProgressService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectCostApplyServiceImpl implements ProjectCostApplyService {

    public static final String PROCESS_KEY = "project_cost_apply";
    private static final String APPLY_NO_PREFIX = "FY-";

    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private BpmProcessInstanceApi processInstanceApi;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectApplicationActionPolicy applicationActionPolicy;
    @Resource
    private ProjectApplicationApprovalProgressService approvalProgressService;
    @Resource
    private ProjectStatsService projectStatsService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCostApply(Long loginUserId, Long loginDeptId, ProjectCostApplySaveReqVO createReqVO) {
        validateOperatorUserId(loginUserId);
        createReqVO.setApplicantUserId(loginUserId);
        createReqVO.setApplicantDeptId(loginDeptId);
        return createCostApplyInternal(createReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMyCostApply(Long loginUserId, Long loginDeptId, ProjectCostApplySaveReqVO createReqVO) {
        return createCostApply(loginUserId, loginDeptId, createReqVO);
    }

    private Long createCostApplyInternal(ProjectCostApplySaveReqVO createReqVO) {
        validateAmount(createReqVO.getAmount());
        if (StrUtil.isBlank(createReqVO.getApplyNo())) {
            createReqVO.setApplyNo(generateApplyNo());
        }
        validateProjectExistsForWrite(createReqVO.getProjectId());
        validateApplyNoUnique(null, createReqVO.getApplyNo());
        ProjectCostApplyDO costApply = BeanUtils.toBean(createReqVO, ProjectCostApplyDO.class);
        applyTax(costApply, null, createReqVO.getTaxRate(), "费用申请新增失败");
        costApply.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        costApply.setVersionNo(1);
        costApply.setLatestFlag(true);
        requireSingleRowWrite("createCostApply.insert", projectCostApplyMapper.insert(costApply));
        projectCustomIndexService.refreshIndex(PROCESS_KEY, costApply.getId(), createReqVO.getCustomData());
        return costApply.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCostApply(Long loginUserId, ProjectCostApplySaveReqVO updateReqVO) {
        validateOperatorUserId(loginUserId);
        ProjectCostApplyDO dbCostApply = validateCostApplyExistsForUpdate(updateReqVO.getId());
        applicationActionPolicy.assertOwner(loginUserId, dbCostApply.getCreator());
        validateProjectExistsForWrite(updateReqVO.getProjectId());
        validateDraft(dbCostApply);
        validateLatest(dbCostApply);
        if (StrUtil.isBlank(updateReqVO.getApplyNo())) {
            updateReqVO.setApplyNo(dbCostApply.getApplyNo());
        }
        validateApplyNoUnique(updateReqVO.getId(), updateReqVO.getApplyNo());
        validateAmount(updateReqVO.getAmount());
        ProjectCostApplyDO updateObj = BeanUtils.toBean(updateReqVO, ProjectCostApplyDO.class);
        applyTax(updateObj, dbCostApply.getTaxRate(), updateReqVO.getTaxRate(), "费用申请修改失败");
        updateObj.setApplicantUserId(dbCostApply.getApplicantUserId());
        updateObj.setApplicantDeptId(dbCostApply.getApplicantDeptId());
        requireSingleRowWrite("updateCostApply.update", projectCostApplyMapper.updateById(updateObj));
        projectCustomIndexService.refreshIndex(PROCESS_KEY, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCostApply(Long operatorUserId, Long id) {
        validateOperatorUserId(operatorUserId);
        ProjectCostApplyDO dbCostApply = validateCostApplyExistsForUpdate(id);
        applicationActionPolicy.assertOwner(operatorUserId, dbCostApply.getCreator());
        validateDraft(dbCostApply);
        validateLatest(dbCostApply);
        Map<String, Object> beforeSnapshot = buildCostApplySnapshot(dbCostApply);
        Map<String, Object> afterSnapshot = buildDeletedSnapshot(dbCostApply);
        requireSingleRowWrite("deleteCostApply.delete", projectCostApplyMapper.deleteById(id));
        projectCustomIndexService.deleteIndex(PROCESS_KEY, id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(id)
                .projectId(dbCostApply.getProjectId())
                .actionType("cost_apply_delete")
                .actionName("删除费用申请草稿")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawCostApply(Long operatorUserId, Long id, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = validateWithdrawReason(reason);
        ProjectCostApplyDO dbCostApply = validateCostApplyExistsForUpdate(id);
        applicationActionPolicy.assertOwner(operatorUserId, dbCostApply.getCreator());
        validateLatest(dbCostApply);
        validateWithdrawable(dbCostApply);
        approvalProgressService.assertNoCompletedApprovalTask(dbCostApply.getProcessInstanceId());
        Map<String, Object> beforeSnapshot = buildCostApplySnapshot(dbCostApply);
        processInstanceApi.cancelProcessInstanceByAdmin(operatorUserId, dbCostApply.getProcessInstanceId(),
                normalizedReason);
        requireSingleRowWrite("withdrawCostApply.updateStatus", projectCostApplyMapper.updateById(
                ProjectCostApplyDO.builder().id(id)
                        .approvalStatus(ProjectApprovalStatusEnum.WITHDRAWN.getStatus())
                        .processInstanceId(dbCostApply.getProcessInstanceId()).build()));
        Map<String, Object> afterSnapshot = buildCostApplySnapshot(dbCostApply,
                ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), dbCostApply.getProcessInstanceId(),
                dbCostApply.getLatestFlag());
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY).bizId(id).projectId(dbCostApply.getProjectId())
                .actionType("cost_apply_withdraw").actionName("撤回费用申请")
                .reason(normalizedReason).operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot).afterSnapshot(afterSnapshot).build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitCostApply(Long userId, Long id, Map<String, List<Long>> startUserSelectAssignees) {
        validateOperatorUserId(userId);
        ProjectCostApplyDO dbCostApply = validateCostApplyExistsForUpdate(id);
        applicationActionPolicy.assertOwner(userId, dbCostApply.getCreator());
        validateLatest(dbCostApply);
        submitCostApply(userId, dbCostApply, startUserSelectAssignees,
                "submitCostApply.markProcessing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitMyCostApply(Long loginUserId, Long id, Map<String, List<Long>> startUserSelectAssignees) {
        validateOperatorUserId(loginUserId);
        ProjectCostApplyDO dbCostApply = validateCostApplyExistsForUpdate(id);
        applicationActionPolicy.assertOwner(loginUserId, dbCostApply.getCreator());
        validateLatest(dbCostApply);
        submitCostApply(loginUserId, dbCostApply, startUserSelectAssignees,
                "submitMyCostApply.markProcessing");
    }

    private String submitCostApply(Long userId, ProjectCostApplyDO dbCostApply,
            Map<String, List<Long>> startUserSelectAssignees, String persistenceOperation) {
        String processInstanceId = createProcessAndMarkProcessing(userId, dbCostApply, startUserSelectAssignees,
                persistenceOperation);
        publishSubmittedEvent(dbCostApply);
        createSubmitOperationLog(userId, dbCostApply, processInstanceId);
        return processInstanceId;
    }

    private String createProcessAndMarkProcessing(Long userId, ProjectCostApplyDO dbCostApply,
            Map<String, List<Long>> startUserSelectAssignees, String persistenceOperation) {
        validateDraft(dbCostApply);
        projectPlanApprovalGateService.validateApprovedPlan(dbCostApply.getProjectId(),
                dbCostApply.getPlanApprovalId());
        String processInstanceId = processInstanceApi.createProcessInstance(userId, buildProcessReqDTO(dbCostApply,
                startUserSelectAssignees));
        requireSingleRowWrite(persistenceOperation, projectCostApplyMapper.updateById(ProjectCostApplyDO.builder()
                .id(dbCostApply.getId())
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId(processInstanceId)
                .build()));
        return processInstanceId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long changeCostApply(Long userId, ProjectCostApplyChangeReqVO changeReqVO) {
        validateOperatorUserId(userId);
        validateAmount(changeReqVO.getAmount());
        if (StrUtil.isBlank(changeReqVO.getApplyNo())) {
            changeReqVO.setApplyNo(generateApplyNo());
        }
        ProjectCostApplyDO source = validateCostApplyExists(changeReqVO.getId());
        applicationActionPolicy.assertOwner(userId, source.getCreator());
        validateProjectExistsForWrite(source.getProjectId());
        ProjectCostApplyDO oldCostApply = validateCostApplyExistsForUpdate(source.getId());
        if (!Objects.equals(source.getProjectId(), oldCostApply.getProjectId())) {
            throw exception(COST_APPLY_STATUS_INVALID);
        }
        applicationActionPolicy.assertOwner(userId, oldCostApply.getCreator());
        validateLatest(oldCostApply);
        validateApprovedForChange(oldCostApply);
        validateApplyNoUnique(null, changeReqVO.getApplyNo());

        ProjectCostApplyDO newCostApply = BeanUtils.toBean(changeReqVO, ProjectCostApplyDO.class);
        applyTax(newCostApply, oldCostApply.getTaxRate(), changeReqVO.getTaxRate(), "费用申请变更重提失败");
        requireSingleRowWrite("changeCostApply.supersedeSource",
                projectCostApplyMapper.updateById(ProjectCostApplyDO.builder()
                .id(oldCostApply.getId())
                .approvalStatus(ProjectApprovalStatusEnum.SUPERSEDED.getStatus())
                .processInstanceId(oldCostApply.getProcessInstanceId())
                .latestFlag(false)
                .build()));
        newCostApply.setId(null);
        newCostApply.setProjectId(oldCostApply.getProjectId());
        newCostApply.setApplicantUserId(oldCostApply.getApplicantUserId());
        newCostApply.setApplicantDeptId(oldCostApply.getApplicantDeptId());
        newCostApply.setRootApplyId(resolveRootApplyId(oldCostApply));
        newCostApply.setParentApplyId(oldCostApply.getId());
        newCostApply.setVersionNo(resolveNextVersionNo(oldCostApply));
        newCostApply.setLatestFlag(true);
        newCostApply.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        newCostApply.setProcessInstanceId(null);
        requireSingleRowWrite("changeCostApply.insertSuccessor", projectCostApplyMapper.insert(newCostApply));
        String newProcessInstanceId = createProcessAndMarkProcessing(userId, newCostApply,
                changeReqVO.getStartUserSelectAssignees(), "changeCostApply.markSuccessorProcessing");
        if (ProjectApprovalStatusEnum.CONFIRMED.getStatus().equals(oldCostApply.getApprovalStatus())) {
            DataPermissionUtils.executeIgnore(() -> projectStatsService.recalculateProjectCost(oldCostApply.getProjectId()));
        }
        projectCustomIndexService.refreshIndex(PROCESS_KEY, newCostApply.getId(), changeReqVO.getCustomData());
        publishSubmittedEvent(newCostApply);
        createChangeOperationLog(userId, oldCostApply, newCostApply, newProcessInstanceId);
        return newCostApply.getId();
    }

    private void publishSubmittedEvent(ProjectCostApplyDO costApply) {
        applicationEventPublisher.publishEvent(new ProjectApplicationSubmittedEvent(
                ProjectBizTypeConstants.COST_APPLY, costApply.getId()));
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void createSubmitOperationLog(Long operatorUserId, ProjectCostApplyDO costApply,
            String processInstanceId) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(costApply.getId())
                .projectId(costApply.getProjectId())
                .actionType("cost_apply_submit")
                .actionName("提交费用申请")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildCostApplySnapshot(costApply))
                .afterSnapshot(buildCostApplySnapshot(costApply,
                        ProjectApprovalStatusEnum.PROCESSING.getStatus(), processInstanceId,
                        costApply.getLatestFlag()))
                .build());
    }

    private void createChangeOperationLog(Long operatorUserId, ProjectCostApplyDO source,
            ProjectCostApplyDO successor, String successorProcessInstanceId) {
        Map<String, Object> beforeSnapshot = new LinkedHashMap<>();
        putCostApplySnapshot(beforeSnapshot, "source", source, source.getApprovalStatus(),
                source.getProcessInstanceId(), source.getLatestFlag());
        Map<String, Object> afterSnapshot = new LinkedHashMap<>();
        putCostApplySnapshot(afterSnapshot, "source", source,
                ProjectApprovalStatusEnum.SUPERSEDED.getStatus(), source.getProcessInstanceId(), false);
        putCostApplySnapshot(afterSnapshot, "successor", successor,
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), successorProcessInstanceId, true);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(source.getId())
                .projectId(source.getProjectId())
                .actionType("cost_apply_change")
                .actionName("变更费用申请")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    private Map<String, Object> buildDeletedSnapshot(ProjectCostApplyDO costApply) {
        Map<String, Object> snapshot = buildCostApplySnapshot(costApply);
        snapshot.put("deleted", true);
        return snapshot;
    }

    private Map<String, Object> buildCostApplySnapshot(ProjectCostApplyDO costApply) {
        return buildCostApplySnapshot(costApply, costApply.getApprovalStatus(),
                costApply.getProcessInstanceId(), costApply.getLatestFlag());
    }

    private Map<String, Object> buildCostApplySnapshot(ProjectCostApplyDO costApply, String approvalStatus,
            String processInstanceId, Boolean latestFlag) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        putCostApplySnapshot(snapshot, "", costApply, approvalStatus, processInstanceId, latestFlag);
        return snapshot;
    }

    private void putCostApplySnapshot(Map<String, Object> snapshot, String prefix, ProjectCostApplyDO costApply,
            String approvalStatus, String processInstanceId, Boolean latestFlag) {
        snapshot.put(snapshotKey(prefix, "id"), costApply.getId());
        snapshot.put(snapshotKey(prefix, "rootApplyId"), costApply.getRootApplyId());
        snapshot.put(snapshotKey(prefix, "parentApplyId"), costApply.getParentApplyId());
        snapshot.put(snapshotKey(prefix, "versionNo"), costApply.getVersionNo());
        snapshot.put(snapshotKey(prefix, "latestFlag"), latestFlag);
        snapshot.put(snapshotKey(prefix, "applyNo"), costApply.getApplyNo());
        snapshot.put(snapshotKey(prefix, "projectId"), costApply.getProjectId());
        snapshot.put(snapshotKey(prefix, "planApprovalId"), costApply.getPlanApprovalId());
        snapshot.put(snapshotKey(prefix, "applicantUserId"), costApply.getApplicantUserId());
        snapshot.put(snapshotKey(prefix, "applicantDeptId"), costApply.getApplicantDeptId());
        snapshot.put(snapshotKey(prefix, "costType"), costApply.getCostType());
        snapshot.put(snapshotKey(prefix, "amount"), costApply.getAmount());
        snapshot.put(snapshotKey(prefix, "taxRate"), costApply.getTaxRate());
        snapshot.put(snapshotKey(prefix, "netAmount"), costApply.getNetAmount());
        snapshot.put(snapshotKey(prefix, "effectiveAmount"), costApply.getEffectiveAmount());
        snapshot.put(snapshotKey(prefix, "occurDate"), costApply.getOccurDate());
        snapshot.put(snapshotKey(prefix, "description"), costApply.getDescription());
        snapshot.put(snapshotKey(prefix, "processInstanceId"), processInstanceId);
        snapshot.put(snapshotKey(prefix, "approvalStatus"), approvalStatus);
        snapshot.put(snapshotKey(prefix, "aiRiskLevel"), costApply.getAiRiskLevel());
        snapshot.put(snapshotKey(prefix, "customData"), deepCopyCustomData(costApply.getCustomData()));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deepCopyCustomData(Map<String, Object> customData) {
        if (customData == null) {
            return null;
        }
        return (Map<String, Object>) deepCopyCustomDataValue(customData, new IdentityHashMap<>());
    }

    private Object deepCopyCustomDataValue(Object value,
            IdentityHashMap<Object, Boolean> activeContainers) {
        if (value == null || isImmutableCustomDataLeaf(value)) {
            return value;
        }
        if (!isSupportedCustomDataContainer(value)) {
            throw new IllegalStateException("Unsupported mutable customData type: " + value.getClass().getName());
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("Cyclic customData container detected: " + value.getClass().getName());
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(deepCopyCustomDataValue(entry.getKey(), activeContainers),
                            deepCopyCustomDataValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            if (value instanceof List) {
                List<Object> copy = new ArrayList<>(((List<?>) value).size());
                for (Object item : (List<?>) value) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Set) {
                Set<Object> copy = new LinkedHashSet<>();
                for (Object item : (Set<?>) value) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Collection) {
                Collection<?> source = (Collection<?>) value;
                List<Object> copy = new ArrayList<>(source.size());
                for (Object item : source) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            return deepCopyCustomDataArray(value, activeContainers);
        } finally {
            activeContainers.remove(value);
        }
    }

    private Object deepCopyCustomDataArray(Object value,
            IdentityHashMap<Object, Boolean> activeContainers) {
        int length = Array.getLength(value);
        Class<?> componentType = value.getClass().getComponentType();
        Object copy = Array.newInstance(componentType, length);
        for (int index = 0; index < length; index++) {
            Object copiedItem = deepCopyCustomDataValue(Array.get(value, index), activeContainers);
            try {
                Array.set(copy, index, copiedItem);
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Unsupported customData array component type: "
                        + componentType.getName(), ex);
            }
        }
        return copy;
    }

    private boolean isSupportedCustomDataContainer(Object value) {
        return value instanceof Map || value instanceof Collection || value.getClass().isArray();
    }

    private boolean isImmutableCustomDataLeaf(Object value) {
        return value instanceof String
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof Byte
                || value instanceof Short
                || value instanceof Integer
                || value instanceof Long
                || value instanceof Float
                || value instanceof Double
                || value instanceof BigInteger
                || value instanceof BigDecimal
                || value instanceof Enum
                || value instanceof UUID
                || value.getClass().getName().startsWith("java.time.");
    }

    private String snapshotKey(String prefix, String fieldName) {
        if (prefix.isEmpty()) {
            return fieldName;
        }
        return prefix + Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
    }

    private ProjectCostApplyDO validateCostApplyExists(Long id) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectById(id);
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        return costApply;
    }

    private ProjectCostApplyDO validateCostApplyExistsForUpdate(Long id) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByIdForUpdate(id);
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        return costApply;
    }

    private ProjectCostApplyDO getMyCostApplyForUpdate(Long loginUserId, Long id) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByIdAndApplicantUserIdForUpdate(id, loginUserId);
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        return costApply;
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
    }

    private void validateDraft(ProjectCostApplyDO costApply) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.DRAFT.getStatus(), costApply.getApprovalStatus())
                || StrUtil.isNotBlank(costApply.getProcessInstanceId())) {
            throw exception(COST_APPLY_STATUS_INVALID);
        }
    }

    private void validateLatest(ProjectCostApplyDO costApply) {
        if (!Boolean.TRUE.equals(costApply.getLatestFlag())) {
            throw exception(COST_APPLY_STATUS_INVALID);
        }
    }

    private void validateWithdrawable(ProjectCostApplyDO costApply) {
        if ((ObjectUtil.notEqual(ProjectApprovalStatusEnum.SUBMITTED.getStatus(), costApply.getApprovalStatus())
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                costApply.getApprovalStatus())) || StrUtil.isBlank(costApply.getProcessInstanceId())) {
            throw exception(COST_APPLY_STATUS_INVALID);
        }
    }

    private void validateApprovedForChange(ProjectCostApplyDO costApply) {
        if ((ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(), costApply.getApprovalStatus())
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.CONFIRMED.getStatus(),
                costApply.getApprovalStatus())) || StrUtil.isBlank(costApply.getProcessInstanceId())) {
            throw exception(COST_APPLY_STATUS_INVALID);
        }
    }

    private String validateWithdrawReason(String reason) {
        String normalizedReason = StrUtil.trim(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw new IllegalArgumentException("撤回原因不能为空");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > 500) {
            throw new IllegalArgumentException("撤回原因不能超过 500 个字符");
        }
        return normalizedReason;
    }

    private void validateApplyNoUnique(Long id, String applyNo) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByApplyNo(applyNo);
        if (costApply == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(costApply.getId(), id)) {
            throw exception(COST_APPLY_NO_DUPLICATE);
        }
    }

    private String generateApplyNo() {
        return APPLY_NO_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("费用金额不能为空");
        }
        int integerDigits = amount.precision() - amount.scale();
        if (amount.compareTo(BigDecimal.ZERO) <= 0 || amount.scale() > 2 || integerDigits > 16) {
            throw new IllegalArgumentException("费用金额必须为正数且最多两位小数");
        }
    }

    private void applyTax(ProjectCostApplyDO costApply, BigDecimal storedRate, BigDecimal requestedRate, String node) {
        BigDecimal rate = ProjectTaxMoney.resolveRate(storedRate, requestedRate, node);
        costApply.setTaxRate(rate);
        costApply.setNetAmount(ProjectTaxMoney.net(costApply.getAmount(), rate));
    }

    private ProjectBaseDO validateProjectExistsForWrite(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplicationForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private BpmProcessInstanceCreateReqDTO buildProcessReqDTO(ProjectCostApplyDO costApply,
            Map<String, List<Long>> startUserSelectAssignees) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("costApplyId", costApply.getId());
        variables.put("applyNo", costApply.getApplyNo());
        variables.put("projectId", costApply.getProjectId());
        variables.put("applicantUserId", costApply.getApplicantUserId());
        variables.put("applicantDeptId", costApply.getApplicantDeptId());
        variables.put("costType", costApply.getCostType());
        variables.put("amount", costApply.getAmount());
        variables.put("occurDate", costApply.getOccurDate());
        variables.put("aiRiskLevel", costApply.getAiRiskLevel());
        BpmProcessInstanceCreateReqDTO reqDTO = new BpmProcessInstanceCreateReqDTO();
        reqDTO.setProcessDefinitionKey(projectApplicationProcessConfigService.getCostApplyProcessKey());
        reqDTO.setVariables(variables);
        reqDTO.setBusinessKey(String.valueOf(costApply.getId()));
        reqDTO.setStartUserSelectAssignees(startUserSelectAssignees);
        return reqDTO;
    }

    private Long resolveRootApplyId(ProjectCostApplyDO costApply) {
        return costApply.getRootApplyId() != null ? costApply.getRootApplyId() : costApply.getId();
    }

    private Integer resolveNextVersionNo(ProjectCostApplyDO costApply) {
        return (costApply.getVersionNo() != null ? costApply.getVersionNo() : 1) + 1;
    }

    @Override
    public ProjectCostApplyDO getCostApply(Long id) {
        return projectCostApplyMapper.selectById(id);
    }

    @Override
    public ProjectCostApplyDO getMyCostApply(Long loginUserId, Long id) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByIdAndApplicantUserId(id, loginUserId);
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        return costApply;
    }

    @Override
    public ProjectCostApplyDO validateCostApply(Long id) {
        return validateCostApplyExists(id);
    }

    @Override
    public List<ProjectCostApplyDO> getCostApplyVersionChain(Long id) {
        ProjectCostApplyDO costApply = validateCostApplyExists(id);
        Long rootApplyId = costApply.getRootApplyId() != null ? costApply.getRootApplyId() : costApply.getId();
        return projectCostApplyMapper.selectVersionChain(rootApplyId);
    }

    @Override
    public List<ProjectCostApplyDO> getMyCostApplyVersionChain(Long loginUserId, Long id) {
        ProjectCostApplyDO costApply = getMyCostApply(loginUserId, id);
        Long rootApplyId = costApply.getRootApplyId() != null ? costApply.getRootApplyId() : costApply.getId();
        return projectCostApplyMapper.selectVersionChain(rootApplyId);
    }

    @Override
    public PageResult<ProjectCostApplyDO> getCostApplyPage(ProjectCostApplyPageReqVO pageReqVO) {
        return projectCostApplyMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<ProjectCostApplyDO> getMyCostApplyPage(Long loginUserId, ProjectCostApplyPageReqVO pageReqVO) {
        pageReqVO.setApplicantUserId(loginUserId);
        pageReqVO.setApplicantDeptId(null);
        return projectCostApplyMapper.selectPage(pageReqVO);
    }

}
