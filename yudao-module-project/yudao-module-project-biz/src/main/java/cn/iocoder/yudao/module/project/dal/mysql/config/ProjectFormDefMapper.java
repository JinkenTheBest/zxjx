package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project form definition mapper.
 */
@Mapper
public interface ProjectFormDefMapper extends BaseMapperX<ProjectFormDefDO> {

    default ProjectFormDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectFormDefDO::getId, id);
    }

    default PageResult<ProjectFormDefDO> selectPage(ProjectFormDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectFormDefDO>()
                .eqIfPresent(ProjectFormDefDO::getObjectCode, reqVO.getObjectCode())
                .likeIfPresent(ProjectFormDefDO::getFormCode, reqVO.getFormCode())
                .likeIfPresent(ProjectFormDefDO::getFormName, reqVO.getFormName())
                .eqIfPresent(ProjectFormDefDO::getScene, reqVO.getScene())
                .eqIfPresent(ProjectFormDefDO::getActiveFlag, reqVO.getActiveFlag())
                .orderByDesc(ProjectFormDefDO::getVersion)
                .orderByDesc(ProjectFormDefDO::getId));
    }

    default ProjectFormDefDO selectByFormCode(String formCode) {
        return selectOne(ProjectFormDefDO::getFormCode, formCode);
    }

    default List<ProjectFormDefDO> selectListByObjectCodeAndScene(String objectCode, String scene) {
        return selectList(new LambdaQueryWrapperX<ProjectFormDefDO>()
                .eq(ProjectFormDefDO::getObjectCode, objectCode)
                .eq(ProjectFormDefDO::getScene, scene)
                .eq(ProjectFormDefDO::getActiveFlag, true)
                .orderByDesc(ProjectFormDefDO::getVersion)
                .orderByDesc(ProjectFormDefDO::getId));
    }

}
