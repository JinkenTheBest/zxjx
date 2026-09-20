package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project form group definition mapper.
 */
@Mapper
public interface ProjectFormGroupDefMapper extends BaseMapperX<ProjectFormGroupDefDO> {

    default ProjectFormGroupDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectFormGroupDefDO::getId, id);
    }

    default PageResult<ProjectFormGroupDefDO> selectPage(ProjectFormGroupDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectFormGroupDefDO>()
                .eqIfPresent(ProjectFormGroupDefDO::getFormId, reqVO.getFormId())
                .likeIfPresent(ProjectFormGroupDefDO::getGroupCode, reqVO.getGroupCode())
                .likeIfPresent(ProjectFormGroupDefDO::getGroupName, reqVO.getGroupName())
                .eqIfPresent(ProjectFormGroupDefDO::getCollapsible, reqVO.getCollapsible())
                .eqIfPresent(ProjectFormGroupDefDO::getDefaultExpand, reqVO.getDefaultExpand())
                .orderByAsc(ProjectFormGroupDefDO::getSortNo)
                .orderByDesc(ProjectFormGroupDefDO::getId));
    }

    default List<ProjectFormGroupDefDO> selectListByFormId(Long formId) {
        return selectList(new LambdaQueryWrapperX<ProjectFormGroupDefDO>()
                .eq(ProjectFormGroupDefDO::getFormId, formId)
                .orderByAsc(ProjectFormGroupDefDO::getSortNo)
                .orderByDesc(ProjectFormGroupDefDO::getId));
    }

}
