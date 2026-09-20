package cn.iocoder.yudao.module.project.service.dashboard;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

final class ProjectDashboardCommon {

    private ProjectDashboardCommon() {
    }

    static <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    static BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    static String defaultText(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    static Long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    static String defaultRiskLevel(String riskLevel) {
        return riskLevel == null || riskLevel.trim().isEmpty() ? "normal" : riskLevel;
    }

    static int riskLevelRank(String riskLevel) {
        if ("high".equals(riskLevel)) {
            return 0;
        }
        if ("medium".equals(riskLevel)) {
            return 1;
        }
        if ("low".equals(riskLevel)) {
            return 2;
        }
        if ("normal".equals(riskLevel)) {
            return 3;
        }
        return 10;
    }

}
