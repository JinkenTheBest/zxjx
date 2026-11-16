package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseStatusTransitionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.ai.ProjectOpenedEvent;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_CONTRACT_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_DATE_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_DELETE_REFERENCES_EXIST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_TYPE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_TRANSITION_INVALID;

@Service
@Slf4j
@Validated
public class ProjectBaseServiceImpl implements ProjectBaseService {

    private static final String OBJECT_CODE = "project_base";
    private static final int MAX_REASON_REMARK_LENGTH = 500;

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectCustomerAssociationService customerAssociationService;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectReferenceGuardService projectReferenceGuardService;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectLifecycleService projectLifecycleService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProject(ProjectBaseSaveReqVO createReqVO) {
        validateProductQuantity(createReqVO.getProductQty());
        validateProjectType(createReqVO.getProjectType(), true);
        validateContractAmount(createReqVO.getContractAmount());
        validateProjectDateOrder(createReqVO.getStartDate(), createReqVO.getPlanFinishDate());
        customerAssociationService.requireCustomer(createReqVO.getCustomerId());
        fillProjectCode(createReqVO);
        validateProjectCodeUnique(null, createReqVO.getProjectCode());
        ProjectBaseDO project = BeanUtils.toBean(createReqVO, ProjectBaseDO.class);
        project.setStatus(ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())
                ? ProjectMainStatusEnum.PRODUCING.getStatus() : ProjectMainStatusEnum.OPENED.getStatus());
        project.setReceivedAmount(BigDecimal.ZERO);
        project.setTotalCostAmount(BigDecimal.ZERO);
        ProjectProfitCalculator.refresh(project);
        project.setProgressPercent(BigDecimal.ZERO);
        int insertedRows = projectBaseMapper.insert(project);
        if (insertedRows != 1) {
            throw new IllegalStateException("Failed to create project " + project.getProjectCode()
                    + ": expected 1 inserted row, actual rows=" + insertedRows);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, project.getId(), createReqVO.getCustomData());
        if (ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())) {
            try {
                projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                        .objectCode(ProjectBizTypeConstants.PROJECT).bizId(project.getId()).projectId(project.getId())
                        .actionType("repair_project_start").actionName("维修项目创建并开始")
                        .operatorUserId(getLoginUserId())
                        .operatorDeptId(getLoginUserDeptId())
                        .beforeSnapshot(Collections.singletonMap("projectExists", false))
                        .afterSnapshot(snapshot(project)).build());
            } catch (RuntimeException ex) {
                log.error("维修项目创建失败：开始阶段操作日志写入失败，项目编号={}", project.getId(), ex);
                throw exception0(
                        PROJECT_STATUS_PRECONDITION_FAILED.getCode(), "维修项目创建失败：开始阶段操作日志写入失败");
            }
            log.info("维修项目创建并开始：项目编号={}", project.getId());
        }
        return project.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProject(ProjectBaseSaveReqVO updateReqVO) {
        validateProductQuantity(updateReqVO.getProductQty());
        validateProjectType(updateReqVO.getProjectType(), false);
        validateContractAmount(updateReqVO.getContractAmount());
        ProjectBaseDO dbProject = validateProjectExistsForUpdate(updateReqVO.getId());
        // 日期未传时沿用库中值，只校验本次实际修改的日期组合。
        LocalDate startDate = updateReqVO.getStartDate() != null ? updateReqVO.getStartDate() : dbProject.getStartDate();
        LocalDate planFinishDate = updateReqVO.getPlanFinishDate() != null
                ? updateReqVO.getPlanFinishDate() : dbProject.getPlanFinishDate();
        if (!Objects.equals(startDate, dbProject.getStartDate())
                || !Objects.equals(planFinishDate, dbProject.getPlanFinishDate())) {
            validateProjectDateOrder(startDate, planFinishDate);
        }
        ProjectCustomerDO customer = customerAssociationService.requireCustomer(updateReqVO.getCustomerId());
        if (updateReqVO.getProductQty().compareTo(dbProject.getProductQty()) != 0) {
            if (!projectProcessTaskMapper.selectGeneratedProjectIds(Collections.singletonList(dbProject.getId())).isEmpty()) {
                log.warn("项目数量修改失败：项目已生成工序，项目编号={}", dbProject.getId());
                throw exception(PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN).setMessage("项目数量修改失败：已生成工序，产品数量不可修改");
            }
            boolean acceptanceExists = projectAcceptanceRecordMapper.existsByProjectId(updateReqVO.getId());
            boolean inboundExists = projectProductInboundMapper.existsByProjectId(updateReqVO.getId());
            if (acceptanceExists || inboundExists) {
                throw exception(PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN);
            }
        }
        if (StrUtil.isBlank(updateReqVO.getProjectCode())) {
            updateReqVO.setProjectCode(dbProject.getProjectCode());
        }
        validateProjectCodeUnique(updateReqVO.getId(), updateReqVO.getProjectCode());
        ProjectBaseDO updateObj = BeanUtils.toBean(updateReqVO, ProjectBaseDO.class);
        updateObj.setStatus(dbProject.getStatus());
        if (updateReqVO.getProjectType() == null) {
            updateObj.setProjectType(dbProject.getProjectType());
        }
        updateObj.setReceivedAmount(dbProject.getReceivedAmount());
        updateObj.setTotalCostAmount(dbProject.getTotalCostAmount());
        if (updateObj.getContractAmount() == null) {
            updateObj.setContractAmount(dbProject.getContractAmount());
        }
        ProjectProfitCalculator.refresh(updateObj);
        updateObj.setProgressPercent(dbProject.getProgressPercent());
        // 仅项目表单明确清空该日期时写入NULL，避免全局ALWAYS策略影响其它局部更新。
        int updatedRows = updateObj.getReturnToFactoryDate() == null && dbProject.getReturnToFactoryDate() != null
                ? projectBaseMapper.update(updateObj, new UpdateWrapper<ProjectBaseDO>()
                        .eq("id", updateObj.getId()).set("return_to_factory_date", null))
                : projectBaseMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw new IllegalStateException("Failed to update project " + updateReqVO.getId()
                    + ": expected 1 updated row, actual rows=" + updatedRows);
        }
        customerAssociationService.recordChange(dbProject.getId(), dbProject.getCustomerId(), customer);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transitionProject(Long operatorUserId, Long operatorDeptId, ProjectBaseStatusTransitionReqVO reqVO) {
        validateOperatorUserId(operatorUserId);
        String reason = normalizeTransitionText(reqVO.getReason());
        String remark = normalizeTransitionText(reqVO.getRemark());
        validateTransitionReasonAndRemark(reqVO.getTargetStatus(), reason, remark);
        validateManualTransitionTarget(reqVO.getTargetStatus());
        projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(reqVO.getId())
                .targetStatus(reqVO.getTargetStatus())
                .actionType(reqVO.getActionType())
                .actionName(reqVO.getActionName())
                .reason(reason)
                .operatorUserId(operatorUserId)
                .operatorDeptId(operatorDeptId)
                .remark(remark)
                .build());
        if (ProjectMainStatusEnum.OPENED.getStatus().equals(reqVO.getTargetStatus())) {
            applicationEventPublisher.publishEvent(new ProjectOpenedEvent(reqVO.getId()));
        }
    }

    private void validateTransitionReasonAndRemark(String targetStatus, String reason, String remark) {
        if (isTerminalReasonRequired(targetStatus) && StrUtil.isBlank(reason)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        if (isOverMaxLength(reason) || isOverMaxLength(remark)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private String normalizeTransitionText(String value) {
        return value == null ? null : value.trim();
    }

    private boolean isTerminalReasonRequired(String targetStatus) {
        return ProjectMainStatusEnum.CANCELLED.getStatus().equals(targetStatus)
                || ProjectMainStatusEnum.VOIDED.getStatus().equals(targetStatus);
    }

    private boolean isOverMaxLength(String value) {
        return value != null
                && value.codePointCount(0, value.length()) > MAX_REASON_REMARK_LENGTH;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateManualTransitionTarget(String targetStatus) {
        if (StrUtil.equalsAny(targetStatus, ProjectMainStatusEnum.PENDING_DISPATCH.getStatus(),
                ProjectMainStatusEnum.DISPATCHED.getStatus(), ProjectMainStatusEnum.PRODUCING.getStatus(),
                ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), ProjectMainStatusEnum.REWORKING.getStatus(),
                ProjectMainStatusEnum.PENDING_INBOUND.getStatus(), ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus(),
                ProjectMainStatusEnum.PENDING_OUTBOUND.getStatus(), ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus(),
                ProjectMainStatusEnum.DELIVERED.getStatus(), ProjectMainStatusEnum.WARRANTY.getStatus())) {
            throw exception(PROJECT_STATUS_TRANSITION_INVALID);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProject(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectExistsForUpdate(id);
        if (projectReferenceGuardService.hasBlockingReference(id)) {
            throw exception(PROJECT_DELETE_REFERENCES_EXIST);
        }
        if (projectBaseMapper.deleteById(id) != 1) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        projectCustomIndexService.deleteIndex(OBJECT_CODE, id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(ProjectBizTypeConstants.PROJECT)
                .bizId(id)
                .projectId(id)
                .actionType("project_delete")
                .actionName("删除项目")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(snapshot(project))
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    private static Map<String, Object> snapshot(ProjectBaseDO project) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", project.getId());
        snapshot.put("projectCode", project.getProjectCode());
        snapshot.put("projectName", project.getProjectName());
        snapshot.put("customerName", project.getCustomerName());
        snapshot.put("contactNo", project.getContactNo());
        snapshot.put("orderDate", project.getOrderDate());
        snapshot.put("productName", project.getProductName());
        snapshot.put("specModel", project.getSpecModel());
        snapshot.put("productQty", project.getProductQty());
        snapshot.put("productUnit", project.getProductUnit());
        snapshot.put("parentProjectId", project.getParentProjectId());
        snapshot.put("sourceProjectId", project.getSourceProjectId());
        snapshot.put("contractId", project.getContractId());
        snapshot.put("ownerUserId", project.getOwnerUserId());
        snapshot.put("ownerDeptId", project.getOwnerDeptId());
        snapshot.put("status", project.getStatus());
        snapshot.put("acceptanceStatus", project.getAcceptanceStatus());
        snapshot.put("contractAmount", project.getContractAmount());
        snapshot.put("receivedAmount", project.getReceivedAmount());
        snapshot.put("totalCostAmount", project.getTotalCostAmount());
        snapshot.put("profitAmount", project.getProfitAmount());
        snapshot.put("profitRate", project.getProfitRate());
        snapshot.put("progressPercent", project.getProgressPercent());
        snapshot.put("startDate", project.getStartDate());
        snapshot.put("returnToFactoryDate", project.getReturnToFactoryDate());
        snapshot.put("planFinishDate", project.getPlanFinishDate());
        snapshot.put("finishDate", project.getFinishDate());
        snapshot.put("warrantyStartDate", project.getWarrantyStartDate());
        snapshot.put("warrantyEndDate", project.getWarrantyEndDate());
        snapshot.put("customData", project.getCustomData());
        snapshot.put("remark", project.getRemark());
        return snapshot;
    }

    private void fillProjectCode(ProjectBaseSaveReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getProjectCode())) {
            reqVO.setProjectCode(UUID.randomUUID().toString());
        }
    }

    private ProjectBaseDO validateProjectExists(Long id) {
        ProjectBaseDO project = projectBaseMapper.selectById(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private ProjectBaseDO validateProjectExistsForUpdate(Long id) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateProductQuantity(BigDecimal productQty) {
        if (productQty == null || productQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_PRODUCT_QUANTITY_INVALID);
        }
    }

    private void validateProjectType(String projectType, boolean required) {
        if ((required && StrUtil.isBlank(projectType))
                || (StrUtil.isNotBlank(projectType) && !ProjectTypeEnum.isValid(projectType))) {
            throw exception(PROJECT_TYPE_INVALID);
        }
    }

    private void validateContractAmount(BigDecimal contractAmount) {
        if (contractAmount == null) {
            return;
        }
        BigDecimal normalized = contractAmount.stripTrailingZeros();
        int integerDigits = normalized.precision() - normalized.scale();
        if (contractAmount.signum() < 0
                || contractAmount.scale() > 2
                || integerDigits > 16) {
            throw exception(PROJECT_CONTRACT_AMOUNT_INVALID);
        }
    }

    private void validateProjectDateOrder(LocalDate startDate, LocalDate planFinishDate) {
        if (startDate != null && planFinishDate != null && planFinishDate.isBefore(startDate)) {
            throw exception(PROJECT_DATE_ORDER_INVALID);
        }
    }

    private void validateProjectCodeUnique(Long id, String projectCode) {
        ProjectBaseDO project = projectBaseMapper.selectByProjectCode(projectCode);
        if (project == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(project.getId(), id)) {
            throw exception(PROJECT_CODE_DUPLICATE);
        }
    }

    @Override
    public ProjectBaseDO getProject(Long id) {
        ProjectBaseDO project = projectBaseMapper.selectById(id);
        ProjectProfitCalculator.refresh(project);
        return project;
    }

    @Override
    public ProjectBaseDO validateProject(Long id) {
        ProjectBaseDO project = projectBaseMapper.selectById(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        ProjectProfitCalculator.refresh(project);
        return project;
    }

    @Override
    public PageResult<ProjectBaseDO> getProjectPage(ProjectBasePageReqVO pageReqVO) {
        PageResult<ProjectBaseDO> page = projectBaseMapper.selectPage(pageReqVO);
        page.getList().forEach(ProjectProfitCalculator::refresh);
        return page;
    }

}
