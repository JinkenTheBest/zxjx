package cn.iocoder.yudao.module.project.dal.mysql.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProjectAcceptanceApplicationMapper extends BaseMapperX<ProjectAcceptanceApplicationDO> {

    default ProjectAcceptanceApplicationDO selectByRequestId(Long applicantUserId, String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                .eq(ProjectAcceptanceApplicationDO::getApplicantUserId, applicantUserId)
                .eq(ProjectAcceptanceApplicationDO::getRequestId, requestId));
    }

    default ProjectAcceptanceApplicationDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectAcceptanceApplicationDO::getId, id);
    }

    default PageResult<ProjectAcceptanceApplicationDO> selectPage(ProjectAcceptanceApplicationPageReqVO reqVO) {
        return selectPage(reqVO, (Long) null);
    }

    default PageResult<ProjectAcceptanceApplicationDO> selectPage(ProjectAcceptanceApplicationPageReqVO reqVO,
                                                                Long applicantUserId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                .eqIfPresent(ProjectAcceptanceApplicationDO::getApplicantUserId, applicantUserId)
                .likeIfPresent(ProjectAcceptanceApplicationDO::getAcceptanceNo, reqVO.getAcceptanceNo())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getResult, reqVO.getResult())
                .orderByDesc(ProjectAcceptanceApplicationDO::getApplyTime)
                .orderByDesc(ProjectAcceptanceApplicationDO::getId));
    }

}
