package cn.iocoder.yudao.module.project.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseGroupDO;
import org.apache.ibatis.annotations.*;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ProjectMonthlyExpenseGroupMapper extends BaseMapperX<ProjectMonthlyExpenseGroupDO> {
    @Insert("INSERT INTO project_monthly_expense_month_guard(tenant_id,expense_month) VALUES(#{tenantId},#{month}) "
            + "ON DUPLICATE KEY UPDATE expense_month=VALUES(expense_month)")
    int ensureMonth(@Param("tenantId") Long tenantId,@Param("month") String month);

    @Select("SELECT expense_month FROM project_monthly_expense_month_guard "
            + "WHERE tenant_id=#{tenantId} AND expense_month=#{month} FOR UPDATE")
    String lockMonth(@Param("tenantId") Long tenantId,@Param("month") String month);

    default ProjectMonthlyExpenseGroupDO selectGroup(String month,String type) {
        return selectOne(new LambdaQueryWrapperX<ProjectMonthlyExpenseGroupDO>()
                .eq(ProjectMonthlyExpenseGroupDO::getExpenseMonth,month)
                .eq(ProjectMonthlyExpenseGroupDO::getExpenseType,type));
    }
    default List<ProjectMonthlyExpenseGroupDO> selectByMonths(Collection<String> months) {
        return selectList(new LambdaQueryWrapperX<ProjectMonthlyExpenseGroupDO>()
                .in(ProjectMonthlyExpenseGroupDO::getExpenseMonth,months)
                .orderByAsc(ProjectMonthlyExpenseGroupDO::getExpenseMonth)
                .orderByAsc(ProjectMonthlyExpenseGroupDO::getExpenseType));
    }
    /** 尾差归属允许清空；显式SET避免实体默认NOT_NULL策略保留旧版本项目。 */
    default int updateAllocationResult(ProjectMonthlyExpenseGroupDO result) {
        ProjectMonthlyExpenseGroupDO change=new ProjectMonthlyExpenseGroupDO();
        change.setConfirmedTotalAmount(result.getConfirmedTotalAmount());change.setVersion(result.getVersion());
        change.setTotalBasis(result.getTotalBasis());change.setProjectAmount(result.getProjectAmount());
        change.setCompanyAmount(result.getCompanyAmount());
        return update(change,new LambdaUpdateWrapper<ProjectMonthlyExpenseGroupDO>()
                .set(ProjectMonthlyExpenseGroupDO::getTailProjectId,result.getTailProjectId())
                .eq(ProjectMonthlyExpenseGroupDO::getId,result.getId())
                .eq(ProjectMonthlyExpenseGroupDO::getTenantId,result.getTenantId()));
    }
}

