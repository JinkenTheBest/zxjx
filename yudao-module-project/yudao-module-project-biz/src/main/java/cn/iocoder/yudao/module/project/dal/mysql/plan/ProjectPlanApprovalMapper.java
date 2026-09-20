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
                .orderByDesc(ProjectPlanApprovalDO::getId));
    }

    /** Explicit null only for a full draft edit; partial lifecycle updates keep their project. */
    default int updateDraft(ProjectPlanApprovalDO plan) {
        ProjectPlanApprovalDO entity = cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(
                plan, ProjectPlanApprovalDO.class);
        entity.setProjectId(null);
        return update(entity, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ProjectPlanApprovalDO>()
                .eq(ProjectPlanApprovalDO::getId, plan.getId())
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
