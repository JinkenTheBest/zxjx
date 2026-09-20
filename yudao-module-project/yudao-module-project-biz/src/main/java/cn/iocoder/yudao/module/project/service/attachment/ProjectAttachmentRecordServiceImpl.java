package cn.iocoder.yudao.module.project.service.attachment;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentObjectAdapter;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_BIZ_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_OBJECT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectAttachmentRecordServiceImpl implements ProjectAttachmentRecordService {

    private static final int MAX_REASON_LENGTH = 500;

    @Resource
    private ProjectAttachmentRecordMapper attachmentMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Resource
    private ProjectOperationLogService operationLogService;
    @Resource
    private FileApi fileApi;
    @Resource
    private List<ProjectAttachmentObjectAdapter> objectAdapters;

    private Map<String, ProjectAttachmentObjectAdapter> objectAdapterIndex = Collections.emptyMap();

    @PostConstruct
    public void initObjectAdapters() {
        Map<String, ProjectAttachmentObjectAdapter> index = new LinkedHashMap<>();
        for (ProjectAttachmentObjectAdapter adapter : objectAdapters) {
            if (index.put(adapter.getObjectCode(), adapter) != null) {
                throw new IllegalStateException("Duplicate attachment object adapter: " + adapter.getObjectCode());
            }
        }
        objectAdapterIndex = Collections.unmodifiableMap(index);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectAttachmentRecordSaveReqVO reqVO, Long operatorUserId) {
        String normalizedRemark = normalizeRemark(reqVO.getRemark());
        validatePlanAttachmentEditable(reqVO.getObjectCode(), reqVO.getBizId());
        Long projectId = resolveProjectId(reqVO.getObjectCode(), reqVO.getBizId());
        if (projectId != null && projectBaseMapper.selectByIdForUpdate(projectId) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        FileValidationRespDTO file = fileApi.validateFile(reqVO.getFileUrl(), reqVO.getFileName(),
                reqVO.getFileType(), reqVO.getFileSize());
        if (file == null) {
            throw exception(ATTACHMENT_FILE_INVALID);
        }
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .objectCode(reqVO.getObjectCode())
                .bizId(reqVO.getBizId())
                .projectId(projectId)
                .fileName(file.getName())
                .fileUrl(file.getUrl())
                .fileType(file.getType())
                .fileSize(file.getSize())
                .uploadUserId(operatorUserId)
                .uploadTime(LocalDateTime.now())
                .remark(normalizedRemark)
                .build();
        int insertedRows = attachmentMapper.insert(record);
        if (insertedRows != 1) {
            throw persistenceFailure("附件记录写入", insertedRows);
        }
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long operatorUserId, String reason) {
        String normalizedReason = validateDeleteReason(reason);
        validateOperatorUserId(operatorUserId);
        ProjectAttachmentRecordDO record = attachmentMapper.selectById(id);
        boolean planOwned = false;
        if (record == null) {
            ProjectAttachmentRecordDO candidate = DataPermissionUtils.executeIgnore(() -> attachmentMapper.selectById(id));
            if (candidate != null && candidate.getProjectId() == null
                    && isVisibleMultiProjectPlan(candidate.getObjectCode(), candidate.getBizId())) {
                record = candidate;
                planOwned = true;
            }
        } else if (record.getProjectId() == null) {
            planOwned = isVisibleMultiProjectPlan(record.getObjectCode(), record.getBizId());
            if (!planOwned) throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
        }
        if (record == null) {
            throw exception(ATTACHMENT_RECORD_NOT_EXISTS);
        }
        validatePlanAttachmentEditable(record.getObjectCode(), record.getBizId());
        int deletedRows = planOwned
                ? DataPermissionUtils.executeIgnore(() -> attachmentMapper.deleteById(id))
                : attachmentMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceFailure("附件记录删除", deletedRows);
        }
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(record.getObjectCode())
                .bizId(record.getBizId())
                .projectId(record.getProjectId())
                .actionType("attachment_delete")
                .actionName("删除业务附件关联")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(record))
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public List<ProjectAttachmentRecordDO> list(String objectCode, Long bizId) {
        Long projectId = resolveVisibleProjectId(objectCode, bizId);
        if (projectId == null) {
            return DataPermissionUtils.executeIgnore(
                    () -> attachmentMapper.selectListByObjectCodeAndBizId(objectCode, bizId));
        }
        return attachmentMapper.selectListByObjectCodeAndBizId(objectCode, bizId);
    }

    private Long resolveVisibleProjectId(String objectCode, Long bizId) {
        Long projectId = resolveProjectId(objectCode, bizId);
        if (projectId != null && projectBaseMapper.selectById(projectId) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return projectId;
    }

    private Long resolveProjectId(String objectCode, Long bizId) {
        ProjectAttachmentObjectAdapter adapter = objectAdapterIndex.get(objectCode);
        if (adapter == null) {
            throw exception(ATTACHMENT_OBJECT_INVALID);
        }
        Long projectId = adapter.findProjectId(bizId);
        if (projectId == null && !isVisibleMultiProjectPlan(objectCode, bizId)) {
            throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
        }
        return projectId;
    }

    private void validatePlanAttachmentEditable(String objectCode, Long bizId) {
        if (!"project_plan_approval".equals(objectCode)) return;
        ProjectPlanApprovalDO plan = planApprovalMapper.selectByIdForUpdate(bizId);
        if (plan == null || Boolean.TRUE.equals(plan.getDeleted())) {
            throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
        }
        if (!"draft".equals(plan.getStatus())) {
            throw invalidParamException("计划已提交审批，附件不可新增或删除");
        }
    }

    private boolean isVisibleMultiProjectPlan(String objectCode, Long bizId) {
        if (!"project_plan_approval".equals(objectCode) || bizId == null) return false;
        // Keep the tenant and applicant data permission checks used by plan details.
        ProjectPlanApprovalDO plan = planApprovalMapper.selectById(bizId);
        return plan != null && !Boolean.TRUE.equals(plan.getDeleted()) && plan.getProjectId() == null
                && ("purchase".equals(plan.getPlanType()) || "采购".equals(plan.getPlanType()));
    }

    private String validateDeleteReason(String reason) {
        String normalizedReason = StrUtil.trim(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw exception(ATTACHMENT_REASON_REQUIRED);
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > MAX_REASON_LENGTH) {
            throw invalidParamException("删除原因不能超过 500 个字符");
        }
        return normalizedReason;
    }

    private String normalizeRemark(String remark) {
        if (remark == null) {
            return null;
        }
        String normalizedRemark = StrUtil.trim(remark);
        if (normalizedRemark.codePointCount(0, normalizedRemark.length()) > MAX_REASON_LENGTH) {
            throw invalidParamException("备注不能超过 500 个字符");
        }
        return normalizedRemark;
    }

    private IllegalStateException persistenceFailure(String operation, int actualRows) {
        return new IllegalStateException(operation + "影响行数异常: actualRows=" + actualRows);
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private Map<String, Object> buildSnapshot(ProjectAttachmentRecordDO record) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("attachmentId", record.getId());
        snapshot.put("objectCode", record.getObjectCode());
        snapshot.put("bizId", record.getBizId());
        snapshot.put("projectId", record.getProjectId());
        snapshot.put("fileName", record.getFileName());
        snapshot.put("fileUrl", record.getFileUrl());
        snapshot.put("fileType", record.getFileType());
        snapshot.put("fileSize", record.getFileSize());
        snapshot.put("uploadUserId", record.getUploadUserId());
        snapshot.put("uploadTime", record.getUploadTime());
        snapshot.put("remark", record.getRemark());
        return snapshot;
    }

}
