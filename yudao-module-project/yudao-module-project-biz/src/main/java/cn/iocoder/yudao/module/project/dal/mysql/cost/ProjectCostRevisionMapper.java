package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProjectCostRevisionMapper extends BaseMapperX<ProjectCostRevisionDO> {
    default ProjectCostRevisionDO selectByRevisionKey(String key) {
        return selectOneForUpdate(ProjectCostRevisionDO::getRevisionKey, key);
    }
}
