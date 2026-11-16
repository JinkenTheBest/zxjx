package cn.iocoder.yudao.module.project.service.quality;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.ai.ProjectReworkSubmittedEvent;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_REINSPECTION_SOURCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_SOURCE_PROJECT_MISMATCH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_ROUND_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
@Slf4j
public class ProjectReworkServiceImpl implements ProjectReworkService {

    private static final String REWORK_OBJECT_CODE = "project_rework_record";
    private static final int MAX_AUDIT_TEXT_LENGTH = 500;

    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectAcceptanceApplicationMapper acceptanceApplicationMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectStatsService projectStatsService;
    @Resource
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFromAcceptance(ProjectAcceptanceRecordDO acceptanceRecord, ProjectAcceptanceSaveReqVO reqVO) {
        String reworkNo = StrUtil.isBlank(reqVO.getReworkNo())
                ? generateReworkNo(acceptanceRecord.getId(), 1)
                : reqVO.getReworkNo();
        validateReworkNoUnique(reworkNo);
        ProjectReworkRecordDO rework = buildRework(acceptanceRecord, reqVO, reworkNo, 1,
                ProjectReworkStatusEnum.PENDING_RECTIFICATION);
        insertReworkRecord(rework);
        projectCustomIndexService.refreshIndex(REWORK_OBJECT_CODE, rework.getId(), reqVO.getCustomData());
        createReworkCreationLog(rework, acceptanceRecord.getInspectorUserId());
        applicationEventPublisher.publishEvent(new ProjectReworkSubmittedEvent(rework.getProjectId(), rework.getId()));
        return rework.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishRework(Long id, Long operatorUserId, ProjectReworkFinishReqVO reqVO) {
        try {
            log.info("返工完成开始：返工编号={}，操作人={}", id, operatorUserId);
            finishInTransaction(id, operatorUserId, reqVO);
            log.info("返工完成成功：返工编号={}，操作人={}", id, operatorUserId);
        } catch (ServiceException failure) {
            log.warn("返工完成失败：返工编号={}，原因={}", id, failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith("返工完成")) throw failure;
            throw failure.setMessage("返工完成失败：" + failure.getMessage());
        } catch (RuntimeException failure) {
            log.error("返工完成失败：返工编号={}，数据保存、审计或复验流转异常", id, failure);
            throw exception(REWORK_STATUS_INVALID).setMessage("返工完成失败：数据处理未完成，请稍后重试");
        }
    }

    private void finishInTransaction(Long id, Long operatorUserId, ProjectReworkFinishReqVO reqVO) {
        String normalizedRemark = validateFinishRequest(operatorUserId, reqVO);
        ProjectReworkRecordDO reference = validateReworkRecordExists(id);
        // 保留原返工记录数据范围，先锁关联项目，随后锁返工与成本，避免相反锁序。
        if (projectBaseMapper.selectByIdForApplicationForUpdate(reference.getProjectId()) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        ProjectReworkRecordDO rework = validateReworkRecordExistsForUpdate(id);
        if (ObjectUtil.notEqual(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), rework.getStatus())
                && ObjectUtil.notEqual(ProjectReworkStatusEnum.RECTIFYING.getStatus(), rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID);
        }
        Map<String, Object> beforeSnapshot = buildSnapshot(rework);
        ProjectReworkRecordDO updateObj = ProjectReworkRecordDO.builder()
                .id(id)
                .reworkNo(rework.getReworkNo())
                .projectId(rework.getProjectId())
                .acceptanceId(rework.getAcceptanceId())
                .roundNo(rework.getRoundNo())
                .status(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                .reason(rework.getReason())
                .requirement(rework.getRequirement())
                .startTime(rework.getStartTime())
                .finishTime(LocalDateTime.now())
                .verifyAcceptanceId(rework.getVerifyAcceptanceId())
                .attachmentUrls(reqVO.getAttachmentUrls() != null
                        ? reqVO.getAttachmentUrls() : rework.getAttachmentUrls())
                .customData(reqVO.getCustomData() != null ? reqVO.getCustomData() : rework.getCustomData())
                .remark(normalizedRemark != null ? normalizedRemark : rework.getRemark())
                .build();
        Map<String, Object> afterSnapshot = buildSnapshot(updateObj);
        afterSnapshot.put("costAmount", rework.getCostAmount());
        afterSnapshot.put("feeDate", rework.getFeeDate());
        int updatedRows = projectReworkRecordMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw new IllegalStateException("Failed to finish rework " + id
                    + ": expected 1 updated row, actual rows=" + updatedRows);
        }
        projectCustomIndexService.refreshIndex(REWORK_OBJECT_CODE, id, updateObj.getCustomData());
        projectStatsService.recalculateAll(updateObj.getProjectId());
        projectFulfillmentProgressService.reconcileAfterRework(updateObj.getProjectId(), operatorUserId);
        Long auditId = projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(REWORK_OBJECT_CODE)
                .bizId(id)
                .projectId(rework.getProjectId())
                .actionType("rework_finish")
                .actionName("完成返修")
                .reason(normalizedRemark)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .remark(normalizedRemark)
                .build());
        if (auditId == null || auditId <= 0) {
            throw exception(REWORK_STATUS_INVALID).setMessage("返工完成失败：操作审计记录未保存");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectReworkRecordDO validateReinspectionSource(Long reworkId, Long projectId,
            Long sourceAcceptanceId) {
        ProjectReworkRecordDO rework = validateReworkRecordExistsForUpdate(reworkId);
        if (ObjectUtil.notEqual(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID);
        }
        if (ObjectUtil.notEqual(projectId, rework.getProjectId())) {
            throw exception(ACCEPTANCE_SOURCE_PROJECT_MISMATCH);
        }
        if (ObjectUtil.notEqual(sourceAcceptanceId, rework.getAcceptanceId())) {
            throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        }
        return rework;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeReinspection(ProjectReworkRecordDO rework, ProjectAcceptanceRecordDO acceptanceRecord,
            BigDecimal remainingOutstanding, ProjectAcceptanceSaveReqVO reqVO) {
        if (remainingOutstanding == null || remainingOutstanding.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH);
        }
        if (ObjectUtil.notEqual(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID);
        }
        if (ObjectUtil.notEqual(rework.getProjectId(), acceptanceRecord.getProjectId())
                || ObjectUtil.notEqual(rework.getAcceptanceId(), acceptanceRecord.getSourceAcceptanceId())
                || ObjectUtil.notEqual(rework.getId(), acceptanceRecord.getReworkId())) {
            throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        }
        if (remainingOutstanding.compareTo(BigDecimal.ZERO) > 0
                && (rework.getRoundNo() == null || rework.getRoundNo() <= 0)) {
            throw exception(REWORK_ROUND_INVALID);
        }
        boolean hasUnqualified = acceptanceRecord.getUnqualifiedQty() != null
                && acceptanceRecord.getUnqualifiedQty().compareTo(BigDecimal.ZERO) > 0;
        ProjectReworkStatusEnum completedStatus = hasUnqualified
                ? ProjectReworkStatusEnum.RECHECK_UNQUALIFIED
                : ProjectReworkStatusEnum.RECHECK_QUALIFIED;
        ProjectReworkRecordDO nextRework = null;
        if (remainingOutstanding.compareTo(BigDecimal.ZERO) > 0) {
            int nextRoundNo = rework.getRoundNo() + 1;
            String reworkNo = StrUtil.isBlank(reqVO.getReworkNo())
                    ? generateReworkNo(acceptanceRecord.getId(), nextRoundNo)
                    : reqVO.getReworkNo();
            validateReworkNoUnique(reworkNo);
            ProjectReworkStatusEnum nextStatus = hasUnqualified
                    ? ProjectReworkStatusEnum.PENDING_RECTIFICATION
                    : ProjectReworkStatusEnum.PENDING_RECHECK;
            nextRework = buildRework(acceptanceRecord, reqVO, reworkNo, nextRoundNo, nextStatus);
        }
        int updatedRows = projectReworkRecordMapper.updateById(ProjectReworkRecordDO.builder()
                .id(rework.getId())
                .status(completedStatus.getStatus())
                .verifyAcceptanceId(acceptanceRecord.getId())
                .build());
        if (updatedRows != 1) {
            throw new IllegalStateException("Failed to complete reinspection for rework " + rework.getId()
                    + ": expected 1 updated row, actual rows=" + updatedRows);
        }
        if (nextRework == null) {
            return;
        }
        insertReworkRecord(nextRework);
        projectCustomIndexService.refreshIndex(REWORK_OBJECT_CODE, nextRework.getId(), reqVO.getCustomData());
        createReworkCreationLog(nextRework, acceptanceRecord.getInspectorUserId());
    }

    @Override
    public ProjectReworkRecordDO getReworkRecord(Long id) {
        return projectReworkRecordMapper.selectById(id);
    }

    @Override
    public ProjectReworkRecordDO validateReworkRecord(Long id) {
        return validateReworkRecordExists(id);
    }

    @Override
    public PageResult<ProjectReworkRecordDO> getReworkRecordPage(ProjectReworkPageReqVO pageReqVO) {
        return projectReworkRecordMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ProjectReworkRecordDO> getPendingReinspectionOptions(Long projectId) {
        if (projectId == null || projectBaseMapper.selectByIdForApplication(projectId) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        List<ProjectReworkRecordDO> options = projectReworkRecordMapper.selectPendingReinspectionOptions(projectId);
        if (options.isEmpty()) return options;
        List<Long> ids = options.stream().map(ProjectReworkRecordDO::getId).collect(Collectors.toList());
        Set<Long> pending = acceptanceApplicationMapper.selectPendingReinspections(ids).stream()
                .filter(application -> projectId.equals(application.getProjectId()))
                .map(application -> application.getReworkId()).collect(Collectors.toSet());
        return options.stream().filter(option -> !pending.contains(option.getId())).collect(Collectors.toList());
    }

    private ProjectReworkRecordDO validateReworkRecordExists(Long id) {
        ProjectReworkRecordDO rework = projectReworkRecordMapper.selectById(id);
        if (rework == null) {
            throw exception(REWORK_RECORD_NOT_EXISTS);
        }
        return rework;
    }

    private ProjectReworkRecordDO validateReworkRecordExistsForUpdate(Long id) {
        ProjectReworkRecordDO rework = projectReworkRecordMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_RECORD_NOT_EXISTS);
        }
        return rework;
    }

    private String validateFinishRequest(Long operatorUserId, ProjectReworkFinishReqVO reqVO) {
        if (operatorUserId == null) {
            throw exception(REWORK_STATUS_INVALID).setMessage("返修完成操作人不能为空");
        }
        if (reqVO == null) {
            throw exception(REWORK_STATUS_INVALID).setMessage("返修完成参数不能为空");
        }
        if (reqVO.getCostAmount() != null) {
            throw exception(REWORK_STATUS_INVALID).setMessage("返工完成失败：请先逐月上报工费，再完成返工");
        }
        if (reqVO.getRemark() == null) {
            return null;
        }
        String normalizedRemark = reqVO.getRemark().trim();
        if (normalizedRemark.codePointCount(0, normalizedRemark.length()) > MAX_AUDIT_TEXT_LENGTH) {
            throw exception(REWORK_STATUS_INVALID).setMessage("返修完成备注不能超过 500 个字符");
        }
        return normalizedRemark;
    }

    private Map<String, Object> buildSnapshot(ProjectReworkRecordDO rework) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", rework.getId());
        snapshot.put("reworkNo", rework.getReworkNo());
        snapshot.put("projectId", rework.getProjectId());
        snapshot.put("acceptanceId", rework.getAcceptanceId());
        snapshot.put("roundNo", rework.getRoundNo());
        snapshot.put("status", rework.getStatus());
        snapshot.put("reason", rework.getReason());
        snapshot.put("requirement", rework.getRequirement());
        snapshot.put("startTime", rework.getStartTime());
        snapshot.put("finishTime", rework.getFinishTime());
        snapshot.put("verifyAcceptanceId", rework.getVerifyAcceptanceId());
        snapshot.put("costAmount", rework.getCostAmount());
        snapshot.put("feeDate", rework.getFeeDate());
        snapshot.put("attachmentUrls", rework.getAttachmentUrls() == null
                ? null : new ArrayList<>(rework.getAttachmentUrls()));
        snapshot.put("customData", deepCopyCustomData(rework.getCustomData()));
        snapshot.put("remark", rework.getRemark());
        return snapshot;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deepCopyCustomData(Map<String, Object> customData) {
        if (customData == null) {
            return null;
        }
        return (Map<String, Object>) deepCopyCustomDataValue(customData, new IdentityHashMap<>());
    }

    private Object deepCopyCustomDataValue(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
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
            return deepCopyCustomDataArray(value, activeContainers);
        } finally {
            activeContainers.remove(value);
        }
    }

    private Object deepCopyCustomDataArray(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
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
        return value instanceof Map || value instanceof List || value instanceof Set || value.getClass().isArray();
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

    private void validateReworkNoUnique(String reworkNo) {
        if (projectReworkRecordMapper.selectByReworkNo(reworkNo) != null) {
            throw exception(REWORK_RECORD_NO_DUPLICATE);
        }
    }

    private void insertReworkRecord(ProjectReworkRecordDO rework) {
        try {
            int insertedRows = projectReworkRecordMapper.insert(rework);
            if (insertedRows != 1) {
                throw new IllegalStateException("Failed to create rework record " + rework.getReworkNo()
                        + ": expected 1 inserted row, actual rows=" + insertedRows);
            }
        } catch (DuplicateKeyException ex) {
            throw exception(REWORK_RECORD_NO_DUPLICATE);
        }
    }

    private void createReworkCreationLog(ProjectReworkRecordDO rework, Long operatorUserId) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(REWORK_OBJECT_CODE)
                .bizId(rework.getId())
                .projectId(rework.getProjectId())
                .actionType("rework_create")
                .actionName("创建返修记录")
                .reason(rework.getReason())
                .operatorUserId(operatorUserId)
                .beforeSnapshot(Collections.singletonMap("reworkExists", false))
                .afterSnapshot(buildSnapshot(rework))
                .remark(rework.getRemark())
                .build());
    }

    private ProjectReworkRecordDO buildRework(ProjectAcceptanceRecordDO acceptanceRecord,
            ProjectAcceptanceSaveReqVO reqVO, String reworkNo, Integer roundNo, ProjectReworkStatusEnum status) {
        return ProjectReworkRecordDO.builder()
                .reworkNo(reworkNo)
                .projectId(acceptanceRecord.getProjectId())
                .acceptanceId(acceptanceRecord.getId())
                .roundNo(roundNo)
                .status(status.getStatus())
                .reason(reqVO.getReworkReason())
                .requirement(reqVO.getReworkRequirement())
                .startTime(LocalDateTime.now())
                .attachmentUrls(reqVO.getAttachmentUrls())
                .customData(reqVO.getCustomData())
                .remark(reqVO.getRemark())
                .build();
    }

    private String generateReworkNo(Long acceptanceId, Integer roundNo) {
        return "RW-" + acceptanceId + "-" + roundNo;
    }

}
