package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project field permission mapper.
 */
@Mapper
public interface ProjectFieldPermissionMapper extends BaseMapperX<ProjectFieldPermissionDO> {

    default ProjectFieldPermissionDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectFieldPermissionDO::getId, id);
    }

    default PageResult<ProjectFieldPermissionDO> selectPage(ProjectFieldPermissionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectFieldPermissionDO>()
                .eqIfPresent(ProjectFieldPermissionDO::getObjectCode, reqVO.getObjectCode())
                .eqIfPresent(ProjectFieldPermissionDO::getFieldCode, reqVO.getFieldCode())
                .eqIfPresent(ProjectFieldPermissionDO::getScene, reqVO.getScene())
                .eqIfPresent(ProjectFieldPermissionDO::getRoleId, reqVO.getRoleId())
                .eqIfPresent(ProjectFieldPermissionDO::getUserId, reqVO.getUserId())
                .eqIfPresent(ProjectFieldPermissionDO::getVisible, reqVO.getVisible())
                .eqIfPresent(ProjectFieldPermissionDO::getEditable, reqVO.getEditable())
                .orderByDesc(ProjectFieldPermissionDO::getId));
    }

    default ProjectFieldPermissionDO selectByScope(String objectCode, String fieldCode, String scene,
                                                   Long roleId, Long userId) {
        LambdaQueryWrapperX<ProjectFieldPermissionDO> query = new LambdaQueryWrapperX<ProjectFieldPermissionDO>()
                .eq(ProjectFieldPermissionDO::getObjectCode, objectCode)
                .eq(ProjectFieldPermissionDO::getFieldCode, fieldCode)
                .eq(ProjectFieldPermissionDO::getScene, scene);
        if (roleId != null) {
            query.eq(ProjectFieldPermissionDO::getRoleId, roleId);
            query.isNull(ProjectFieldPermissionDO::getUserId);
        } else {
            query.eq(ProjectFieldPermissionDO::getUserId, userId);
            query.isNull(ProjectFieldPermissionDO::getRoleId);
        }
        return selectOne(query);
    }

    default List<ProjectFieldPermissionDO> selectListByObjectCodeAndScene(String objectCode, String scene) {
        return selectList(new LambdaQueryWrapperX<ProjectFieldPermissionDO>()
                .eq(ProjectFieldPermissionDO::getObjectCode, objectCode)
                .eq(ProjectFieldPermissionDO::getScene, scene));
    }

}
