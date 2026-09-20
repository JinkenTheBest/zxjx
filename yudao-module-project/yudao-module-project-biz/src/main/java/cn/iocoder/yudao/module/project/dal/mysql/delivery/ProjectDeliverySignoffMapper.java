package cn.iocoder.yudao.module.project.dal.mysql.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project delivery signoff mapper.
 */
@Mapper
public interface ProjectDeliverySignoffMapper extends BaseMapperX<ProjectDeliverySignoffDO> {

    default PageResult<ProjectDeliverySignoffDO> selectPage(ProjectDeliverySignoffPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectDeliverySignoffDO>()
                .likeIfPresent(ProjectDeliverySignoffDO::getSignoffNo, reqVO.getSignoffNo())
                .eqIfPresent(ProjectDeliverySignoffDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectDeliverySignoffDO::getOutboundId, reqVO.getOutboundId())
                .eqIfPresent(ProjectDeliverySignoffDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectDeliverySignoffDO::getId));
    }

    default ProjectDeliverySignoffDO selectBySignoffNo(String signoffNo) {
        return selectOne(ProjectDeliverySignoffDO::getSignoffNo, signoffNo);
    }

    default ProjectDeliverySignoffDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectDeliverySignoffDO::getId, id);
    }

    default ProjectDeliverySignoffDO selectSignedByOutboundId(Long outboundId) {
        return selectOne(new LambdaQueryWrapperX<ProjectDeliverySignoffDO>()
                .eq(ProjectDeliverySignoffDO::getOutboundId, outboundId)
                .eq(ProjectDeliverySignoffDO::getStatus, ProjectDeliverySignoffStatusEnum.SIGNED.getStatus()));
    }

    default List<ProjectDeliverySignoffDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectDeliverySignoffDO>()
                .eq(ProjectDeliverySignoffDO::getProjectId, projectId)
                .orderByAsc(ProjectDeliverySignoffDO::getSignoffDate)
                .orderByAsc(ProjectDeliverySignoffDO::getId)
                .last("LIMIT 10001"));
    }

}
