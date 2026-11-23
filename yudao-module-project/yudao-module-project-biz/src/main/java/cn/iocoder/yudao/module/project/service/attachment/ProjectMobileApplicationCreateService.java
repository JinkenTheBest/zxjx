package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationAttachmentReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationWithAttachmentsReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 一次事务保存申请和初始附件，按请求编号恢复丢失的响应。 */
@Service
public class ProjectMobileApplicationCreateService {
    private static final String COST = "project_cost_apply";
    private static final String MATERIAL = "project_material_requisition";
    private static final String ACTION = "mobile_create_with_attachments";

    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectCostApplyMapper costMapper;
    @Resource private ProjectMaterialRequisitionMapper materialMapper;
    @Resource private ProjectCostApplyService costService;
    @Resource private ProjectMaterialRequisitionService materialService;
    @Resource private ProjectMobileApplicationAttachmentService attachmentService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private ProjectOperationLogMapper operationLogMapper;
    @Resource private ProjectApplicationActionPolicy actionPolicy;

    @Transactional(rollbackFor = Exception.class)
    public Long createCost(ProjectMobileApplicationWithAttachmentsReqVO.Cost request, Long userId, Long deptId) {
        requireCreate(userId, "project:cost-apply:create");
        String payload = JsonUtils.toJsonString(request);
        ProjectCostApplyDO existing = costMapper.selectByApplyNo(request.getApplication().getApplyNo());
        if (existing != null) {
            return recover(COST, existing.getId(), existing.getCreator(), request.getRequestId(), payload, userId);
        }
        ProjectCostApplySaveReqVO data = BeanUtils.toBean(request.getApplication(), ProjectCostApplySaveReqVO.class);
        data.setApplicantUserId(userId);
        data.setApplicantDeptId(deptId);
        Long id = costService.createMyCostApply(userId, deptId, data);
        saveAttachments(COST, id, request.getAttachments(), userId);
        saveReceipt(COST, id, data.getProjectId(), request.getRequestId(), payload, userId);
        return id;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createMaterial(ProjectMobileApplicationWithAttachmentsReqVO.Material request, Long userId, Long deptId) {
        requireCreate(userId, "project:material-requisition:create");
        String payload = JsonUtils.toJsonString(request);
        ProjectMaterialRequisitionDO existing = materialMapper.selectByRequisitionNo(
                request.getApplication().getRequisitionNo());
        if (existing != null) {
            return recover(MATERIAL, existing.getId(), existing.getCreator(), request.getRequestId(), payload, userId);
        }
        ProjectMaterialRequisitionSaveReqVO data = BeanUtils.toBean(request.getApplication(),
                ProjectMaterialRequisitionSaveReqVO.class);
        data.setApplicantUserId(userId);
        data.setApplicantDeptId(deptId);
        Long id = materialService.createMyMaterialRequisition(userId, deptId, data);
        saveAttachments(MATERIAL, id, request.getAttachments(), userId);
        saveReceipt(MATERIAL, id, data.getProjectId(), request.getRequestId(), payload, userId);
        return id;
    }

    private void requireCreate(Long userId, String permission) {
        if (!permissionApi.hasAnyPermissions(userId, permission)) throw exception(FORBIDDEN);
    }

    private void saveAttachments(String objectCode, Long id,
            List<ProjectMobileApplicationWithAttachmentsReqVO.Attachment> attachments, Long userId) {
        for (ProjectMobileApplicationWithAttachmentsReqVO.Attachment file : attachments) {
            ProjectMobileApplicationAttachmentReqVO request = new ProjectMobileApplicationAttachmentReqVO();
            request.setObjectCode(objectCode);
            request.setBizId(id);
            request.setFileName(file.getFileName());
            request.setFileUrl(file.getFileUrl());
            attachmentService.createForValidatedDraft(request, userId);
        }
    }

    private void saveReceipt(String objectCode, Long id, Long projectId, String requestId, String payload, Long userId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("requestId", requestId);
        snapshot.put("payload", payload);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(objectCode).bizId(id).projectId(projectId).actionType(ACTION)
                .actionName("新建申请并关联附件").operatorUserId(userId)
                .beforeSnapshot(Collections.emptyMap()).afterSnapshot(snapshot).build());
    }

    private Long recover(String objectCode, Long id, String creator, String requestId, String payload, Long userId) {
        actionPolicy.assertOwner(userId, creator);
        List<ProjectOperationLogDO> logs = DataPermissionUtils.executeIgnore(() ->
                operationLogMapper.selectListByObjectCodeAndBizId(objectCode, id));
        boolean matched = logs.stream().anyMatch(log -> ACTION.equals(log.getActionType())
                && Objects.equals(log.getOperatorUserId(), userId) && log.getAfterSnapshot() != null
                && Objects.equals(log.getAfterSnapshot().get("requestId"), requestId)
                && Objects.equals(log.getAfterSnapshot().get("payload"), payload));
        if (!matched) throw invalidParamException("申请保存失败：申请单号已存在，请检查后重试");
        return id;
    }
}
