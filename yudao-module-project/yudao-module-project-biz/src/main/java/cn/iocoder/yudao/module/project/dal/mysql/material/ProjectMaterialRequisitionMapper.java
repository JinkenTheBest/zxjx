package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project material requisition mapper.
 */
@Mapper
public interface ProjectMaterialRequisitionMapper extends BaseMapperX<ProjectMaterialRequisitionDO> {

    /** 仅完整草稿编辑显式清空公司项目；审批等局部更新继续使用原非空字段策略。 */
    default int updateDraft(ProjectMaterialRequisitionDO requisition) {
        return update(requisition, new LambdaUpdateWrapper<ProjectMaterialRequisitionDO>()
                .eq(ProjectMaterialRequisitionDO::getId, requisition.getId())
                .set(requisition.getProjectId() == null, ProjectMaterialRequisitionDO::getProjectId, null));
    }

    default PageResult<ProjectMaterialRequisitionDO> selectPage(ProjectMaterialRequisitionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .likeIfPresent(ProjectMaterialRequisitionDO::getRequisitionNo, reqVO.getRequisitionNo())
                .eqIfPresent(ProjectMaterialRequisitionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectMaterialRequisitionDO::getApplicantUserId, reqVO.getApplicantUserId())
                .eqIfPresent(ProjectMaterialRequisitionDO::getApplicantDeptId, reqVO.getApplicantDeptId())
                .eqIfPresent(ProjectMaterialRequisitionDO::getApprovalStatus, reqVO.getApprovalStatus())
                .eqIfPresent(ProjectMaterialRequisitionDO::getAiRiskLevel, reqVO.getAiRiskLevel())
                .orderByDesc(ProjectMaterialRequisitionDO::getId));
    }

    default ProjectMaterialRequisitionDO selectByRequisitionNo(String requisitionNo) {
        return selectOne(ProjectMaterialRequisitionDO::getRequisitionNo, requisitionNo);
    }

    default ProjectMaterialRequisitionDO selectByProcessInstanceId(String processInstanceId) {
        return selectOne(ProjectMaterialRequisitionDO::getProcessInstanceId, processInstanceId);
    }

    default ProjectMaterialRequisitionDO selectByProcessInstanceIdForUpdate(String processInstanceId) {
        return selectOneForUpdate(ProjectMaterialRequisitionDO::getProcessInstanceId, processInstanceId);
    }

    default ProjectMaterialRequisitionDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectMaterialRequisitionDO::getId, id);
    }

    default ProjectMaterialRequisitionDO selectByIdAndApplicantUserId(Long id, Long applicantUserId) {
        return selectOne(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .eq(ProjectMaterialRequisitionDO::getId, id)
                .eq(ProjectMaterialRequisitionDO::getApplicantUserId, applicantUserId));
    }

    default ProjectMaterialRequisitionDO selectByIdAndApplicantUserIdForUpdate(Long id, Long applicantUserId) {
        return selectOneForUpdate(ProjectMaterialRequisitionDO::getId, id,
                ProjectMaterialRequisitionDO::getApplicantUserId, applicantUserId);
    }

    default List<ProjectMaterialRequisitionDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .eq(ProjectMaterialRequisitionDO::getProjectId, projectId)
                .orderByDesc(ProjectMaterialRequisitionDO::getId));
    }

    default List<ProjectMaterialRequisitionDO> selectListForDashboardMaterial(String approvalStatus) {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .eq(ProjectMaterialRequisitionDO::getApprovalStatus, approvalStatus)
                .orderByAsc(ProjectMaterialRequisitionDO::getProjectId)
                .orderByAsc(ProjectMaterialRequisitionDO::getId));
    }

    default List<ProjectMaterialRequisitionDO> selectVersionChain(Long rootApplyId) {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .and(wrapper -> wrapper.eq(ProjectMaterialRequisitionDO::getId, rootApplyId)
                        .or()
                        .eq(ProjectMaterialRequisitionDO::getRootApplyId, rootApplyId))
                .orderByDesc(ProjectMaterialRequisitionDO::getVersionNo)
                .orderByDesc(ProjectMaterialRequisitionDO::getId));
    }

}
