package cn.iocoder.yudao.module.project.dal.mysql.dispatch;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project dispatch history mapper.
 */
@Mapper
public interface ProjectDispatchHistoryMapper extends BaseMapperX<ProjectDispatchHistoryDO> {

    default ProjectDispatchHistoryDO selectLatestOwnerChangeByProcessTaskId(Long processTaskId) {
        return selectOne(new LambdaQueryWrapperX<ProjectDispatchHistoryDO>()
                .eq(ProjectDispatchHistoryDO::getProcessTaskId, processTaskId)
                .in(ProjectDispatchHistoryDO::getActionType,
                        ProjectDispatchActionEnum.DISPATCH.getAction(),
                        ProjectDispatchActionEnum.REASSIGN.getAction(),
                        ProjectDispatchActionEnum.WITHDRAW.getAction())
                .orderByDesc(ProjectDispatchHistoryDO::getOperateTime)
                .orderByDesc(ProjectDispatchHistoryDO::getId)
                .last("LIMIT 1"));
    }

    default PageResult<ProjectDispatchHistoryDO> selectPage(ProjectDispatchHistoryPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectDispatchHistoryDO>()
                .eqIfPresent(ProjectDispatchHistoryDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectDispatchHistoryDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectDispatchHistoryDO::getActionType, reqVO.getActionType())
                .orderByDesc(ProjectDispatchHistoryDO::getOperateTime)
                .orderByDesc(ProjectDispatchHistoryDO::getId));
    }

}
