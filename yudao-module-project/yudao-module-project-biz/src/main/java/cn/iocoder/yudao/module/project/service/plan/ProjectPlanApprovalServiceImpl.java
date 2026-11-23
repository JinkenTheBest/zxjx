package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalProgressService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.dto.ProjectPlanApprovalPageDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NODE_ALREADY_PROCESSED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_TOO_LONG;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_TYPE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectPlanApprovalServiceImpl implements ProjectPlanApprovalService {

    public static final String PROCESS_KEY = "project_plan_approval";

    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Resource
    private ProjectPlanPurchaseItemService purchaseItemService;
    @Resource
    private ProjectPurchaseProcessGate purchaseProcessGate;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private BpmProcessInstanceApi processInstanceApi;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectApplicationActionPolicy applicationActionPolicy;
    @Resource
    private ProjectApplicationApprovalProgressService approvalProgressService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlanApproval(Long loginUserId, Long loginDeptId, ProjectPlanApprovalSaveReqVO createReqVO) {
        validateOperatorUserId(loginUserId);
        validateOptionalRemark(createReqVO.getRemark());
        boolean purchase = ProjectPlanPurchaseItemService.isPurchase(createReqVO.getPlanType());
        if (!purchase && !isOutsourcing(createReqVO.getPlanType())) {
            throw exception(PLAN_APPROVAL_TYPE_INVALID);
        }
        if (!purchase) {
            validateProjectExists(createReqVO.getProjectId());
        }
        ProjectPlanApprovalDO planApproval = BeanUtils.toBean(createReqVO, ProjectPlanApprovalDO.class);
        planApproval.setPlanNo(validatePlanName(createReqVO.getPlanNo(), null));
        planApproval.setManualMaterialPurchase(purchase);
        if (purchase) {
            ProjectPlanPurchaseItemService.validateApplicationAmount(createReqVO.getAmount());
            planApproval.setProjectId(null);
            purchaseItemService.validateForApplication(createReqVO.getPurchaseItems(), true);
            planApproval.setAmount(null);
        }
        applyTax(planApproval, null, createReqVO, purchase);
        planApproval.setStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        planApproval.setApplicantUserId(loginUserId);
        planApproval.setApplicantDeptId(loginDeptId);
        int insertedRows = projectPlanApprovalMapper.insert(planApproval);
        validateInsertedExactlyOne(insertedRows);
        purchaseItemService.replaceItems(planApproval.getId(), planApproval.getPlanType(), createReqVO.getPurchaseItems(),
                Boolean.TRUE.equals(planApproval.getManualMaterialPurchase()));
        projectCustomIndexService.refreshIndex(PROCESS_KEY, planApproval.getId(), createReqVO.getCustomData());
        createOperationLog(planApproval, "plan_create", "创建计划审批", loginUserId, loginDeptId,
                null, createReqVO.getRemark(), Collections.emptyMap(), buildSnapshot(planApproval));
        return planApproval.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlanApproval(Long loginUserId, Long loginDeptId, ProjectPlanApprovalSaveReqVO updateReqVO) {
        validateOperatorUserId(loginUserId);
        validateOptionalRemark(updateReqVO.getRemark());
        if (updateReqVO.getId() == null) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        ProjectPlanApprovalDO dbPlanApproval = validatePlanApprovalForUpdate(updateReqVO.getId());
        applicationActionPolicy.assertOwner(loginUserId, dbPlanApproval.getCreator());
        validateDraft(dbPlanApproval);
        boolean purchase = ProjectPlanPurchaseItemService.isPurchase(updateReqVO.getPlanType());
        if (!purchase) {
            validateProjectExists(updateReqVO.getProjectId());
        }
        Map<String, Object> beforeSnapshot = buildSnapshot(dbPlanApproval);
        ProjectPlanApprovalDO updateObj = BeanUtils.toBean(updateReqVO, ProjectPlanApprovalDO.class);
        updateObj.setManualMaterialPurchase(dbPlanApproval.getManualMaterialPurchase());
        if (purchase && Boolean.FALSE.equals(updateObj.getManualMaterialPurchase())) {
            updateObj.setManualMaterialPurchase(true);
        }
        boolean manualMaterial = Boolean.TRUE.equals(updateObj.getManualMaterialPurchase());
        updateObj.setPlanNo(validatePlanName(updateReqVO.getPlanNo(), dbPlanApproval.getId()));
        if (updateObj.getContent() == null) {
            updateObj.setContent(dbPlanApproval.getContent());
        }
        if (updateObj.getSourceId() == null) {
            updateObj.setSourceId(dbPlanApproval.getSourceId());
        }
        if (updateObj.getSupplier() == null) {
            updateObj.setSupplier(dbPlanApproval.getSupplier());
        }
        if (updateObj.getAmount() == null) {
            updateObj.setAmount(dbPlanApproval.getAmount());
        }
        if (updateObj.getBudget() == null) {
            updateObj.setBudget(dbPlanApproval.getBudget());
        }
        if (updateObj.getReason() == null) {
            updateObj.setReason(dbPlanApproval.getReason());
        }
        if (updateObj.getAttachmentUrls() == null) {
            updateObj.setAttachmentUrls(dbPlanApproval.getAttachmentUrls());
        }
        if (updateObj.getCustomData() == null) {
            updateObj.setCustomData(dbPlanApproval.getCustomData());
        }
        if (updateObj.getRemark() == null) {
            updateObj.setRemark(dbPlanApproval.getRemark());
        }
        if (purchase) {
            ProjectPlanPurchaseItemService.validateApplicationAmount(updateReqVO.getAmount());
            updateObj.setProjectId(null);
            purchaseItemService.validateForApplication(updateReqVO.getPurchaseItems(), manualMaterial);
            updateObj.setAmount(null);
        }
        applyTax(updateObj, dbPlanApproval, updateReqVO, purchase);
        updateObj.setStatus(dbPlanApproval.getStatus());
        updateObj.setProcessInstanceId(dbPlanApproval.getProcessInstanceId());
        updateObj.setApplicantUserId(dbPlanApproval.getApplicantUserId());
        updateObj.setApplicantDeptId(dbPlanApproval.getApplicantDeptId());
        updateObj.setSubmitTime(dbPlanApproval.getSubmitTime());
        updateObj.setApproveTime(dbPlanApproval.getApproveTime());
        int updatedRows = projectPlanApprovalMapper.updateDraft(updateObj);
        validateUpdatedExactlyOne(updatedRows);
        purchaseItemService.replaceItems(updateObj.getId(), updateObj.getPlanType(), updateReqVO.getPurchaseItems(), manualMaterial);
        projectCustomIndexService.refreshIndex(PROCESS_KEY, updateReqVO.getId(), updateObj.getCustomData());
        createOperationLog(updateObj, "plan_update", "更新计划审批", loginUserId, loginDeptId,
                null, updateObj.getRemark(), beforeSnapshot, buildSnapshot(updateObj));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitPlanApproval(Long loginUserId, Long loginDeptId, Long id,
            Map<String, List<Long>> startUserSelectAssignees) {
        validateOperatorUserId(loginUserId);
        ProjectPlanApprovalDO planApproval = validatePlanApprovalForUpdate(id);
        applicationActionPolicy.assertOwner(loginUserId, planApproval.getCreator());
        validateDraft(planApproval);
        Map<String, Object> beforeSnapshot = buildSnapshot(planApproval);
        purchaseItemService.validateForSubmit(id, planApproval.getPlanType(), Boolean.TRUE.equals(planApproval.getManualMaterialPurchase()));
        if (ProjectPlanPurchaseItemService.isPurchase(planApproval.getPlanType())) {
            ProjectPlanPurchaseItemService.validateApplicationAmount(planApproval.getAmount());
            planApproval.setAmount(null);
        }
        BpmProcessInstanceCreateReqDTO processReq = buildProcessReqDTO(planApproval, startUserSelectAssignees);
        if (ProjectPlanPurchaseItemService.isPurchase(planApproval.getPlanType())) {
            purchaseProcessGate.validateSubmit(loginUserId, processReq);
        }
        String processInstanceId = processInstanceApi.createProcessInstance(loginUserId, processReq);
        LocalDateTime submitTime = LocalDateTime.now();
        int updatedRows = projectPlanApprovalMapper.updateById(ProjectPlanApprovalDO.builder()
                .id(id)
                .amount(planApproval.getAmount())
                .status(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId(processInstanceId)
                .submitTime(submitTime)
                .build());
        requireSingleRowWrite("submitPlanApproval.updateStatus", updatedRows);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("amount", planApproval.getAmount());
        afterSnapshot.put("status", ProjectApprovalStatusEnum.PROCESSING.getStatus());
        afterSnapshot.put("processInstanceId", processInstanceId);
        afterSnapshot.put("submitTime", submitTime);
        createOperationLog(planApproval, "plan_submit", "提交计划审批", loginUserId, loginDeptId,
                null, planApproval.getRemark(), beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlanApproval(Long loginUserId, Long loginDeptId, Long id) {
        validateOperatorUserId(loginUserId);
        ProjectPlanApprovalDO planApproval = validatePlanApprovalForUpdate(id);
        applicationActionPolicy.assertOwner(loginUserId, planApproval.getCreator());
        validateDraft(planApproval);
        Map<String, Object> beforeSnapshot = buildSnapshot(planApproval);
        int updatedRows = projectPlanApprovalMapper.deleteById(id);
        requireSingleRowWrite("deletePlanApproval.delete", updatedRows);
        purchaseItemService.replaceItems(id, null, Collections.emptyList(), false);
        projectCustomIndexService.deleteIndex(PROCESS_KEY, id);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("deleted", true);
        createOperationLog(planApproval, "plan_delete", "删除计划审批草稿", loginUserId, loginDeptId,
                null, null, beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawPlanApproval(Long loginUserId, Long loginDeptId, Long id, String reason) {
        String normalizedReason = validateAndNormalizeReason(reason);
        validateOperatorUserId(loginUserId);
        ProjectPlanApprovalDO planApproval = validatePlanApprovalForUpdate(id);
        applicationActionPolicy.assertOwner(loginUserId, planApproval.getCreator());
        if (hasApprovalNodeMarker(planApproval)) {
            throw exception(PLAN_APPROVAL_NODE_ALREADY_PROCESSED);
        }
        validateWithdrawable(planApproval);
        approvalProgressService.assertNoCompletedApprovalTask(planApproval.getProcessInstanceId());
        Map<String, Object> beforeSnapshot = buildSnapshot(planApproval);
        processInstanceApi.cancelProcessInstanceByAdmin(loginUserId, planApproval.getProcessInstanceId(),
                normalizedReason);
        int updatedRows = projectPlanApprovalMapper.updateById(ProjectPlanApprovalDO.builder()
                .id(id)
                .status(ProjectApprovalStatusEnum.WITHDRAWN.getStatus())
                .processInstanceId(planApproval.getProcessInstanceId())
                .build());
        requireSingleRowWrite("withdrawPlanApproval.updateStatus", updatedRows);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("status", ProjectApprovalStatusEnum.WITHDRAWN.getStatus());
        createOperationLog(planApproval, "plan_withdraw", "撤回计划审批", loginUserId, loginDeptId,
                normalizedReason, null, beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approvePlanApproval(String processInstanceId, Long operatorUserId, String approvalOpinion) {
        String normalizedApprovalOpinion = validateAndNormalizeApprovalOpinion(approvalOpinion);
        validateOperatorUserId(operatorUserId);
        ProjectPlanApprovalDO planApproval = validatePlanApprovalByProcessInstanceIdForUpdate(processInstanceId);
        if (ObjectUtil.equal(ProjectApprovalStatusEnum.APPROVED.getStatus(), planApproval.getStatus())) {
            return;
        }
        validateProcessing(planApproval);
        if (ProjectPlanPurchaseItemService.isPurchase(planApproval.getPlanType())) {
            ProjectPlanPurchaseItemService.validatePricingComplete(purchaseItemService.getItems(planApproval.getId()), planApproval.getAmount());
        }
        Map<String, Object> beforeSnapshot = buildSnapshot(planApproval);
        LocalDateTime approveTime = LocalDateTime.now();
        int updatedRows = projectPlanApprovalMapper.updateById(ProjectPlanApprovalDO.builder()
                .id(planApproval.getId())
                .status(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .processInstanceId(planApproval.getProcessInstanceId())
                .approveTime(approveTime)
                .build());
        requireSingleRowWrite("approvePlanApproval.updateStatus", updatedRows);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("status", ProjectApprovalStatusEnum.APPROVED.getStatus());
        afterSnapshot.put("approveTime", approveTime);
        createOperationLog(planApproval, "plan_approve", "计划审批通过", operatorUserId, null,
                null, normalizedApprovalOpinion, beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectPlanApproval(String processInstanceId, Long operatorUserId, String reason) {
        String normalizedReason = validateAndNormalizeReason(reason);
        validateOperatorUserId(operatorUserId);
        ProjectPlanApprovalDO planApproval = validatePlanApprovalByProcessInstanceIdForUpdate(processInstanceId);
        if (ObjectUtil.equal(ProjectApprovalStatusEnum.REJECTED.getStatus(), planApproval.getStatus())) {
            return;
        }
        validateProcessing(planApproval);
        Map<String, Object> beforeSnapshot = buildSnapshot(planApproval);
        int updatedRows = projectPlanApprovalMapper.updateById(ProjectPlanApprovalDO.builder()
                .id(planApproval.getId())
                .status(ProjectApprovalStatusEnum.REJECTED.getStatus())
                .processInstanceId(planApproval.getProcessInstanceId())
                .build());
        requireSingleRowWrite("rejectPlanApproval.updateStatus", updatedRows);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>(beforeSnapshot);
        afterSnapshot.put("status", ProjectApprovalStatusEnum.REJECTED.getStatus());
        createOperationLog(planApproval, "plan_reject", "计划审批驳回", operatorUserId, null,
                normalizedReason, null, beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markFirstApprovalNodeCompleted(String processInstanceId, String taskId, String taskDefinitionKey,
            Long tenantId, LocalDateTime completedAt) {
        if (tenantId == null || StrUtil.isBlank(processInstanceId) || StrUtil.isBlank(taskId)
                || StrUtil.isBlank(taskDefinitionKey) || completedAt == null) {
            return;
        }
        TenantUtils.execute(tenantId, () -> {
            ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper
                    .selectByProcessInstanceIdForUpdate(processInstanceId);
            if (planApproval == null || !ObjectUtil.equal(tenantId, planApproval.getTenantId())
                    || planApproval.getFirstNodeCompletedAt() != null
                    || planApproval.getFirstNodeTaskId() != null
                    || planApproval.getFirstNodeDefinitionKey() != null) {
                return;
            }
            if (ObjectUtil.equal(ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), planApproval.getStatus())) {
                throw exception(PLAN_APPROVAL_STATUS_INVALID);
            }
            if (!isApprovalInProgress(planApproval.getStatus())) {
                return;
            }
            int updatedRows = projectPlanApprovalMapper.updateById(ProjectPlanApprovalDO.builder()
                    .id(planApproval.getId())
                    .firstNodeCompletedAt(completedAt)
                    .firstNodeTaskId(taskId)
                    .firstNodeDefinitionKey(taskDefinitionKey)
                    .build());
            requireSingleRowWrite("markFirstApprovalNodeCompleted.updateMarker", updatedRows);
        });
    }

    @Override
    public ProjectPlanApprovalDO getPlanApproval(Long id) {
        return projectPlanApprovalMapper.selectById(id);
    }

    @Override
    public ProjectPlanApprovalDO validatePlanApproval(Long id) {
        return validatePlanApprovalExists(id);
    }

    @Override
    public ProjectPlanApprovalDO validateMyPlanApproval(Long applicantUserId, Long id) {
        ProjectPlanApprovalDO planApproval = validatePlanApprovalExists(id);
        if (applicantUserId == null || !applicantUserId.equals(planApproval.getApplicantUserId())) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        return planApproval;
    }

    @Override
    public PageResult<ProjectPlanApprovalDO> getPlanApprovalPage(ProjectPlanApprovalPageReqVO pageReqVO) {
        ProjectPlanApprovalPageDTO pageDTO = new ProjectPlanApprovalPageDTO();
        pageDTO.setPageNo(pageReqVO.getPageNo());
        pageDTO.setPageSize(pageReqVO.getPageSize());
        pageDTO.setPlanNo(pageReqVO.getPlanNo());
        pageDTO.setProjectId(pageReqVO.getProjectId());
        pageDTO.setPlanType(pageReqVO.getPlanType());
        pageDTO.setPurchaseOnly(pageReqVO.getPurchaseOnly());
        pageDTO.setExcludeFullyInbound(pageReqVO.getExcludeFullyInbound());
        pageDTO.setStatus(pageReqVO.getStatus());
        pageDTO.setApplicantUserId(pageReqVO.getApplicantUserId());
        pageDTO.setApplicantDeptId(pageReqVO.getApplicantDeptId());
        return projectPlanApprovalMapper.selectPage(pageDTO);
    }

    @Override
    public PageResult<ProjectPlanApprovalDO> getMyPlanApprovalPage(ProjectPlanApprovalPageReqVO pageReqVO) {
        Long applicantUserId = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        if (applicantUserId == null) {
            throw new IllegalStateException("请登录后查看本人计划申请");
        }
        pageReqVO.setApplicantUserId(applicantUserId);
        return getPlanApprovalPage(pageReqVO);
    }

    private ProjectPlanApprovalDO validatePlanApprovalExists(Long id) {
        ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectById(id);
        if (planApproval == null) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        return planApproval;
    }

    private ProjectPlanApprovalDO validatePlanApprovalForUpdate(Long id) {
        ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectByIdForUpdate(id);
        if (planApproval == null) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        return planApproval;
    }

    private ProjectPlanApprovalDO validatePlanApprovalByProcessInstanceIdForUpdate(String processInstanceId) {
        ProjectPlanApprovalDO planApproval =
                projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(processInstanceId);
        if (planApproval == null) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        return planApproval;
    }

    private void validateProjectExists(Long projectId) {
        if (projectId == null) throw exception(PROJECT_NOT_EXISTS);
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplicationForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
    }

    private boolean isApprovalInProgress(String status) {
        return ObjectUtil.equal(ProjectApprovalStatusEnum.SUBMITTED.getStatus(), status)
                || ObjectUtil.equal(ProjectApprovalStatusEnum.PROCESSING.getStatus(), status);
    }

    private String validatePlanName(String value, Long selfId) {
        String name = StrUtil.trim(value);
        if (StrUtil.isBlank(name) || name.length() > 64) {
            throw new IllegalArgumentException("计划名称不能为空且不能超过64个字符");
        }
        ProjectPlanApprovalDO existing = projectPlanApprovalMapper.selectByPlanNo(name);
        if (existing != null && !existing.getId().equals(selfId)) {
            throw exception(PLAN_APPROVAL_NO_DUPLICATE);
        }
        return name;
    }

    private void validateDraft(ProjectPlanApprovalDO planApproval) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.DRAFT.getStatus(), planApproval.getStatus())
                || StrUtil.isNotBlank(planApproval.getProcessInstanceId())) {
            throw exception(PLAN_APPROVAL_STATUS_INVALID);
        }
    }

    private void validateProcessing(ProjectPlanApprovalDO planApproval) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(), planApproval.getStatus())
                || StrUtil.isBlank(planApproval.getProcessInstanceId())) {
            throw exception(PLAN_APPROVAL_STATUS_INVALID);
        }
    }

    private void validateWithdrawable(ProjectPlanApprovalDO planApproval) {
        if (!isApprovalInProgress(planApproval.getStatus())
                || StrUtil.isBlank(planApproval.getProcessInstanceId())) {
            throw exception(PLAN_APPROVAL_STATUS_INVALID);
        }
    }

    private boolean hasApprovalNodeMarker(ProjectPlanApprovalDO planApproval) {
        return planApproval.getFirstNodeCompletedAt() != null
                || planApproval.getFirstNodeTaskId() != null
                || planApproval.getFirstNodeDefinitionKey() != null;
    }

    private String validateAndNormalizeReason(String reason) {
        String normalizedReason = StrUtil.trim(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw exception(PLAN_APPROVAL_REASON_REQUIRED);
        }
        validateTextLength(normalizedReason);
        return normalizedReason;
    }

    private String validateAndNormalizeApprovalOpinion(String approvalOpinion) {
        if (approvalOpinion == null) {
            return null;
        }
        String normalizedApprovalOpinion = StrUtil.trim(approvalOpinion);
        validateTextLength(normalizedApprovalOpinion);
        return normalizedApprovalOpinion;
    }

    private static boolean isOutsourcing(String planType) {
        return "outsourcing".equals(planType) || "外协".equals(planType);
    }

    private void applyTax(ProjectPlanApprovalDO plan, ProjectPlanApprovalDO stored,
                          ProjectPlanApprovalSaveReqVO request, boolean purchase) {
        boolean outsourcing = isOutsourcing(plan.getPlanType());
        if (outsourcing) {
            validateAmountPrecision(plan.getBudget(), "计划预算保存失败", "预算金额");
            // 历史申请金额与税字段保留原值，新外协申请仅记录预算金额。
            plan.setAmount(stored == null ? null : stored.getAmount());
            plan.setTaxRate(stored == null ? null : stored.getTaxRate());
            plan.setNetAmount(stored == null ? null : stored.getNetAmount());
            plan.setBudgetTaxRate(stored == null ? null : stored.getBudgetTaxRate());
            plan.setNetBudget(stored == null ? null : stored.getNetBudget());
            return;
        }
        BigDecimal storedAmountRate = stored == null ? null : stored.getTaxRate();
        if (storedAmountRate != null && storedAmountRate.signum() > 0) {
            String node = "计划申请金额保存失败";
            validateAmountPrecision(plan.getAmount(), node, "含税金额");
            BigDecimal amountRate = ProjectTaxMoney.resolveRate(storedAmountRate, request.getTaxRate(), node);
            plan.setTaxRate(amountRate);
            plan.setNetAmount(ProjectTaxMoney.net(plan.getAmount(), amountRate));
        } else {
            plan.setTaxRate(storedAmountRate);
        }
        String node = "计划预算保存失败";
        BigDecimal storedBudgetRate = stored == null ? null : stored.getBudgetTaxRate();
        if (purchase) {
            validateAmountPrecision(plan.getBudget(), node, "预算金额");
            // 保留此前版本的采购预算税值供追溯，采购预算保存与展示都以原预算金额为准。
            plan.setBudgetTaxRate(storedBudgetRate);
            plan.setNetBudget(stored == null ? null : stored.getNetBudget());
            return;
        }
        if (storedBudgetRate != null && storedBudgetRate.signum() > 0) {
            validateAmountPrecision(plan.getBudget(), node, "含税金额");
            BigDecimal budgetRate = ProjectTaxMoney.resolveRate(storedBudgetRate, request.getBudgetTaxRate(), node);
            plan.setBudgetTaxRate(budgetRate);
            plan.setNetBudget(ProjectTaxMoney.net(plan.getBudget(), budgetRate));
        } else {
            plan.setBudgetTaxRate(storedBudgetRate);
        }
    }

    private void validateAmountPrecision(BigDecimal amount, String node, String label) {
        if (amount == null) {
            return;
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() > 2 || normalized.precision() - normalized.scale() > 16) {
            throw exception0(400, node + "：" + label + "最多支持 16 位整数和 2 位小数");
        }
    }

    private void validateOptionalRemark(String remark) {
        if (remark != null) {
            validateTextLength(remark);
        }
    }

    private void validateTextLength(String text) {
        if (text.codePointCount(0, text.length()) > 500) {
            throw exception(PLAN_APPROVAL_REASON_TOO_LONG);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateInsertedExactlyOne(int insertedRows) {
        if (insertedRows != 1) {
            throw new IllegalStateException("Failed to create plan approval: expected 1 inserted row, but got "
                    + insertedRows);
        }
    }

    private void validateUpdatedExactlyOne(int updatedRows) {
        if (updatedRows != 1) {
            throw exception(PLAN_APPROVAL_STATUS_INVALID);
        }
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
    }

    private BpmProcessInstanceCreateReqDTO buildProcessReqDTO(ProjectPlanApprovalDO planApproval,
            Map<String, List<Long>> startUserSelectAssignees) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("planApprovalId", planApproval.getId());
        variables.put("planNo", planApproval.getPlanNo());
        variables.put("projectId", planApproval.getProjectId());
        variables.put("sourceId", planApproval.getSourceId());
        variables.put("planType", planApproval.getPlanType());
        variables.put("supplier", planApproval.getSupplier());
        variables.put("amount", planApproval.getAmount());
        variables.put("budget", planApproval.getBudget());
        variables.put("reason", planApproval.getReason());
        variables.put("attachmentUrls", planApproval.getAttachmentUrls());
        variables.put("applicantUserId", planApproval.getApplicantUserId());
        variables.put("applicantDeptId", planApproval.getApplicantDeptId());
        BpmProcessInstanceCreateReqDTO reqDTO = new BpmProcessInstanceCreateReqDTO();
        reqDTO.setProcessDefinitionKey(ProjectPlanPurchaseItemService.isPurchase(planApproval.getPlanType())
                ? projectApplicationProcessConfigService.getPlanApprovalProcessKey()
                : projectApplicationProcessConfigService.getGeneralPlanApprovalProcessKey());
        reqDTO.setVariables(variables);
        reqDTO.setBusinessKey(String.valueOf(planApproval.getId()));
        reqDTO.setStartUserSelectAssignees(startUserSelectAssignees);
        return reqDTO;
    }

    private Map<String, Object> buildSnapshot(ProjectPlanApprovalDO planApproval) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", planApproval.getId());
        snapshot.put("planNo", planApproval.getPlanNo());
        snapshot.put("projectId", planApproval.getProjectId());
        snapshot.put("sourceId", planApproval.getSourceId());
        snapshot.put("planType", planApproval.getPlanType());
        snapshot.put("purchaseItems", purchaseItemService.getItems(planApproval.getId()));
        snapshot.put("supplier", planApproval.getSupplier());
        snapshot.put("amount", planApproval.getAmount());
        snapshot.put("taxRate", planApproval.getTaxRate());
        snapshot.put("netAmount", planApproval.getNetAmount());
        snapshot.put("budget", planApproval.getBudget());
        snapshot.put("budgetTaxRate", planApproval.getBudgetTaxRate());
        snapshot.put("netBudget", planApproval.getNetBudget());
        snapshot.put("status", planApproval.getStatus());
        snapshot.put("processInstanceId", planApproval.getProcessInstanceId());
        snapshot.put("applicantUserId", planApproval.getApplicantUserId());
        snapshot.put("applicantDeptId", planApproval.getApplicantDeptId());
        snapshot.put("submitTime", planApproval.getSubmitTime());
        snapshot.put("approveTime", planApproval.getApproveTime());
        snapshot.put("content", planApproval.getContent());
        snapshot.put("reason", planApproval.getReason());
        snapshot.put("attachmentUrls", planApproval.getAttachmentUrls() == null
                ? null : new ArrayList<>(planApproval.getAttachmentUrls()));
        snapshot.put("customData", planApproval.getCustomData() != null
                ? new LinkedHashMap<>(planApproval.getCustomData()) : null);
        snapshot.put("remark", planApproval.getRemark());
        return snapshot;
    }

    private void createOperationLog(ProjectPlanApprovalDO planApproval, String actionType, String actionName,
            Long operatorUserId, Long operatorDeptId, String reason, String remark,
            Map<String, Object> beforeSnapshot, Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(planApproval.getId())
                .projectId(planApproval.getProjectId())
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .operatorDeptId(operatorDeptId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .remark(remark)
                .build());
    }

}
