package cn.iocoder.yudao.module.project.service.operationlog;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warranty.ProjectWarrantyMapper;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@Validated
public class ProjectOperationLogServiceImpl implements ProjectOperationLogService {

    private static final Set<String> READABLE_OBJECT_CODES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "project_product_outbound", "project_delivery_signoff", "project_cost_apply",
            "project_material_requisition", "project_plan_approval", "project_work_report",
            "project_warranty")));

    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectWarrantyMapper projectWarrantyMapper;

    @Override
    public Long createOperationLog(ProjectOperationLogCreateReqDTO createReqDTO) {
        if (createReqDTO.getOperatorUserId() == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
        if (createReqDTO.getBeforeSnapshot() == null) {
            throw new IllegalArgumentException("beforeSnapshot cannot be null");
        }
        if (createReqDTO.getAfterSnapshot() == null) {
            throw new IllegalArgumentException("afterSnapshot cannot be null");
        }
        ProjectOperationLogDO log = BeanUtils.toBean(createReqDTO, ProjectOperationLogDO.class);
        log.setTenantId(TenantContextHolder.getRequiredTenantId());
        log.setOperateTime(LocalDateTime.now());
        int insertedRows = projectOperationLogMapper.insert(log);
        if (insertedRows != 1) {
            throw new IllegalStateException("Failed to create project operation log: expected 1 inserted row, but got "
                    + insertedRows);
        }
        return log.getId();
    }

    @Override
    public PageResult<ProjectOperationLogDO> getOperationLogPage(ProjectOperationLogPageReqVO pageReqVO) {
        if (pageReqVO == null
                || pageReqVO.getBizId() == null || pageReqVO.getBizId() <= 0
                || StrUtil.isBlank(pageReqVO.getObjectCode())) {
            throw invalidParamException("projectId、objectCode 和 bizId 不能为空");
        }
        String objectCode = StrUtil.trim(pageReqVO.getObjectCode());
        if (!READABLE_OBJECT_CODES.contains(objectCode)) {
            throw invalidParamException("不支持的操作日志对象: " + objectCode);
        }
        if (pageReqVO.getProjectId() == null && "project_material_requisition".equals(objectCode)) {
            // 公司日志沿原领料单的租户、部门及本人范围授权，不能以日志操作人替代原单权限。
            ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectById(pageReqVO.getBizId());
            if (requisition == null || Boolean.TRUE.equals(requisition.getDeleted())) {
                throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
            }
            if (requisition.getProjectId() != null) {
                throw invalidParamException("项目不能为空");
            }
            // 原单授权后仅跳过日志的项目范围规则；保留租户和公司原单精确条件。
            return DataPermissionUtils.executeIgnore(() -> projectOperationLogMapper.selectCompanyRequisitionPage(
                    requisition.getId(), pageReqVO));
        }
        if (pageReqVO.getProjectId() == null && "project_plan_approval".equals(objectCode)) {
            // Use the same tenant and applicant data scope as the plan detail endpoint.
            ProjectPlanApprovalDO plan = projectPlanApprovalMapper.selectById(pageReqVO.getBizId());
            if (plan == null || Boolean.TRUE.equals(plan.getDeleted())) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            if (plan.getProjectId() != null
                    || !("purchase".equals(plan.getPlanType()) || "采购".equals(plan.getPlanType()))) {
                throw invalidParamException("项目不能为空");
            }
            // The project-owned log rule cannot represent a multi-project plan. The plan
            // has already been authorized; retain tenant scope and exact business identity.
            return DataPermissionUtils.executeIgnore(() -> projectOperationLogMapper.selectPlanPage(
                    plan.getId(), pageReqVO));
        }
        if (pageReqVO.getProjectId() == null || pageReqVO.getProjectId() <= 0) {
            throw invalidParamException("项目不能为空");
        }
        ProjectBaseDO project = projectBaseMapper.selectById(pageReqVO.getProjectId());
        if (project == null || Boolean.TRUE.equals(project.getDeleted())) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (!pageReqVO.getProjectId().equals(resolveBusinessProjectId(objectCode, pageReqVO.getBizId()))) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        pageReqVO.setObjectCode(objectCode);
        return projectOperationLogMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<ProjectOperationLogDO> getProjectOperationLogPage(Long projectId, PageParam pageParam) {
        validateVisibleProject(projectId);
        return projectOperationLogMapper.selectProjectPage(projectId, pageParam);
    }

    @Override
    public PageResult<ProjectOperationLogDO> getContractOperationLogPage(Long contractId, PageParam pageParam) {
        ProjectContractDO contract = projectContractMapper.selectById(contractId);
        if (contract == null || Boolean.TRUE.equals(contract.getDeleted()) || !isContractVisible(contractId)) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return DataPermissionUtils.executeIgnore(
                () -> projectOperationLogMapper.selectContractPage(contractId, pageParam));
    }

    private void validateVisibleProject(Long projectId) {
        if (projectId == null || projectId <= 0) {
            throw invalidParamException("projectId不能为空");
        }
        ProjectBaseDO project = projectBaseMapper.selectById(projectId);
        if (project == null || Boolean.TRUE.equals(project.getDeleted())) {
            throw exception(PROJECT_NOT_EXISTS);
        }
    }

    private boolean isContractVisible(Long contractId) {
        java.util.List<ProjectBaseDO> visibleProjects = projectBaseMapper.selectListByContractIds(
                Collections.singleton(contractId));
        java.util.List<ProjectBaseDO> tenantProjects = DataPermissionUtils.executeIgnore(
                () -> projectBaseMapper.selectListByContractIds(Collections.singleton(contractId)));
        if (tenantProjects == null || tenantProjects.isEmpty()) {
            return true;
        }
        if (visibleProjects == null || visibleProjects.size() != tenantProjects.size()) {
            return false;
        }
        Set<Long> visibleIds = new HashSet<>();
        for (ProjectBaseDO project : visibleProjects) {
            if (project != null && project.getId() != null) {
                visibleIds.add(project.getId());
            }
        }
        for (ProjectBaseDO project : tenantProjects) {
            if (project == null || project.getId() == null || !visibleIds.contains(project.getId())) {
                return false;
            }
        }
        return true;
    }

    private Long resolveBusinessProjectId(String objectCode, Long bizId) {
        switch (objectCode) {
            case "project_product_outbound":
                ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectById(bizId);
                return outbound == null || Boolean.TRUE.equals(outbound.getDeleted()) ? null : outbound.getProjectId();
            case "project_delivery_signoff":
                ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectById(bizId);
                return signoff == null || Boolean.TRUE.equals(signoff.getDeleted()) ? null : signoff.getProjectId();
            case "project_cost_apply":
                ProjectCostApplyDO costApply = projectCostApplyMapper.selectById(bizId);
                return costApply == null || Boolean.TRUE.equals(costApply.getDeleted()) ? null : costApply.getProjectId();
            case "project_material_requisition":
                ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectById(bizId);
                return requisition == null || Boolean.TRUE.equals(requisition.getDeleted()) ? null : requisition.getProjectId();
            case "project_plan_approval":
                ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectById(bizId);
                return planApproval == null || Boolean.TRUE.equals(planApproval.getDeleted()) ? null : planApproval.getProjectId();
            case "project_work_report":
                ProjectWorkReportDO workReport = projectWorkReportMapper.selectById(bizId);
                return workReport == null || Boolean.TRUE.equals(workReport.getDeleted()) ? null : workReport.getProjectId();
            case "project_warranty":
                ProjectWarrantyDO warranty = projectWarrantyMapper.selectById(bizId);
                return warranty == null || Boolean.TRUE.equals(warranty.getDeleted()) ? null : warranty.getProjectId();
            default:
                throw invalidParamException("不支持的操作日志对象: " + objectCode);
        }
    }

}
