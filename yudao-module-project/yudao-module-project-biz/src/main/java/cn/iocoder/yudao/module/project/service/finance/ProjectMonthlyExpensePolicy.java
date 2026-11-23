package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseDO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 月费记录的确定性输入约束；不承担分摊公式或成本归集。 */
public final class ProjectMonthlyExpensePolicy {
    static final String OBJECT="project_monthly_expense";
    static final String CREATE="monthly_expense_create",UPDATE="monthly_expense_update",
            CONFIRM="monthly_expense_confirm",RECALCULATE="monthly_expense_recalculate";
    private static final BigDecimal MAX=new BigDecimal("9999999999999999.99");
    private static final BigDecimal MAX_EFFECTIVE=new BigDecimal("9999999999999999.99999999");
    private ProjectMonthlyExpensePolicy() {}
    public static YearMonth month(String value,String node) {
        if(value==null || !value.matches("[0-9]{4}-(0[1-9]|1[0-2])"))
            throw invalidParamException(node+"失败：费用月份必须为有效的年-月");
        try{return YearMonth.parse(value);}
        catch(DateTimeParseException failure){throw invalidParamException(node+"失败：费用月份无效");}
    }
    public static void type(String value,String node) {
        if(!Arrays.asList("manufacturing","social_insurance").contains(value))
            throw invalidParamException(node+"失败：费用类型只能为制造费用或五险一金");
    }
    public static BigDecimal amount(BigDecimal value,String node) {
        if(value==null || value.signum()<0 || value.scale()>2 || value.compareTo(MAX)>0)
            throw invalidParamException(node+"失败：金额必须非负且最多16位整数和2位小数");
        return value.setScale(2);
    }
    public static BigDecimal effectiveAmount(BigDecimal value,String node) {
        if(value==null || value.signum()<0 || value.stripTrailingZeros().scale()>ProjectTaxMoney.DETAIL_SCALE
                || value.compareTo(MAX_EFFECTIVE)>0)
            throw invalidParamException(node+"失败：有效金额必须非负且最多16位整数和8位小数");
        return value.setScale(ProjectTaxMoney.DETAIL_SCALE);
    }
    static BigDecimal effectiveTotal(ProjectMonthlyExpenseDO record,String node) {
        return effectiveAmount(ProjectTaxMoney.effective(record.getTotalAmount(),record.getNetTotalAmount()),node);
    }
    public static void identity(Long value,String node) {
        if(value==null || value<=0)throw invalidParamException(node+"失败：记录编号或当前操作人无效");
    }
    static void requestId(String value,String node) {
        if(value==null || value.trim().isEmpty() || value.length()>64)
            throw invalidParamException(node+"失败：提交标识不能为空且不能超过64个字符");
    }
}

