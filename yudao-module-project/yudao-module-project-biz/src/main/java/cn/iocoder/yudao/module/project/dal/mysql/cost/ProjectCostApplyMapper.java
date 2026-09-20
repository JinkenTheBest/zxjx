package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project cost application mapper.
 */
@Mapper
public interface ProjectCostApplyMapper extends BaseMapperX<ProjectCostApplyDO> {

    default PageResult<ProjectCostApplyDO> selectPage(ProjectCostApplyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectCostApplyDO>()
                .likeIfPresent(ProjectCostApplyDO::getApplyNo, reqVO.getApplyNo())
                .eqIfPresent(ProjectCostApplyDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectCostApplyDO::getApplicantUserId, reqVO.getApplicantUserId())
                .eqIfPresent(ProjectCostApplyDO::getApplicantDeptId, reqVO.getApplicantDeptId())
                .eqIfPresent(ProjectCostApplyDO::getCostType, reqVO.getCostType())
                .eqIfPresent(ProjectCostApplyDO::getApprovalStatus, reqVO.getApprovalStatus())
                .eqIfPresent(ProjectCostApplyDO::getAiRiskLevel, reqVO.getAiRiskLevel())
                .orderByDesc(ProjectCostApplyDO::getId));
    }

    default ProjectCostApplyDO selectByApplyNo(String applyNo) {
        return selectOne(ProjectCostApplyDO::getApplyNo, applyNo);
    }

    default ProjectCostApplyDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectCostApplyDO::getId, id);
    }

    default ProjectCostApplyDO selectByProcessInstanceId(String processInstanceId) {
        return selectOne(ProjectCostApplyDO::getProcessInstanceId, processInstanceId);
    }

    default ProjectCostApplyDO selectByProcessInstanceIdForUpdate(String processInstanceId) {
        return selectOneForUpdate(ProjectCostApplyDO::getProcessInstanceId, processInstanceId);
    }

    default ProjectCostApplyDO selectByIdAndApplicantUserId(Long id, Long applicantUserId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostApplyDO>()
                .eq(ProjectCostApplyDO::getId, id)
                .eq(ProjectCostApplyDO::getApplicantUserId, applicantUserId));
    }

    default ProjectCostApplyDO selectByIdAndApplicantUserIdForUpdate(Long id, Long applicantUserId) {
        return selectOneForUpdate(ProjectCostApplyDO::getId, id,
                ProjectCostApplyDO::getApplicantUserId, applicantUserId);
    }

    default List<ProjectCostApplyDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectCostApplyDO>()
                .eq(ProjectCostApplyDO::getProjectId, projectId)
                .orderByDesc(ProjectCostApplyDO::getId));
    }

    default List<ProjectCostApplyDO> selectListForDashboardExpense(String approvalStatus) {
        return selectList(new LambdaQueryWrapperX<ProjectCostApplyDO>()
                .eq(ProjectCostApplyDO::getApprovalStatus, approvalStatus)
                .orderByAsc(ProjectCostApplyDO::getProjectId)
                .orderByAsc(ProjectCostApplyDO::getId));
    }

    default List<ProjectCostApplyDO> selectVersionChain(Long rootApplyId) {
        return selectList(new LambdaQueryWrapperX<ProjectCostApplyDO>()
                .and(wrapper -> wrapper.eq(ProjectCostApplyDO::getId, rootApplyId)
                        .or()
                        .eq(ProjectCostApplyDO::getRootApplyId, rootApplyId))
                .orderByDesc(ProjectCostApplyDO::getVersionNo)
                .orderByDesc(ProjectCostApplyDO::getId));
    }

}
