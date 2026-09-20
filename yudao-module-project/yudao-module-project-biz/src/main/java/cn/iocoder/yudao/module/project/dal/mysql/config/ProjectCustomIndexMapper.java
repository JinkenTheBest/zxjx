package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectCustomIndexDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project custom field search index mapper.
 */
@Mapper
public interface ProjectCustomIndexMapper extends BaseMapperX<ProjectCustomIndexDO> {

    default List<ProjectCustomIndexDO> selectListByObjectCodeAndDataId(String objectCode, Long dataId) {
        return selectList(ProjectCustomIndexDO::getObjectCode, objectCode,
                ProjectCustomIndexDO::getDataId, dataId);
    }

    default int deleteByObjectCodeAndDataId(String objectCode, Long dataId) {
        return delete(new LambdaQueryWrapperX<ProjectCustomIndexDO>()
                .eq(ProjectCustomIndexDO::getObjectCode, objectCode)
                .eq(ProjectCustomIndexDO::getDataId, dataId));
    }

}
