package cn.iocoder.yudao.module.project.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpensePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectMonthlyExpenseMapper extends BaseMapperX<ProjectMonthlyExpenseDO> {
    default ProjectMonthlyExpenseDO selectCurrent(Long id) {
        return selectOneForUpdate(ProjectMonthlyExpenseDO::getId,id);
    }
    default PageResult<ProjectMonthlyExpenseDO> selectExpensePage(ProjectMonthlyExpensePageReqVO request) {
        return selectPage(request,new LambdaQueryWrapperX<ProjectMonthlyExpenseDO>()
                .eqIfPresent(ProjectMonthlyExpenseDO::getExpenseMonth,request.getExpenseMonth())
                .eqIfPresent(ProjectMonthlyExpenseDO::getExpenseType,request.getExpenseType())
                .eqIfPresent(ProjectMonthlyExpenseDO::getStatus,request.getStatus())
                .orderByDesc(ProjectMonthlyExpenseDO::getCreateTime).orderByDesc(ProjectMonthlyExpenseDO::getId));
    }
    default List<ProjectMonthlyExpenseDO> selectByGroupId(Long groupId) {
        return selectList(new LambdaQueryWrapperX<ProjectMonthlyExpenseDO>()
                .eq(ProjectMonthlyExpenseDO::getGroupId,groupId).orderByAsc(ProjectMonthlyExpenseDO::getId));
    }}

