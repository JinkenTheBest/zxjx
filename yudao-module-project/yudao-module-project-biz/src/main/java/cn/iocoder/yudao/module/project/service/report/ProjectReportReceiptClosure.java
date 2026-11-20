package cn.iocoder.yudao.module.project.service.report;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

public final class ProjectReportReceiptClosure {

    static final List<String> CLOSED_REPORT_CODES = Collections.unmodifiableList(Arrays.asList("receipt_trend", "customer_trend"));
    private static final List<String> CLOSED_FIELDS = Arrays.asList("receivedamount", "receiptdate", "receiptamount",
            "receiptcount", "totalreceiptamount", "totalreceiptcount", "approvedreceiptamount", "approvedreceiptcount");

    private ProjectReportReceiptClosure() {
    }

    static void requireAvailable(String reportCode) {
        if (CLOSED_REPORT_CODES.contains(normalizeCode(reportCode))) {
            throw invalidParamException("该回款报表已关闭");
        }
    }

    static String normalizeCode(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    public static boolean isClosedField(String fieldCode) {
        return CLOSED_FIELDS.contains(normalizeCode(fieldCode).replace("_", ""));
    }

    static Map<String, Object> visibleConfig(Map<String, Object> config) {
        if (config == null) {
            return null;
        }
        if (isClosedField(String.valueOf(config.get("field"))) || isClosedField(String.valueOf(config.get("fieldCode")))) {
            return Collections.emptyMap();
        }
        Map<String, Object> result = new LinkedHashMap<>(config);
        result.keySet().removeIf(ProjectReportReceiptClosure::isClosedField);
        return result;
    }
}
