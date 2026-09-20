package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 项目利润统一口径：已收金额减总成本，利润率按已收金额计算。 */
public final class ProjectProfitCalculator {
    private ProjectProfitCalculator() { }

    public static BigDecimal amount(BigDecimal receivedAmount, BigDecimal costAmount) {
        return zeroIfNull(receivedAmount).subtract(zeroIfNull(costAmount));
    }

    public static BigDecimal rate(BigDecimal receivedAmount, BigDecimal profitAmount) {
        return zeroIfNull(receivedAmount).signum() <= 0 ? BigDecimal.ZERO.setScale(4)
                : zeroIfNull(profitAmount).divide(receivedAmount, 4, RoundingMode.HALF_UP);
    }

    public static void refresh(ProjectBaseDO project) {
        if (project == null) return;
        BigDecimal profit = amount(project.getReceivedAmount(), project.getTotalCostAmount());
        project.setProfitAmount(profit);
        project.setProfitRate(rate(project.getReceivedAmount(), profit));
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
