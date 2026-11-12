package cn.iocoder.yudao.module.project.service.quality;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_FINAL_PROCESS_NOT_READY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_REINSPECTION_SOURCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_SOURCE_PROJECT_MISMATCH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Validated
public class ProjectAcceptanceServiceImpl implements ProjectAcceptanceService {

    private static final String OBJECT_CODE = "project_acceptance_record";
    private static final int MAX_AUDIT_TEXT_LENGTH = 500;
    private static final int MAX_REINSPECTION_CHAIN_DEPTH = 1000;
    private static final BigDecimal MAX_DECIMAL_18_4_EXCLUSIVE = new BigDecimal("100000000000000");

    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectAcceptanceCapacityQueryService projectAcceptanceCapacityQueryService;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectReworkService projectReworkService;
    @Resource
    private ProjectAcceptanceProgressService projectAcceptanceProgressService;
    @Resource
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectLifecycleService projectLifecycleService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAcceptance(Long inspectorUserId, ProjectAcceptanceSaveReqVO createReqVO) {
        validateAcceptanceText(inspectorUserId, createReqVO);
        validateBatchQuantity(createReqVO);
        validateAcceptanceTypeAndSource(createReqVO);
        clearStaleInitialReworkFields(createReqVO);
        ProjectBaseDO project = validateProjectExistsForUpdate(createReqVO.getProjectId());
        validateProjectCanAccept(project);
        ProjectProcessTaskDO finalTask = isRepair(project) ? null : validateFinalProcessReady(project.getId());
        validateAcceptanceNoUnique(createReqVO.getAcceptanceNo());
        ProjectReworkRecordDO rework = null;
        BigDecimal reinspectionOutstanding = null;
        boolean reinspection = ProjectAcceptanceTypeEnum.REINSPECTION.getType()
                .equals(createReqVO.getAcceptanceType());
        if (reinspection) {
            rework = projectReworkService.validateReinspectionSource(createReqVO.getReworkId(), project.getId(),
                    createReqVO.getSourceAcceptanceId());
            reinspectionOutstanding = resolveReinspectionOutstanding(project.getId(),
                    createReqVO.getSourceAcceptanceId());
            if (createReqVO.getBatchQty().compareTo(reinspectionOutstanding) > 0) {
                throw exception(ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH);
            }
        } else {
            validateInitialCapacity(project, createReqVO.getBatchQty());
        }

        String result = resolveResult(createReqVO.getQualifiedQty(), createReqVO.getUnqualifiedQty());
        ProjectAcceptanceRecordDO record = BeanUtils.toBean(createReqVO, ProjectAcceptanceRecordDO.class);
        record.setProcessTaskId(finalTask == null ? null : finalTask.getId());
        record.setInspectorUserId(inspectorUserId);
        record.setResult(result);
        record.setStatus(resolveStatus(result));
        Object snapshotAttachmentUrls = deepCopySnapshotValue(
                record.getAttachmentUrls(), new IdentityHashMap<>());
        Object snapshotCustomData = deepCopySnapshotValue(record.getCustomData(), new IdentityHashMap<>());
        insertAcceptanceRecord(record);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, record.getId(), createReqVO.getCustomData());
        if (isRepair(project) && ProjectMainStatusEnum.PRODUCING.getStatus().equals(project.getStatus())) {
            projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId()).targetStatus(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                    .actionType("repair_acceptance_process").actionName("维修项目验收处理")
                    .operatorUserId(inspectorUserId).build());
        }
        if (reinspection) {
            BigDecimal remainingOutstanding = reinspectionOutstanding.subtract(createReqVO.getQualifiedQty());
            projectReworkService.completeReinspection(rework, record, remainingOutstanding, createReqVO);
        } else if (createReqVO.getUnqualifiedQty().compareTo(BigDecimal.ZERO) > 0) {
            projectReworkService.createFromAcceptance(record, createReqVO);
        }
        projectAcceptanceProgressService.recalculateAcceptanceProgress(project);
        projectFulfillmentProgressService.reconcileAfterAcceptance(project.getId(), inspectorUserId);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(record.getId())
                .projectId(record.getProjectId())
                .actionType("acceptance_create")
                .actionName("创建验收记录")
                .reason(createReqVO.getReworkReason())
                .operatorUserId(inspectorUserId)
                .beforeSnapshot(Collections.singletonMap("acceptanceExists", false))
                .afterSnapshot(buildSnapshot(record, createReqVO,
                        snapshotAttachmentUrls, snapshotCustomData))
                .remark(createReqVO.getRemark())
                .build());
        return record.getId();
    }

    @Override
    public boolean isAcceptanceEntryEligible(Long projectId) {
        if (projectId == null) {
            return false;
        }
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplication(projectId);
        if (project == null || !isAcceptanceEntryProjectState(project)) {
            return false;
        }
        if (!isRepair(project)) {
            ProjectProcessTaskDO finalTask = projectProcessTaskMapper
                    .selectFinalTaskByProjectIdForShareNowait(projectId);
            if (finalTask == null || !ProjectProcessStatusEnum.FINISHED.getStatus().equals(finalTask.getStatus())) {
                return false;
            }
        }
        ProjectAcceptanceCapacityDTO capacity = projectAcceptanceCapacityQueryService
                .getAcceptanceCapacity(project.getId());
        if (capacity == null || capacity.getRemainingQty() == null) {
            throw new IllegalStateException("Acceptance capacity query returned no result for project "
                    + project.getId());
        }
        return capacity.getRemainingQty().compareTo(BigDecimal.ZERO) > 0;
    }

    @Override
    public boolean isReinspectionEntryEligible(Long projectId, Long reworkId, Long sourceAcceptanceId) {
        if (projectId == null || reworkId == null || sourceAcceptanceId == null) {
            return false;
        }
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplication(projectId);
        if (project == null || !isAcceptanceEntryProjectState(project)) {
            return false;
        }
        if (!isRepair(project)) {
            ProjectProcessTaskDO finalTask = projectProcessTaskMapper
                    .selectFinalTaskByProjectIdForShareNowait(projectId);
            if (finalTask == null || !ProjectProcessStatusEnum.FINISHED.getStatus().equals(finalTask.getStatus())) {
                return false;
            }
        }
        projectReworkService.validateReinspectionSource(reworkId, project.getId(), sourceAcceptanceId);
        BigDecimal outstanding = resolveReinspectionOutstanding(project.getId(), sourceAcceptanceId);
        return outstanding != null && outstanding.compareTo(BigDecimal.ZERO) > 0;
    }

    @Override
    public ProjectAcceptanceRecordDO getAcceptanceRecord(Long id) {
        return projectAcceptanceRecordMapper.selectById(id);
    }

    @Override
    public ProjectAcceptanceRecordDO validateAcceptanceRecord(Long id) {
        ProjectAcceptanceRecordDO record = projectAcceptanceRecordMapper.selectById(id);
        if (record == null) {
            throw exception(ACCEPTANCE_RECORD_NOT_EXISTS);
        }
        return record;
    }

    @Override
    public PageResult<ProjectAcceptanceRecordDO> getAcceptanceRecordPage(ProjectAcceptancePageReqVO pageReqVO) {
        return projectAcceptanceRecordMapper.selectPage(pageReqVO);
    }

    private ProjectBaseDO validateProjectExistsForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplicationForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateProjectCanAccept(ProjectBaseDO project) {
        if (!isAcceptanceEntryProjectState(project)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private boolean isAcceptanceEntryProjectState(ProjectBaseDO project) {
        boolean mainStatusReady = ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus().equals(project.getStatus())
                || (isRepair(project) && ProjectMainStatusEnum.PRODUCING.getStatus().equals(project.getStatus()));
        boolean progressOpen = ProjectAcceptanceProgressEnum.PENDING.getProgress().equals(project.getAcceptanceStatus())
                || ProjectAcceptanceProgressEnum.PARTIAL.getProgress().equals(project.getAcceptanceStatus());
        return mainStatusReady && progressOpen;
    }

    private boolean isRepair(ProjectBaseDO project) {
        return ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType());
    }

    private ProjectProcessTaskDO validateFinalProcessReady(Long projectId) {
        ProjectProcessTaskDO finalTask;
        try {
            finalTask = projectProcessTaskMapper.selectFinalTaskByProjectIdForShareNowait(projectId);
        } catch (PessimisticLockingFailureException ex) {
            throw exception(ACCEPTANCE_FINAL_PROCESS_NOT_READY);
        }
        if (finalTask == null
                || !ProjectProcessStatusEnum.FINISHED.getStatus().equals(finalTask.getStatus())) {
            throw exception(ACCEPTANCE_FINAL_PROCESS_NOT_READY);
        }
        return finalTask;
    }

    private void validateAcceptanceNoUnique(String acceptanceNo) {
        if (projectAcceptanceRecordMapper.selectByAcceptanceNo(acceptanceNo) != null) {
            throw exception(ACCEPTANCE_RECORD_NO_DUPLICATE);
        }
    }

    private void validateBatchQuantity(ProjectAcceptanceSaveReqVO reqVO) {
        BigDecimal batchQty = reqVO.getBatchQty();
        BigDecimal qualifiedQty = reqVO.getQualifiedQty();
        BigDecimal unqualifiedQty = reqVO.getUnqualifiedQty();
        if (batchQty == null || qualifiedQty == null || unqualifiedQty == null
                || batchQty.compareTo(BigDecimal.ZERO) <= 0
                || qualifiedQty.compareTo(BigDecimal.ZERO) < 0
                || unqualifiedQty.compareTo(BigDecimal.ZERO) < 0
                || !isDecimal18Scale4Representable(batchQty)
                || !isDecimal18Scale4Representable(qualifiedQty)
                || !isDecimal18Scale4Representable(unqualifiedQty)
                || batchQty.compareTo(qualifiedQty.add(unqualifiedQty)) != 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID);
        }
    }

    private void validateAcceptanceText(Long inspectorUserId, ProjectAcceptanceSaveReqVO reqVO) {
        if (inspectorUserId == null) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID).setMessage("验收操作人不能为空");
        }
        if (reqVO == null) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID).setMessage("验收参数不能为空");
        }
        String remark = normalizeAndValidateText(reqVO.getRemark(), "验收备注不能超过 500 个字符");
        String reworkReason = normalizeAndValidateText(reqVO.getReworkReason(), "不合格原因不能超过 500 个字符");
        String reworkRequirement = normalizeAndValidateText(reqVO.getReworkRequirement(),
                "返修要求不能超过 500 个字符");
        boolean unqualified = reqVO.getUnqualifiedQty() != null
                && reqVO.getUnqualifiedQty().compareTo(BigDecimal.ZERO) > 0;
        if (unqualified && StrUtil.isBlank(reworkReason)) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID).setMessage("不合格原因不能为空");
        }
        if (unqualified && StrUtil.isBlank(reworkRequirement)) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID).setMessage("返修要求不能为空");
        }
        reqVO.setRemark(remark);
        reqVO.setReworkReason(unqualified ? reworkReason : null);
        reqVO.setReworkRequirement(unqualified ? reworkRequirement : null);
    }

    private String normalizeAndValidateText(String value, String message) {
        if (value == null) {
            return null;
        }
        String normalized = StrUtil.trim(value);
        if (normalized.codePointCount(0, normalized.length()) > MAX_AUDIT_TEXT_LENGTH) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID).setMessage(message);
        }
        return normalized;
    }

    private Map<String, Object> buildSnapshot(ProjectAcceptanceRecordDO record,
            ProjectAcceptanceSaveReqVO reqVO, Object snapshotAttachmentUrls, Object snapshotCustomData) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("acceptanceExists", true);
        snapshot.put("id", record.getId());
        snapshot.put("acceptanceNo", record.getAcceptanceNo());
        snapshot.put("projectId", record.getProjectId());
        snapshot.put("processTaskId", record.getProcessTaskId());
        snapshot.put("acceptanceType", record.getAcceptanceType());
        snapshot.put("sourceAcceptanceId", record.getSourceAcceptanceId());
        snapshot.put("reworkId", record.getReworkId());
        snapshot.put("status", record.getStatus());
        snapshot.put("result", record.getResult());
        snapshot.put("acceptanceDate", record.getAcceptanceDate());
        snapshot.put("inspectorUserId", record.getInspectorUserId());
        snapshot.put("batchQty", record.getBatchQty());
        snapshot.put("qualifiedQty", record.getQualifiedQty());
        snapshot.put("unqualifiedQty", record.getUnqualifiedQty());
        snapshot.put("attachmentUrls", snapshotAttachmentUrls);
        snapshot.put("customData", snapshotCustomData);
        snapshot.put("remark", record.getRemark());
        snapshot.put("reworkReason", reqVO.getReworkReason());
        snapshot.put("reworkRequirement", reqVO.getReworkRequirement());
        return snapshot;
    }

    private Object deepCopySnapshotValue(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
        if (value == null || isImmutableSnapshotLeaf(value)) {
            return value;
        }
        if (!isSupportedSnapshotContainer(value)) {
            throw new IllegalStateException("Unsupported mutable snapshot value type: "
                    + value.getClass().getName());
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("Cyclic snapshot container detected: "
                    + value.getClass().getName());
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(deepCopySnapshotValue(entry.getKey(), activeContainers),
                            deepCopySnapshotValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            if (value instanceof List) {
                List<Object> copy = new ArrayList<>(((List<?>) value).size());
                for (Object item : (List<?>) value) {
                    copy.add(deepCopySnapshotValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Set) {
                Set<Object> copy = new LinkedHashSet<>();
                for (Object item : (Set<?>) value) {
                    copy.add(deepCopySnapshotValue(item, activeContainers));
                }
                return copy;
            }
            return deepCopySnapshotArray(value, activeContainers);
        } finally {
            activeContainers.remove(value);
        }
    }

    private Object deepCopySnapshotArray(Object value,
            IdentityHashMap<Object, Boolean> activeContainers) {
        int length = Array.getLength(value);
        Class<?> componentType = value.getClass().getComponentType();
        Object copy = Array.newInstance(componentType, length);
        for (int index = 0; index < length; index++) {
            Object copiedItem = deepCopySnapshotValue(Array.get(value, index), activeContainers);
            try {
                Array.set(copy, index, copiedItem);
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Unsupported snapshot array component type: "
                        + componentType.getName(), ex);
            }
        }
        return copy;
    }

    private boolean isSupportedSnapshotContainer(Object value) {
        return value instanceof Map || value instanceof List || value instanceof Set
                || value.getClass().isArray();
    }

    private boolean isImmutableSnapshotLeaf(Object value) {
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

    private boolean isDecimal18Scale4Representable(BigDecimal quantity) {
        if (quantity.compareTo(MAX_DECIMAL_18_4_EXCLUSIVE) >= 0) {
            return false;
        }
        try {
            quantity.setScale(4, RoundingMode.UNNECESSARY);
            return true;
        } catch (ArithmeticException ex) {
            return false;
        }
    }

    private void insertAcceptanceRecord(ProjectAcceptanceRecordDO record) {
        try {
            int insertedRows = projectAcceptanceRecordMapper.insert(record);
            if (insertedRows != 1) {
                throw new IllegalStateException("Failed to create acceptance record " + record.getAcceptanceNo()
                        + ": expected 1 inserted row, actual rows=" + insertedRows);
            }
        } catch (DuplicateKeyException ex) {
            throw exception(ACCEPTANCE_RECORD_NO_DUPLICATE);
        }
    }

    private void validateAcceptanceTypeAndSource(ProjectAcceptanceSaveReqVO reqVO) {
        if (!ProjectAcceptanceTypeEnum.isValid(reqVO.getAcceptanceType())) {
            throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        }
        boolean sourcePresent = reqVO.getSourceAcceptanceId() != null;
        boolean reworkPresent = reqVO.getReworkId() != null;
        if (ProjectAcceptanceTypeEnum.INITIAL.getType().equals(reqVO.getAcceptanceType())) {
            if (sourcePresent || reworkPresent) {
                throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
            }
        } else if (!sourcePresent || !reworkPresent) {
            throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
        }
    }

    private void clearStaleInitialReworkFields(ProjectAcceptanceSaveReqVO reqVO) {
        if (ProjectAcceptanceTypeEnum.INITIAL.getType().equals(reqVO.getAcceptanceType())
                && reqVO.getUnqualifiedQty().compareTo(BigDecimal.ZERO) == 0) {
            reqVO.setReworkNo(null);
            reqVO.setReworkReason(null);
            reqVO.setReworkRequirement(null);
        }
    }

    private void validateInitialCapacity(ProjectBaseDO project, BigDecimal batchQty) {
        BigDecimal accepted = projectAcceptanceRecordMapper
                .sumEffectiveInitialBatchQtyByProjectId(project.getId());
        BigDecimal effectiveAccepted = accepted == null ? BigDecimal.ZERO : accepted;
        if (effectiveAccepted.compareTo(BigDecimal.ZERO) < 0
                || effectiveAccepted.add(batchQty).compareTo(project.getProductQty()) > 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);
        }
    }

    private BigDecimal resolveReinspectionOutstanding(Long projectId, Long directSourceAcceptanceId) {
        Set<Long> visitedAcceptanceIds = new HashSet<>();
        BigDecimal creditedQualified = BigDecimal.ZERO;
        Long currentAcceptanceId = directSourceAcceptanceId;
        for (int depth = 0; depth < MAX_REINSPECTION_CHAIN_DEPTH; depth++) {
            if (currentAcceptanceId == null || !visitedAcceptanceIds.add(currentAcceptanceId)) {
                throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
            }
            ProjectAcceptanceRecordDO current = projectAcceptanceRecordMapper.selectById(currentAcceptanceId);
            if (current == null) {
                throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
            }
            if (!projectId.equals(current.getProjectId())) {
                throw exception(ACCEPTANCE_SOURCE_PROJECT_MISMATCH);
            }
            if (ProjectAcceptanceStatusEnum.VOIDED.getStatus().equals(current.getStatus())) {
                throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
            }
            if (ProjectAcceptanceTypeEnum.INITIAL.getType().equals(current.getAcceptanceType())) {
                if (current.getSourceAcceptanceId() != null || current.getReworkId() != null
                        || current.getUnqualifiedQty() == null
                        || current.getUnqualifiedQty().compareTo(BigDecimal.ZERO) <= 0) {
                    throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
                }
                BigDecimal outstanding = current.getUnqualifiedQty().subtract(creditedQualified);
                if (outstanding.compareTo(BigDecimal.ZERO) < 0) {
                    throw exception(ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH);
                }
                return outstanding;
            }
            if (!ProjectAcceptanceTypeEnum.REINSPECTION.getType().equals(current.getAcceptanceType())
                    || current.getSourceAcceptanceId() == null || current.getReworkId() == null
                    || current.getQualifiedQty() == null
                    || current.getQualifiedQty().compareTo(BigDecimal.ZERO) < 0) {
                throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
            }
            creditedQualified = creditedQualified.add(current.getQualifiedQty());
            currentAcceptanceId = current.getSourceAcceptanceId();
        }
        throw exception(ACCEPTANCE_REINSPECTION_SOURCE_INVALID);
    }

    private String resolveResult(BigDecimal qualifiedQty, BigDecimal unqualifiedQty) {
        if (qualifiedQty.compareTo(BigDecimal.ZERO) > 0 && unqualifiedQty.compareTo(BigDecimal.ZERO) > 0) {
            return ProjectAcceptanceResultEnum.MIXED.getResult();
        }
        return qualifiedQty.compareTo(BigDecimal.ZERO) > 0
                ? ProjectAcceptanceResultEnum.QUALIFIED.getResult()
                : ProjectAcceptanceResultEnum.UNQUALIFIED.getResult();
    }

    private String resolveStatus(String result) {
        if (ProjectAcceptanceResultEnum.QUALIFIED.getResult().equals(result)) {
            return ProjectAcceptanceStatusEnum.QUALIFIED.getStatus();
        }
        return ProjectAcceptanceResultEnum.MIXED.getResult().equals(result)
                ? ProjectAcceptanceStatusEnum.MIXED.getStatus()
                : ProjectAcceptanceStatusEnum.UNQUALIFIED.getStatus();
    }

}
