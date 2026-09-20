package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project list view definition mapper.
 */
@Mapper
public interface ProjectListViewDefMapper extends BaseMapperX<ProjectListViewDefDO> {

    default ProjectListViewDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectListViewDefDO::getId, id);
    }

    default PageResult<ProjectListViewDefDO> selectPage(ProjectListViewDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectListViewDefDO>()
                .eqIfPresent(ProjectListViewDefDO::getObjectCode, reqVO.getObjectCode())
                .likeIfPresent(ProjectListViewDefDO::getViewCode, reqVO.getViewCode())
                .likeIfPresent(ProjectListViewDefDO::getViewName, reqVO.getViewName())
                .eqIfPresent(ProjectListViewDefDO::getScene, reqVO.getScene())
                .eqIfPresent(ProjectListViewDefDO::getOwnerType, reqVO.getOwnerType())
                .eqIfPresent(ProjectListViewDefDO::getDefaultFlag, reqVO.getDefaultFlag())
                .orderByDesc(ProjectListViewDefDO::getDefaultFlag)
                .orderByDesc(ProjectListViewDefDO::getId));
    }

    default ProjectListViewDefDO selectByViewCode(String viewCode) {
        return selectOne(ProjectListViewDefDO::getViewCode, viewCode);
    }

    default List<ProjectListViewDefDO> selectListByObjectCodeAndScene(String objectCode, String scene) {
        return selectList(new LambdaQueryWrapperX<ProjectListViewDefDO>()
                .eq(ProjectListViewDefDO::getObjectCode, objectCode)
                .eq(ProjectListViewDefDO::getScene, scene)
                .orderByDesc(ProjectListViewDefDO::getDefaultFlag)
                .orderByDesc(ProjectListViewDefDO::getId));
    }

}
