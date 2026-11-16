package cn.iocoder.yudao.module.project.service.quality;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import lombok.extern.slf4j.Slf4j;
import java.util.Objects;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.lang.reflect.Array;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_NOT_ELIGIBLE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_TEXT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NOT_EXISTS;

@Service
@Slf4j
@Validated
public class ProjectAcceptanceApplicationServiceImpl implements ProjectAcceptanceApplicationService {

    private static final String OBJECT_CODE = "project_acceptance_application";

    @Resource
    private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource
    private ProjectAcceptanceService acceptanceService;
    @Resource
    private ProjectAcceptanceApplicationCapacityService capacityService;
    @Resource
    private ProjectBaseMapper projectMapper;
    @Resource
    private ProjectProcessingInitialApplicationService processingInitialService;
    @Resource
    private ProjectRepairInitialSubmissionService repairInitialSubmissionService;
    @Resource
    private ProjectReworkService reworkService;
    @Resource
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Resource
    private ProjectOperationLogService operationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createApplication(Long applicantUserId, ProjectAcceptanceApplicationCreateReqVO reqVO) {
        return atNode("验收申请创建", () -> doCreateApplication(applicantUserId, reqVO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProcessingInitial(Long operatorUserId, Long processTaskId) {
        return atNode("加工初验发起", () -> processingInitialService.create(operatorUserId, processTaskId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long findProcessingInitial(Long operatorUserId, Long processTaskId) {
        return atNode("加工初验定位", () -> processingInitialService.findExisting(operatorUserId, processTaskId));
    }

    private Long doCreateApplication(Long applicantUserId, ProjectAcceptanceApplicationCreateReqVO reqVO) {
        if (applicantUserId == null || reqVO == null || reqVO.getProjectId() == null
                || reqVO.getBatchQty() == null || reqVO.getBatchQty().compareTo(BigDecimal.ZERO) <= 0
                || !isQuantityRepresentable(reqVO.getBatchQty())) {
            throw exception(ACCEPTANCE_APPLICATION_QUANTITY_INVALID);
        }
        validateCreateText(reqVO);
        String normalizedRequestId = StrUtil.trim(reqVO.getRequestId());
        if (StrUtil.isBlank(normalizedRequestId)) throw invalidParamException("验收申请创建失败：提交标识不能为空");
        ProjectBaseDO project = lockProject(reqVO.getProjectId());
        boolean reinspection = reqVO.getSourceAcceptanceId() != null || reqVO.getReworkId() != null;
        if (reinspection && (reqVO.getSourceAcceptanceId() == null || reqVO.getReworkId() == null)) {
            throw exception(ACCEPTANCE_APPLICATION_NOT_ELIGIBLE);
        }
        if (!reinspection) requireRepairInitial(project);
        ProjectAcceptanceApplicationDO existing = applicationMapper.selectByRequestIdForUpdate(applicantUserId, normalizedRequestId);
        if (existing != null) {
            if (!Objects.equals(existing.getProjectId(), reqVO.getProjectId())
                    || existing.getBatchQty() == null || existing.getBatchQty().compareTo(reqVO.getBatchQty()) != 0
                    || !Objects.equals(existing.getSourceAcceptanceId(), reqVO.getSourceAcceptanceId())) {
                throw invalidParamException("验收申请创建失败：同一提交标识对应的项目、数量或复验来源不一致");
            }
            return existing.getId();
        }
        if (!reinspection) capacityService.validateAvailable(project, reqVO.getBatchQty());
        boolean eligible = reinspection
                ? acceptanceService.isReinspectionEntryEligible(reqVO.getProjectId(), reqVO.getReworkId(),
                        reqVO.getSourceAcceptanceId())
                : acceptanceService.isAcceptanceEntryEligible(reqVO.getProjectId());
        if (!eligible) {
            throw exception(ACCEPTANCE_APPLICATION_NOT_ELIGIBLE);
        }
        ProjectReworkRecordDO rework = null;
        String acceptanceType = ProjectAcceptanceTypeEnum.INITIAL.getType();
        int roundNo = 1;
        if (reinspection) {
            if (reqVO.getSourceAcceptanceId() == null || reqVO.getReworkId() == null) {
                throw exception(ACCEPTANCE_APPLICATION_NOT_ELIGIBLE);
            }
            rework = reworkService.validateReinspectionSource(reqVO.getReworkId(), reqVO.getProjectId(),
                    reqVO.getSourceAcceptanceId());
            validateNoPendingReinspection(reqVO.getProjectId(), rework.getId(), reqVO.getSourceAcceptanceId());
            BigDecimal reworkQty = acceptanceService.validateAcceptanceRecord(rework.getAcceptanceId()).getUnqualifiedQty();
            if (reworkQty == null || reworkQty.compareTo(BigDecimal.ZERO) <= 0
                    || reqVO.getBatchQty().compareTo(reworkQty) != 0) {
                throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_REINSPECTION_QUANTITY_INVALID);
            }
            acceptanceType = ProjectAcceptanceTypeEnum.REINSPECTION.getType();
            roundNo = rework.getRoundNo() == null ? 1 : rework.getRoundNo() + 1;
        }
        ProjectAcceptanceApplicationDO application = ProjectAcceptanceApplicationDO.builder()
                .requestId(StrUtil.isBlank(normalizedRequestId) ? null : normalizedRequestId)
                .acceptanceNo(generateAcceptanceNo())
                .roundNo(roundNo)
                .projectId(reqVO.getProjectId())
                .processTaskId(null)
                .acceptanceType(acceptanceType)
                .sourceAcceptanceId(reqVO.getSourceAcceptanceId())
                .reworkId(rework == null ? null : rework.getId())
                .applicantUserId(applicantUserId)
                .applyTime(LocalDateTime.now())
                .status(ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus())
                .batchQty(reqVO.getBatchQty())
                .fullRework(Boolean.FALSE)
                .attachmentUrls(reqVO.getAttachmentUrls())
                .customData(reqVO.getCustomData())
                .remark(StrUtil.trim(reqVO.getRemark()))
                .build();
        if (!reinspection) repairInitialSubmissionService.beforeSubmit(project, applicantUserId);
        insertApplication(application);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(application.getId()).projectId(application.getProjectId())
                .actionType("acceptance_application_create").actionName("创建并提交验收申请")
                .operatorUserId(applicantUserId)
                .beforeSnapshot(Collections.singletonMap("applicationExists", false))
                .afterSnapshot(snapshot(application)).remark(application.getRemark()).build());
        return application.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitApplication(Long applicantUserId, Long id) {
        atNode("验收申请提交", () -> { doSubmitApplication(applicantUserId, id); return null; });
    }

    private void doSubmitApplication(Long applicantUserId, Long id) {
        ProjectAcceptanceApplicationDO current = lockApplication(id);
        if (applicantUserId != null && applicantUserId.equals(current.getApplicantUserId())
                && ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus().equals(current.getStatus())) {
            return;
        }
        if (applicantUserId == null || !applicantUserId.equals(current.getApplicantUserId())
                || !ProjectAcceptanceApplicationStatusEnum.DRAFT.getStatus().equals(current.getStatus())) {
            throw exception(ACCEPTANCE_APPLICATION_STATUS_INVALID);
        }
        if (ProjectAcceptanceTypeEnum.INITIAL.getType().equals(current.getAcceptanceType())) {
            ProjectBaseDO project = lockProject(current.getProjectId());
            requireRepairInitial(project);
            capacityService.validateAvailable(project, current.getBatchQty());
            repairInitialSubmissionService.beforeSubmit(project, applicantUserId);
        } else if (ProjectAcceptanceTypeEnum.REINSPECTION.getType().equals(current.getAcceptanceType())) {
            reworkService.validateReinspectionSource(current.getReworkId(), current.getProjectId(),
                    current.getSourceAcceptanceId());
            validateNoPendingReinspection(current.getProjectId(), current.getReworkId(), current.getSourceAcceptanceId());
        }
        ProjectAcceptanceApplicationDO update = ProjectAcceptanceApplicationDO.builder()
                .id(id).status(ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus())
                .applyTime(LocalDateTime.now()).build();
        updateApplication(update);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(id).projectId(current.getProjectId())
                .actionType("acceptance_application_submit").actionName("提交验收申请")
                .operatorUserId(applicantUserId).beforeSnapshot(snapshot(current))
                .afterSnapshot(snapshotWithStatus(current, update.getStatus())).build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processApplication(Long inspectorUserId, ProjectAcceptanceApplicationProcessReqVO reqVO) {
        atNode("验收申请处理", () -> { doProcessApplication(inspectorUserId, reqVO); return null; });
    }

    private void doProcessApplication(Long inspectorUserId, ProjectAcceptanceApplicationProcessReqVO reqVO) {
        if (inspectorUserId == null || reqVO == null || reqVO.getId() == null) {
            throw exception(ACCEPTANCE_APPLICATION_STATUS_INVALID);
        }
        if (Boolean.TRUE.equals(reqVO.getFullRework())) {
            validateProcessBatch(reqVO);
        } else {
            validateProcessQuantity(reqVO);
        }
        ProjectAcceptanceApplicationDO current = lockApplication(reqVO.getId());
        if (!ProjectAcceptanceApplicationStatusEnum.isProcessable(current.getStatus())) {
            throw exception(ACCEPTANCE_APPLICATION_STATUS_INVALID);
        }
        if (current.getBatchQty() == null || current.getBatchQty().compareTo(reqVO.getBatchQty()) != 0) {
            throw exception(ACCEPTANCE_APPLICATION_QUANTITY_INVALID);
        }
        normalizeWholeOrderRework(reqVO);
        if (Boolean.TRUE.equals(reqVO.getFullRework())) {
            validateProcessQuantity(reqVO);
        }
        ProjectAcceptanceSaveReqVO resultReq = new ProjectAcceptanceSaveReqVO();
        resultReq.setAcceptanceNo(current.getAcceptanceNo());
        resultReq.setProjectId(current.getProjectId());
        resultReq.setBatchQty(current.getBatchQty());
        resultReq.setAcceptanceType(current.getAcceptanceType());
        resultReq.setSourceAcceptanceId(current.getSourceAcceptanceId());
        resultReq.setReworkId(current.getReworkId());
        resultReq.setAcceptanceDate(LocalDate.now());
        resultReq.setQualifiedQty(reqVO.getQualifiedQty());
        resultReq.setUnqualifiedQty(reqVO.getUnqualifiedQty());
        resultReq.setAttachmentUrls(reqVO.getAttachmentUrls());
        resultReq.setCustomData(reqVO.getCustomData());
        resultReq.setRemark(StrUtil.trim(reqVO.getRemark()));
        resultReq.setReworkReason(StrUtil.trim(reqVO.getProblemDesc()));
        resultReq.setReworkRequirement(StrUtil.trim(reqVO.getReworkRequirement()));
        Long acceptanceRecordId = acceptanceService.createAcceptance(inspectorUserId, resultReq);

        boolean hasUnqualified = reqVO.getUnqualifiedQty().compareTo(BigDecimal.ZERO) > 0;
        Long reworkId = null;
        if (hasUnqualified) {
            ProjectReworkRecordDO rework = reworkRecordMapper.selectByAcceptanceId(acceptanceRecordId);
            if (rework == null) {
                throw exception(REWORK_RECORD_NOT_EXISTS);
            }
            reworkId = rework.getId();
        }
        String result = resolveResult(reqVO.getQualifiedQty(), reqVO.getUnqualifiedQty());
        String status = hasUnqualified
                ? ProjectAcceptanceApplicationStatusEnum.REWORK_PENDING.getStatus()
                : ProjectAcceptanceApplicationStatusEnum.WAIT_INBOUND.getStatus();
        ProjectAcceptanceApplicationDO update = ProjectAcceptanceApplicationDO.builder()
                .id(current.getId()).inspectorUserId(inspectorUserId).inspectTime(LocalDateTime.now())
                .status(status).result(result).batchQty(current.getBatchQty())
                .qualifiedQty(reqVO.getQualifiedQty()).unqualifiedQty(reqVO.getUnqualifiedQty())
                .problemDesc(StrUtil.trim(reqVO.getProblemDesc())).fullRework(reqVO.getFullRework())
                .attachmentUrls(reqVO.getAttachmentUrls()).customData(reqVO.getCustomData())
                .remark(StrUtil.trim(reqVO.getRemark())).acceptanceRecordId(acceptanceRecordId)
                .reworkId(reworkId == null ? current.getReworkId() : reworkId).build();
        updateApplication(update);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(current.getId()).projectId(current.getProjectId())
                .actionType("acceptance_application_process").actionName("处理验收申请")
                .reason(update.getProblemDesc()).operatorUserId(inspectorUserId)
                .beforeSnapshot(snapshot(current)).afterSnapshot(snapshotAfterProcess(current, update))
                .remark(update.getRemark()).build());
    }

    @Override
    public ProjectAcceptanceApplicationDO validateApplication(Long id) {
        ProjectAcceptanceApplicationDO application = applicationMapper.selectById(id);
        if (application == null) {
            throw exception(ACCEPTANCE_APPLICATION_NOT_EXISTS);
        }
        return application;
    }

    @Override
    public PageResult<ProjectAcceptanceApplicationDO> getApplicationPage(
            ProjectAcceptanceApplicationPageReqVO pageReqVO) {
        return applicationMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<ProjectAcceptanceApplicationDO> getMyApplicationPage(
            ProjectAcceptanceApplicationPageReqVO pageReqVO) {
        Long applicantUserId = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        if (applicantUserId == null) {
            throw new IllegalStateException("请登录后查看本人验收申请");
        }
        return applicationMapper.selectPage(pageReqVO, applicantUserId);
    }

    private ProjectAcceptanceApplicationDO lockApplication(Long id) {
        ProjectAcceptanceApplicationDO snapshot = validateApplication(id);
        lockProject(snapshot.getProjectId());
        ProjectAcceptanceApplicationDO application = applicationMapper.selectByIdForUpdate(id);
        if (application == null || !Objects.equals(snapshot.getProjectId(), application.getProjectId())) {
            throw exception(ACCEPTANCE_APPLICATION_NOT_EXISTS);
        }
        return application;
    }

    private ProjectBaseDO lockProject(Long projectId) {
        ProjectBaseDO project = projectMapper.selectByIdForApplicationForUpdate(projectId);
        if (project == null) throw invalidParamException("验收申请校验失败：项目不存在或无权访问");
        return project;
    }

    private void validateNoPendingReinspection(Long projectId, Long reworkId, Long sourceAcceptanceId) {
        if (applicationMapper.existsPendingReinspectionForUpdate(projectId, reworkId, sourceAcceptanceId)) {
            throw invalidParamException("该返工已有待检验或处理中的复验申请，请到验收申请查看");
        }
    }

    private void requireRepairInitial(ProjectBaseDO project) {
        if (!ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())) {
            throw invalidParamException("验收申请提交失败：加工初验由末道完成自动发起，不支持手工分批申请");
        }
    }

    private <T> T atNode(String node, Supplier<T> action) {
        try { return action.get(); }
        catch (ServiceException failure) {
            log.warn("{}失败：{}", node, failure.getMessage());
            String message = failure.getMessage();
            throw new ServiceException(failure.getCode(), message != null && message.startsWith(node)
                    ? message : node + "失败：" + message);
        } catch (RuntimeException failure) {
            log.error("{}失败：数据读取、保存或关联操作异常", node, failure);
            throw invalidParamException(node + "失败：数据处理未完成，请稍后重试");
        }
    }

    private void insertApplication(ProjectAcceptanceApplicationDO application) {
        try {
            if (applicationMapper.insert(application) != 1 || application.getId() == null) {
                throw new IllegalStateException("Failed to create acceptance application");
            }
        } catch (DuplicateKeyException ex) {
            throw invalidParamException("验收申请创建失败：提交标识或单号已占用，请核对后重试");
        }
    }

    private void updateApplication(ProjectAcceptanceApplicationDO application) {
        if (applicationMapper.updateById(application) != 1) {
            throw new IllegalStateException("Failed to update acceptance application " + application.getId());
        }
    }

    private void validateProcessQuantity(ProjectAcceptanceApplicationProcessReqVO reqVO) {
        BigDecimal batch = reqVO.getBatchQty();
        BigDecimal qualified = reqVO.getQualifiedQty();
        BigDecimal unqualified = reqVO.getUnqualifiedQty();
        if (batch == null || qualified == null || unqualified == null || batch.compareTo(BigDecimal.ZERO) <= 0
                || qualified.compareTo(BigDecimal.ZERO) < 0 || unqualified.compareTo(BigDecimal.ZERO) < 0
                || batch.compareTo(qualified.add(unqualified)) != 0
                || !isQuantityRepresentable(batch) || !isQuantityRepresentable(qualified)
                || !isQuantityRepresentable(unqualified)) {
            throw exception(ACCEPTANCE_APPLICATION_QUANTITY_INVALID);
        }
        validateProcessText(reqVO);
        if (unqualified.compareTo(BigDecimal.ZERO) > 0
                && (StrUtil.isBlank(reqVO.getProblemDesc()) || StrUtil.isBlank(reqVO.getReworkRequirement()))) {
            throw exception(ACCEPTANCE_APPLICATION_REASON_REQUIRED);
        }
        if (Boolean.TRUE.equals(reqVO.getFullRework()) && unqualified.compareTo(BigDecimal.ZERO) == 0) {
            throw exception(ACCEPTANCE_APPLICATION_QUANTITY_INVALID);
        }
    }

    private void validateProcessBatch(ProjectAcceptanceApplicationProcessReqVO reqVO) {
        BigDecimal batch = reqVO.getBatchQty();
        if (batch == null || batch.compareTo(BigDecimal.ZERO) <= 0 || !isQuantityRepresentable(batch)) {
            throw exception(ACCEPTANCE_APPLICATION_QUANTITY_INVALID);
        }
        validateProcessText(reqVO);
    }

    private void normalizeWholeOrderRework(ProjectAcceptanceApplicationProcessReqVO reqVO) {
        if (!Boolean.TRUE.equals(reqVO.getFullRework())) {
            return;
        }
        reqVO.setQualifiedQty(BigDecimal.ZERO);
        reqVO.setUnqualifiedQty(reqVO.getBatchQty());
    }

    private String resolveResult(BigDecimal qualified, BigDecimal unqualified) {
        if (qualified.compareTo(BigDecimal.ZERO) > 0 && unqualified.compareTo(BigDecimal.ZERO) > 0) {
            return ProjectAcceptanceResultEnum.MIXED.getResult();
        }
        return qualified.compareTo(BigDecimal.ZERO) > 0
                ? ProjectAcceptanceResultEnum.QUALIFIED.getResult()
                : ProjectAcceptanceResultEnum.UNQUALIFIED.getResult();
    }

    private void validateCreateText(ProjectAcceptanceApplicationCreateReqVO reqVO) {
        if ((StrUtil.isNotBlank(reqVO.getRequestId()) && codePointLength(reqVO.getRequestId()) > 100)
                || codePointLength(reqVO.getRemark()) > 500) {
            throw exception(ACCEPTANCE_APPLICATION_TEXT_INVALID);
        }
    }

    private void validateProcessText(ProjectAcceptanceApplicationProcessReqVO reqVO) {
        if (codePointLength(reqVO.getProblemDesc()) > 1000
                || codePointLength(reqVO.getReworkRequirement()) > 1000
                || codePointLength(reqVO.getRemark()) > 500) {
            throw exception(ACCEPTANCE_APPLICATION_TEXT_INVALID);
        }
    }

    private int codePointLength(String value) {
        return value == null ? 0 : value.codePointCount(0, value.length());
    }

    private boolean isQuantityRepresentable(BigDecimal value) {
        if (value == null || value.compareTo(new BigDecimal("100000000000000")) >= 0) {
            return false;
        }
        try {
            value.setScale(4, RoundingMode.UNNECESSARY);
            return true;
        } catch (ArithmeticException ex) {
            return false;
        }
    }

    private String generateAcceptanceNo() {
        return "YA-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private Map<String, Object> snapshot(ProjectAcceptanceApplicationDO application) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", application.getId());
        snapshot.put("acceptanceNo", application.getAcceptanceNo());
        snapshot.put("projectId", application.getProjectId());
        snapshot.put("processTaskId", application.getProcessTaskId());
        snapshot.put("roundNo", application.getRoundNo());
        snapshot.put("status", application.getStatus());
        snapshot.put("result", application.getResult());
        snapshot.put("acceptanceRecordId", application.getAcceptanceRecordId());
        snapshot.put("reworkId", application.getReworkId());
        snapshot.put("inspectorUserId", application.getInspectorUserId());
        snapshot.put("inspectTime", application.getInspectTime());
        snapshot.put("batchQty", application.getBatchQty());
        snapshot.put("qualifiedQty", application.getQualifiedQty());
        snapshot.put("unqualifiedQty", application.getUnqualifiedQty());
        snapshot.put("problemDesc", application.getProblemDesc());
        snapshot.put("fullRework", application.getFullRework());
        snapshot.put("attachmentUrls", copySnapshotValue(application.getAttachmentUrls()));
        snapshot.put("customData", copySnapshotValue(application.getCustomData()));
        return snapshot;
    }

    private Map<String, Object> snapshotWithStatus(ProjectAcceptanceApplicationDO application, String status) {
        Map<String, Object> snapshot = snapshot(application);
        snapshot.put("status", status);
        return snapshot;
    }

    private Map<String, Object> snapshotAfterProcess(ProjectAcceptanceApplicationDO current,
            ProjectAcceptanceApplicationDO update) {
        Map<String, Object> snapshot = snapshot(current);
        snapshot.put("status", update.getStatus());
        snapshot.put("result", update.getResult());
        snapshot.put("inspectorUserId", update.getInspectorUserId());
        snapshot.put("inspectTime", update.getInspectTime());
        snapshot.put("batchQty", update.getBatchQty());
        snapshot.put("qualifiedQty", update.getQualifiedQty());
        snapshot.put("unqualifiedQty", update.getUnqualifiedQty());
        snapshot.put("problemDesc", update.getProblemDesc());
        snapshot.put("fullRework", update.getFullRework());
        snapshot.put("attachmentUrls", copySnapshotValue(update.getAttachmentUrls()));
        snapshot.put("customData", copySnapshotValue(update.getCustomData()));
        snapshot.put("acceptanceRecordId", update.getAcceptanceRecordId());
        snapshot.put("reworkId", update.getReworkId());
        return snapshot;
    }

    private Object copySnapshotValue(Object value) {
        return copySnapshotValue(value, new IdentityHashMap<>());
    }

    private Object copySnapshotValue(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
        if (value == null || isImmutableSnapshotLeaf(value)) {
            return value;
        }
        if (!(value instanceof Map || value instanceof List || value instanceof Set || value.getClass().isArray())) {
            throw new IllegalStateException("Unsupported mutable snapshot value type: "
                    + value.getClass().getName());
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("Cyclic snapshot container detected: " + value.getClass().getName());
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(copySnapshotValue(entry.getKey(), activeContainers),
                            copySnapshotValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            if (value instanceof List) {
                List<Object> copy = new ArrayList<>(((List<?>) value).size());
                for (Object item : (List<?>) value) {
                    copy.add(copySnapshotValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Set) {
                Set<Object> copy = new LinkedHashSet<>();
                for (Object item : (Set<?>) value) {
                    copy.add(copySnapshotValue(item, activeContainers));
                }
                return copy;
            }
            int length = Array.getLength(value);
            Object copy = Array.newInstance(value.getClass().getComponentType(), length);
            for (int index = 0; index < length; index++) {
                Array.set(copy, index, copySnapshotValue(Array.get(value, index), activeContainers));
            }
            return copy;
        } finally {
            activeContainers.remove(value);
        }
    }

    private boolean isImmutableSnapshotLeaf(Object value) {
        return value instanceof String || value instanceof Boolean || value instanceof Character
                || value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof Float || value instanceof Double
                || value instanceof BigInteger || value instanceof BigDecimal
                || value instanceof LocalDate || value instanceof LocalDateTime;
    }

}
