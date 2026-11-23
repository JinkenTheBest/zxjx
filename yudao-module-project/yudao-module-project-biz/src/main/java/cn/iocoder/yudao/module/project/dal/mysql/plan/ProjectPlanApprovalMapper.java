package cn.iocoder.yudao.module.project.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.service.plan.dto.ProjectPlanApprovalPageDTO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project plan approval mapper.
 */
@Mapper
public interface ProjectPlanApprovalMapper extends BaseMapperX<ProjectPlanApprovalDO> {

    default PageResult<ProjectPlanApprovalDO> selectPage(ProjectPlanApprovalPageDTO pageDTO) {
        String planType = pageDTO.getPlanType();
        boolean outsourcing = "outsourcing".equals(planType) || "外协".equals(planType);
        return selectPage(pageDTO, new LambdaQueryWrapperX<ProjectPlanApprovalDO>()
                .likeIfPresent(ProjectPlanApprovalDO::getPlanNo, pageDTO.getPlanNo())
                .eqIfPresent(ProjectPlanApprovalDO::getProjectId, pageDTO.getProjectId())
                .eqIfPresent(ProjectPlanApprovalDO::getPlanType, outsourcing ? null : planType)
                .inIfPresent(ProjectPlanApprovalDO::getPlanType,
                        outsourcing ? new String[]{"outsourcing", "外协"} : new String[0])
                .eqIfPresent(ProjectPlanApprovalDO::getStatus, pageDTO.getStatus())
                .eqIfPresent(ProjectPlanApprovalDO::getApplicantUserId, pageDTO.getApplicantUserId())
                .eqIfPresent(ProjectPlanApprovalDO::getApplicantDeptId, pageDTO.getApplicantDeptId())
                .in(Boolean.TRUE.equals(pageDTO.getPurchaseOnly()), ProjectPlanApprovalDO::getPlanType, "purchase", "采购")
                .notIn(Boolean.FALSE.equals(pageDTO.getPurchaseOnly()), ProjectPlanApprovalDO::getPlanType, "purchase", "采购")
                .apply(Boolean.TRUE.equals(pageDTO.getExcludeFullyInbound()),
                        "EXISTS (SELECT 1 FROM project_plan_purchase_item s"
                        + " WHERE s.plan_approval_id = project_plan_approval.id AND s.tenant_id = project_plan_approval.tenant_id AND s.deleted = 0"
                        + " AND s.qty > COALESCE((SELECT SUM(i.qty) FROM project_purchase_inbound_item i"
                        + " JOIN project_purchase_inbound h ON h.id = i.inbound_id AND h.tenant_id = i.tenant_id"
                        + " WHERE i.plan_item_id = s.id AND i.tenant_id = s.tenant_id AND i.deleted = 0"
                        + " AND h.plan_approval_id = s.plan_approval_id AND h.deleted = 0 AND h.status = 'confirmed'"
                        + " AND (h.project_id = s.project_id OR (h.project_id IS NULL AND s.project_id IS NULL))), 0))")
                .orderByDesc(ProjectPlanApprovalDO::getId));
    }

    /** Explicit null only for a full draft edit; partial lifecycle updates keep their project. */
    default int updateDraft(ProjectPlanApprovalDO plan) {
        ProjectPlanApprovalDO entity = cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(
                plan, ProjectPlanApprovalDO.class);
        entity.setProjectId(null);
        boolean purchase = "purchase".equalsIgnoreCase(plan.getPlanType() == null ? null : plan.getPlanType().trim())
                || "采购".equals(plan.getPlanType() == null ? null : plan.getPlanType().trim());
        if (purchase) entity.setAmount(null);
        entity.setNetAmount(null);
        entity.setNetBudget(null);
        return update(entity, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ProjectPlanApprovalDO>()
                .eq(ProjectPlanApprovalDO::getId, plan.getId())
                .set(purchase, ProjectPlanApprovalDO::getAmount, null)
                .set(ProjectPlanApprovalDO::getNetAmount, plan.getNetAmount())
                .set(ProjectPlanApprovalDO::getNetBudget, plan.getNetBudget())
                .set(ProjectPlanApprovalDO::getProjectId, plan.getProjectId()));
    }

    default ProjectPlanApprovalDO selectByPlanNo(String planNo) {
        return selectOne(ProjectPlanApprovalDO::getPlanNo, planNo);
    }

    default ProjectPlanApprovalDO selectByProcessInstanceId(String processInstanceId) {
        return selectOne(ProjectPlanApprovalDO::getProcessInstanceId, processInstanceId);
    }

    default ProjectPlanApprovalDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectPlanApprovalDO::getId, id);
    }

    default ProjectPlanApprovalDO selectByProcessInstanceIdForUpdate(String processInstanceId) {
        return selectOneForUpdate(ProjectPlanApprovalDO::getProcessInstanceId, processInstanceId);
    }

}
