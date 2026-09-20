package cn.iocoder.yudao.module.project.dal.mysql.ai;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiFeedbackDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project AI feedback mapper.
 */
@Mapper
public interface ProjectAiFeedbackMapper extends BaseMapperX<ProjectAiFeedbackDO> {

    default List<ProjectAiFeedbackDO> selectListByResultId(Long resultId) {
        return selectList(new LambdaQueryWrapperX<ProjectAiFeedbackDO>()
                .eq(ProjectAiFeedbackDO::getResultId, resultId)
                .orderByDesc(ProjectAiFeedbackDO::getId));
    }

}
