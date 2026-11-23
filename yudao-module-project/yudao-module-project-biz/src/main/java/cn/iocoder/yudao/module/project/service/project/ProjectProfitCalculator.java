package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 项目利润及毛利率计算。 */
public final class ProjectProfitCalculator {
    private ProjectProfitCalculator() { }

    public static BigDecimal amount(BigDecimal revenueAmount, BigDecimal costAmount) {
        return zeroIfNull(revenueAmount).subtract(zeroIfNull(costAmount));
    }

    /** 保留存量 AI 的已收口径和零额返回值。 */
    public static BigDecimal rate(BigDecimal receivedAmount, BigDecimal profitAmount) {
        return storedGrossRate(receivedAmount, profitAmount);
    }

    public static BigDecimal grossRate(BigDecimal projectAmount, BigDecimal profitAmount) {
        return zeroIfNull(projectAmount).signum() <= 0 ? null
                : zeroIfNull(profitAmount).divide(projectAmount, 4, RoundingMode.HALF_UP);
    }

    public static void refresh(ProjectBaseDO project) {
        if (project == null) return;
        BigDecimal revenue = project.getEffectiveContractAmount();
        BigDecimal profit = amount(revenue, project.getTotalCostAmount());
        project.setProfitAmount(profit);
        project.setProfitRate(grossRate(revenue, profit));
    }

    static BigDecimal storedGrossRate(BigDecimal projectAmount, BigDecimal profitAmount) {
        BigDecimal rate = grossRate(projectAmount, profitAmount);
        return rate == null ? BigDecimal.ZERO.setScale(4) : rate;
    }

    static void refreshStored(ProjectBaseDO project) {
        refresh(project);
        if (project.getProfitRate() == null) project.setProfitRate(BigDecimal.ZERO.setScale(4));
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
