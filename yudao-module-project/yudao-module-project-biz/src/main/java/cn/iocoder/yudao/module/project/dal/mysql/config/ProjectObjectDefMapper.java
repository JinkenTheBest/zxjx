package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project business object definition mapper.
 */
@Mapper
public interface ProjectObjectDefMapper extends BaseMapperX<ProjectObjectDefDO> {

    default ProjectObjectDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectObjectDefDO::getId, id);
    }

    default PageResult<ProjectObjectDefDO> selectPage(ProjectObjectDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectObjectDefDO>()
                .likeIfPresent(ProjectObjectDefDO::getObjectCode, reqVO.getObjectCode())
                .likeIfPresent(ProjectObjectDefDO::getObjectName, reqVO.getObjectName())
                .likeIfPresent(ProjectObjectDefDO::getTableName, reqVO.getTableName())
                .eqIfPresent(ProjectObjectDefDO::getObjectType, reqVO.getObjectType())
                .eqIfPresent(ProjectObjectDefDO::getEnableProcess, reqVO.getEnableProcess())
                .eqIfPresent(ProjectObjectDefDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectObjectDefDO::getId));
    }

    default ProjectObjectDefDO selectByObjectCode(String objectCode) {
        return selectOne(ProjectObjectDefDO::getObjectCode, objectCode);
    }

}
