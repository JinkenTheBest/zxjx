package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project configurable field definition mapper.
 */
@Mapper
public interface ProjectFieldDefMapper extends BaseMapperX<ProjectFieldDefDO> {

    default ProjectFieldDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectFieldDefDO::getId, id);
    }

    default PageResult<ProjectFieldDefDO> selectPage(ProjectFieldDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectFieldDefDO>()
                .eqIfPresent(ProjectFieldDefDO::getObjectCode, reqVO.getObjectCode())
                .likeIfPresent(ProjectFieldDefDO::getFieldCode, reqVO.getFieldCode())
                .likeIfPresent(ProjectFieldDefDO::getFieldName, reqVO.getFieldName())
                .eqIfPresent(ProjectFieldDefDO::getFieldType, reqVO.getFieldType())
                .eqIfPresent(ProjectFieldDefDO::getCoreFlag, reqVO.getCoreFlag())
                .eqIfPresent(ProjectFieldDefDO::getStatus, reqVO.getStatus())
                .orderByAsc(ProjectFieldDefDO::getSortNo)
                .orderByDesc(ProjectFieldDefDO::getId));
    }

    default ProjectFieldDefDO selectByObjectCodeAndFieldCode(String objectCode, String fieldCode) {
        return selectOne(ProjectFieldDefDO::getObjectCode, objectCode,
                ProjectFieldDefDO::getFieldCode, fieldCode);
    }

    default List<ProjectFieldDefDO> selectListByObjectCode(String objectCode) {
        return selectList(new LambdaQueryWrapperX<ProjectFieldDefDO>()
                .eq(ProjectFieldDefDO::getObjectCode, objectCode)
                .orderByAsc(ProjectFieldDefDO::getSortNo)
                .orderByDesc(ProjectFieldDefDO::getId));
    }

}
