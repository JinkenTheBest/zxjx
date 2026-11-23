package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationAttachmentReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_BIZ_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_OBJECT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_RECORD_NOT_EXISTS;

/** 本人申请附件操作，租户管理员可以读取同租户申请附件。 */
@Service
public class ProjectMobileApplicationAttachmentService {
    private static final String COST = "project_cost_apply";
    private static final String MATERIAL = "project_material_requisition";
    private static final long MAX_SIZE = 16L * 1024 * 1024;

    @Resource private ProjectCostApplyMapper costMapper;
    @Resource private ProjectMaterialRequisitionMapper materialMapper;
    @Resource private ProjectAttachmentRecordMapper attachmentMapper;
    @Resource private ProjectApplicationActionPolicy actionPolicy;
    @Resource private PermissionCommonApi permissionApi;
    @Resource private FileApi fileApi;
    @Resource private ProjectOperationLogService operationLogService;

    public List<ProjectAttachmentRecordDO> list(String objectCode, Long bizId, Long userId) {
        boolean admin = permissionApi.hasAnyRoles(userId, "tenant_admin", "super_admin");
        Application application = admin
                ? DataPermissionUtils.executeIgnore(() -> application(objectCode, bizId, false))
                : application(objectCode, bizId, false);
        if (!admin && !Objects.equals(application.applicantUserId, userId)) {
            throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
        }
        requirePermission(userId, objectCode, false);
        return DataPermissionUtils.executeIgnore(() ->
                attachmentMapper.selectListByObjectCodeAndBizId(objectCode, bizId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectMobileApplicationAttachmentReqVO request, Long userId) {
        requirePermission(userId, request.getObjectCode(), true);
        return createForValidatedDraft(request, userId);
    }

    Long createForValidatedDraft(ProjectMobileApplicationAttachmentReqVO request, Long userId) {
        Application application = application(request.getObjectCode(), request.getBizId(), true);
        validateEditable(application, userId);
        FileValidationRespDTO file = fileApi.findUploadedFile(request.getFileUrl(), request.getFileName(), userId);
        if (file == null || file.getSize() == null || file.getSize() < 0 || file.getSize() > MAX_SIZE
                || file.getUrl() == null || file.getName() == null || file.getType() == null) {
            throw exception(ATTACHMENT_FILE_INVALID);
        }
        List<ProjectAttachmentRecordDO> records = DataPermissionUtils.executeIgnore(() ->
                attachmentMapper.selectListByObjectCodeAndBizId(request.getObjectCode(), request.getBizId()));
        for (ProjectAttachmentRecordDO record : records) {
            if (Objects.equals(record.getFileUrl(), file.getUrl())) return record.getId();
        }
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .objectCode(request.getObjectCode()).bizId(request.getBizId()).projectId(application.projectId)
                .fileName(file.getName()).fileUrl(file.getUrl()).fileType(file.getType())
                .fileSize(file.getSize()).uploadUserId(userId).uploadTime(LocalDateTime.now()).build();
        int count = attachmentMapper.insert(record);
        if (count != 1) throw new IllegalStateException("申请附件新增失败：写入记录数量异常");
        return record.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long userId) {
        ProjectAttachmentRecordDO record = DataPermissionUtils.executeIgnore(() -> attachmentMapper.selectById(id));
        if (record == null) throw exception(ATTACHMENT_RECORD_NOT_EXISTS);
        requirePermission(userId, record.getObjectCode(), true);
        Application application = application(record.getObjectCode(), record.getBizId(), true);
        validateEditable(application, userId);
        int count = DataPermissionUtils.executeIgnore(() -> attachmentMapper.deleteById(id));
        if (count != 1) throw new IllegalStateException("申请附件删除失败：删除记录数量异常");
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("attachmentId", id);
        snapshot.put("fileName", record.getFileName());
        snapshot.put("fileUrl", record.getFileUrl());
        snapshot.put("fileType", record.getFileType());
        snapshot.put("fileSize", record.getFileSize());
        snapshot.put("uploadUserId", record.getUploadUserId());
        snapshot.put("uploadTime", record.getUploadTime());
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(record.getObjectCode()).bizId(record.getBizId()).projectId(record.getProjectId())
                .actionType("attachment_delete").actionName("删除业务附件关联").reason("申请草稿移除附件")
                .operatorUserId(userId).beforeSnapshot(snapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true)).build());
    }

    private void requirePermission(Long userId, String objectCode, boolean write) {
        String prefix;
        if (COST.equals(objectCode)) prefix = "project:cost-apply:";
        else if (MATERIAL.equals(objectCode)) prefix = "project:material-requisition:";
        else throw exception(ATTACHMENT_OBJECT_INVALID);
        boolean allowed = write
                ? permissionApi.hasAnyPermissions(userId, prefix + "update")
                : permissionApi.hasAnyPermissions(userId, prefix + "query");
        if (!allowed) throw exception(FORBIDDEN);
    }

    private Application application(String objectCode, Long bizId, boolean lock) {
        if (COST.equals(objectCode)) {
            ProjectCostApplyDO value = lock ? costMapper.selectByIdForUpdate(bizId) : costMapper.selectById(bizId);
            if (value == null) throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
            return new Application(value.getApplicantUserId(), value.getCreator(), value.getApprovalStatus(),
                    value.getLatestFlag(), value.getProjectId());
        }
        if (MATERIAL.equals(objectCode)) {
            ProjectMaterialRequisitionDO value = lock ? materialMapper.selectByIdForUpdate(bizId) : materialMapper.selectById(bizId);
            if (value == null) throw exception(ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
            return new Application(value.getApplicantUserId(), value.getCreator(), value.getApprovalStatus(),
                    value.getLatestFlag(), value.getProjectId());
        }
        throw exception(ATTACHMENT_OBJECT_INVALID);
    }

    private void validateEditable(Application application, Long userId) {
        actionPolicy.assertOwner(userId, application.creator);
        if (!ProjectApprovalStatusEnum.DRAFT.getStatus().equals(application.status)
                || !Boolean.TRUE.equals(application.latest)) {
            throw invalidParamException("申请附件操作失败：仅可修改本人最新草稿的附件");
        }
    }

    private static class Application {
        final Long applicantUserId;
        final String creator;
        final String status;
        final Boolean latest;
        final Long projectId;

        Application(Long applicantUserId, String creator, String status, Boolean latest, Long projectId) {
            this.applicantUserId = applicantUserId;
            this.creator = creator;
            this.status = status;
            this.latest = latest;
            this.projectId = projectId;
        }
    }
}
