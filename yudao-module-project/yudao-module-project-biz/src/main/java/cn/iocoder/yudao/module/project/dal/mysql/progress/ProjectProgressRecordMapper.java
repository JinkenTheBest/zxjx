package cn.iocoder.yudao.module.project.dal.mysql.progress;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project progress record mapper.
 */
@Mapper
public interface ProjectProgressRecordMapper extends BaseMapperX<ProjectProgressRecordDO> {

    default List<ProjectProgressRecordDO> selectTimelineByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProgressRecordDO>()
                .eq(ProjectProgressRecordDO::getProjectId, projectId)
                .orderByDesc(ProjectProgressRecordDO::getReportDate)
                .orderByDesc(ProjectProgressRecordDO::getId));
    }

}
