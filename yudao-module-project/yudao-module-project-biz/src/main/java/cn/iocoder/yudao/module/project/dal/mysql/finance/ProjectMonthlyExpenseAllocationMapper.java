package cn.iocoder.yudao.module.project.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseAllocationDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface ProjectMonthlyExpenseAllocationMapper extends BaseMapperX<ProjectMonthlyExpenseAllocationDO> {
    default List<ProjectMonthlyExpenseAllocationDO> selectByGroupId(Long groupId) {
        return selectList(new LambdaQueryWrapperX<ProjectMonthlyExpenseAllocationDO>()
                .eq(ProjectMonthlyExpenseAllocationDO::getGroupId,groupId)
                .orderByAsc(ProjectMonthlyExpenseAllocationDO::getProjectId));
    }
    default List<ProjectMonthlyExpenseAllocationDO> selectByGroupIds(Collection<Long> groupIds) {
        if(groupIds.isEmpty())return Collections.emptyList();
        return selectList(new LambdaQueryWrapperX<ProjectMonthlyExpenseAllocationDO>()
                .in(ProjectMonthlyExpenseAllocationDO::getGroupId,groupIds)
                .orderByAsc(ProjectMonthlyExpenseAllocationDO::getProjectId));
    }
}