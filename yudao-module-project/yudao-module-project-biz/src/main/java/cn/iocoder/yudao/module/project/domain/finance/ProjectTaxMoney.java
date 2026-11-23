package cn.iocoder.yudao.module.project.domain.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 项目业务的百分数税率、税后金额及有效金额口径。 */
public final class ProjectTaxMoney {

    public static final int DETAIL_SCALE = 8;
    private static final BigDecimal MAX_RATE = new BigDecimal("100");

    private ProjectTaxMoney() {
    }

    public static BigDecimal rate(BigDecimal requested, String node) {
        if (requested == null) {
            return BigDecimal.ZERO;
        }
        if (requested.signum() < 0 || requested.compareTo(MAX_RATE) > 0
                || requested.stripTrailingZeros().scale() > DETAIL_SCALE) {
            throw new ServiceException(400, node + "：税率须为 0 至 100，最多保留 8 位小数");
        }
        return requested.scale() > DETAIL_SCALE ? requested.setScale(DETAIL_SCALE) : requested;
    }

    public static BigDecimal resolveRate(BigDecimal stored, BigDecimal requested, String node) {
        if (stored != null && stored.signum() > 0) {
            if (requested != null && stored.compareTo(rate(requested, node)) != 0) {
                throw new ServiceException(400, node + "：已保存的正税率不可修改");
            }
            return stored;
        }
        return rate(requested, node);
    }

    public static BigDecimal net(BigDecimal gross, BigDecimal taxRate) {
        if (gross == null || taxRate == null || taxRate.signum() == 0) {
            return null;
        }
        return gross.divide(BigDecimal.ONE.add(taxRate.movePointLeft(2)), DETAIL_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal effective(BigDecimal gross, BigDecimal net) {
        return net == null ? gross : net;
    }

    public static BigDecimal detail(BigDecimal amount) {
        return amount == null ? null : amount.setScale(DETAIL_SCALE, RoundingMode.HALF_UP);
    }
}
