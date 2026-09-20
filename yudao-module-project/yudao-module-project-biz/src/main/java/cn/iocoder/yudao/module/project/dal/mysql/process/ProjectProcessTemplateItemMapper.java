package cn.iocoder.yudao.module.project.dal.mysql.process;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project process template item mapper.
 */
@Mapper
public interface ProjectProcessTemplateItemMapper extends BaseMapperX<ProjectProcessTemplateItemDO> {

    default List<ProjectProcessTemplateItemDO> selectListByTemplateId(Long templateId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTemplateItemDO>()
                .eq(ProjectProcessTemplateItemDO::getTemplateId, templateId)
                .orderByAsc(ProjectProcessTemplateItemDO::getSortNo)
                .orderByAsc(ProjectProcessTemplateItemDO::getId));
    }

    default List<ProjectProcessTemplateItemDO> selectListByTemplateIds(Collection<Long> templateIds) {
        if (templateIds == null || templateIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectProcessTemplateItemDO>()
                .select(ProjectProcessTemplateItemDO::getId, ProjectProcessTemplateItemDO::getTemplateId)
                .in(ProjectProcessTemplateItemDO::getTemplateId, templateIds));
    }

    default int deleteByTemplateId(Long templateId) {
        return delete(ProjectProcessTemplateItemDO::getTemplateId, templateId);
    }

}
