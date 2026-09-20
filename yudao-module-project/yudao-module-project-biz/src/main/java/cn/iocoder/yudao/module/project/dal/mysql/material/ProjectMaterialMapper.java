package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project material archive mapper.
 */
@Mapper
public interface ProjectMaterialMapper extends BaseMapperX<ProjectMaterialDO> {

    default PageResult<ProjectMaterialDO> selectPage(ProjectMaterialPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectMaterialDO>()
                .likeIfPresent(ProjectMaterialDO::getMaterialCode, reqVO.getMaterialCode())
                .likeIfPresent(ProjectMaterialDO::getMaterialName, reqVO.getMaterialName())
                .likeIfPresent(ProjectMaterialDO::getSpecModel, reqVO.getSpecModel())
                .eqIfPresent(ProjectMaterialDO::getWarningLevel, reqVO.getWarningLevel())
                .eqIfPresent(ProjectMaterialDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectMaterialDO::getId));
    }

    default ProjectMaterialDO selectByMaterialCode(String materialCode) {
        return selectOne(ProjectMaterialDO::getMaterialCode, materialCode);
    }

    default ProjectMaterialDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectMaterialDO::getId, id);
    }

    default List<ProjectMaterialDO> selectListForDashboardMaterials(Collection<Long> materialIds) {
        if (materialIds == null || materialIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectMaterialDO>()
                .in(ProjectMaterialDO::getId, materialIds));
    }

    default List<ProjectMaterialDO> selectListForDashboardWarningList() {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialDO>()
                .orderByDesc(ProjectMaterialDO::getId));
    }

}
