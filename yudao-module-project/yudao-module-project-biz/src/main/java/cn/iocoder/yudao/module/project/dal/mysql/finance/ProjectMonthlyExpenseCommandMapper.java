package cn.iocoder.yudao.module.project.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseCommandDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProjectMonthlyExpenseCommandMapper extends BaseMapperX<ProjectMonthlyExpenseCommandDO> {
    default ProjectMonthlyExpenseCommandDO selectRequest(Long operator,String action,String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectMonthlyExpenseCommandDO>()
                .eq(ProjectMonthlyExpenseCommandDO::getOperatorUserId,operator)
                .eq(ProjectMonthlyExpenseCommandDO::getActionType,action)
                .eq(ProjectMonthlyExpenseCommandDO::getRequestId,requestId));
    }
}

