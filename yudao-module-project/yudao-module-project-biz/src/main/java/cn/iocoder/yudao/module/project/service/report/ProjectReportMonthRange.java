package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;

/** 报表自然月边界，末月使用下月一日的排他上界。 */
public final class ProjectReportMonthRange {
    private final LocalDate start;
    private final LocalDate endExclusive;
    private ProjectReportMonthRange(LocalDate start, LocalDate endExclusive) {
        this.start = start;
        this.endExclusive = endExclusive;
    }
    public LocalDate getStart() { return start; }
    public LocalDate getEndExclusive() { return endExclusive; }
    public static ProjectReportMonthRange of(String reportCode, String startMonth, String endMonth) {
        boolean noStart = startMonth == null || startMonth.trim().isEmpty();
        boolean noEnd = endMonth == null || endMonth.trim().isEmpty();
        if (noStart && noEnd) return new ProjectReportMonthRange(null, null);
        String code = reportCode == null ? "" : reportCode.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        if (!Arrays.asList("material", "expense", "cost_structure").contains(code)) {
            throw invalid("当前报表不支持月份区间");
        }
        if (noStart || noEnd) throw invalid("请同时选择开始月份和结束月份");
        if (!startMonth.matches("[0-9]{4}-(0[1-9]|1[0-2])") || !endMonth.matches("[0-9]{4}-(0[1-9]|1[0-2])")) {
            throw invalid("月份格式应为年-月");
        }
        try {
            YearMonth first = YearMonth.parse(startMonth), last = YearMonth.parse(endMonth);
            if (first.getYear() < 1 || last.getYear() > 9998 || first.isAfter(last)) {
                throw invalid("开始月份不能晚于结束月份，年份须在1至9998之间");
            }
            return new ProjectReportMonthRange(first.atDay(1), last.plusMonths(1).atDay(1));
        } catch (DateTimeParseException ex) {
            throw invalid("月份格式应为年-月");
        }
    }
    private static ServiceException invalid(String message) {
        return new ServiceException(400, "报表月份筛选：" + message);
    }
}
