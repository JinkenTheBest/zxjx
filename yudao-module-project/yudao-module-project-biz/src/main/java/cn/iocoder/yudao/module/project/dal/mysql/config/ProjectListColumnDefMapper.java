package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project list column definition mapper.
 */
@Mapper
public interface ProjectListColumnDefMapper extends BaseMapperX<ProjectListColumnDefDO> {

    default ProjectListColumnDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectListColumnDefDO::getId, id);
    }

    default PageResult<ProjectListColumnDefDO> selectPage(ProjectListColumnDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectListColumnDefDO>()
                .eqIfPresent(ProjectListColumnDefDO::getViewId, reqVO.getViewId())
                .likeIfPresent(ProjectListColumnDefDO::getFieldCode, reqVO.getFieldCode())
                .likeIfPresent(ProjectListColumnDefDO::getTitle, reqVO.getTitle())
                .eqIfPresent(ProjectListColumnDefDO::getFixed, reqVO.getFixed())
                .eqIfPresent(ProjectListColumnDefDO::getAlign, reqVO.getAlign())
                .eqIfPresent(ProjectListColumnDefDO::getVisible, reqVO.getVisible())
                .eqIfPresent(ProjectListColumnDefDO::getSortable, reqVO.getSortable())
                .eqIfPresent(ProjectListColumnDefDO::getSummary, reqVO.getSummary())
                .orderByAsc(ProjectListColumnDefDO::getSortNo)
                .orderByDesc(ProjectListColumnDefDO::getId));
    }

    default List<ProjectListColumnDefDO> selectListByViewId(Long viewId) {
        return selectList(new LambdaQueryWrapperX<ProjectListColumnDefDO>()
                .eq(ProjectListColumnDefDO::getViewId, viewId)
                .orderByAsc(ProjectListColumnDefDO::getSortNo)
                .orderByDesc(ProjectListColumnDefDO::getId));
    }

}
