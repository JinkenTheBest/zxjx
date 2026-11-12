package cn.iocoder.yudao.module.project.service.report.presentation;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;


/**
 * Domain presentation contract for the thirteen user-facing project reports.
 * Legacy report identifiers stay accepted; only names, columns and granularity are reshaped here.
 */
@Component
public class ProjectReportPresentationRegistry {

    private static final Map<String, Definition> DEFINITIONS = buildDefinitions();

    public void decorate(String reportCode, ProjectReportQueryRespVO response,
                         List<ProjectReportExportRowRespVO> sourceRows, boolean grouped) {
        Definition definition = DEFINITIONS.get(normalize(reportCode));
        if (definition == null) {
            response.setDescription("按当前条件查看报表数据。")
                    .setTotalLabel("条明细")
                    .setSummaryCards(Collections.emptyList())
                    .setSections(Collections.emptyList());
            return;
        }
        response.setReportName(definition.name)
                .setDescription(definition.description)
                .setTotalLabel(definition.totalLabel)
                .setSummaryCards(buildSummary(definition.canonicalCode, sourceRows));
        boolean quantityReport = "work_hours".equals(definition.canonicalCode) || "capacity_stats".equals(definition.canonicalCode);
        if (quantityReport) {
            response.setColumns(quantityColumns("work_hours".equals(definition.canonicalCode)));
        }
        if (grouped && !quantityReport && !"monthly_cutoff".equals(definition.canonicalCode)) {
            response.setSections(Collections.emptyList());
            if ("material".equals(definition.canonicalCode)) roundMaterialAmounts(response);
            return;
        }
        List<ProjectReportQueryRespVO.SectionRespVO> sections = new ArrayList<>();
        int index = 0;
        for (SectionDefinition section : definition.sections) {
            List<Map<String, Object>> rows = sourceRows.stream()
                    .filter(row -> section.dimension.equals(row.getDimension()))
                    .map(this::toRow)
                    .collect(Collectors.toList());
            if (rows.isEmpty()) {
                continue;
            }
            sections.add(new ProjectReportQueryRespVO.SectionRespVO()
                    .setSectionCode(definition.canonicalCode + "-" + (++index))
                    .setTitle(section.title)
                    .setColumns(section.columns)
                    .setRows(rows)
                    .setTotal((long) rows.size())
                    .setTotalUnit(section.totalUnit));
        }
        response.setSections(sections);
        if (!sections.isEmpty()) {
            response.setTotal(sections.get(0).getTotal());
        }
        if ("material".equals(definition.canonicalCode)) roundMaterialAmounts(response);
    }

    /** 批次金额保留原精度参与筛选、分组和汇总，仅在页面/导出的最终结果上舍入。 */
    private void roundMaterialAmounts(ProjectReportQueryRespVO response) {
        response.getSummaryCards().stream().filter(card -> "元".equals(card.getUnit()))
                .forEach(card -> card.setValue(new BigDecimal(String.valueOf(card.getValue())).setScale(2, RoundingMode.HALF_UP).toPlainString()));
        if (response.getRows() != null) response.getRows().forEach(this::roundMaterialRow);
        response.getSections().forEach(section -> section.getRows().forEach(this::roundMaterialRow));
    }

    private void roundMaterialRow(Map<String, Object> row) {
        for (String field : Arrays.asList("amount", "metric_value")) {
            Object value = row.get(field);
            if (value != null) row.put(field, new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP).toPlainString());
        }
    }

    private List<ProjectReportQueryRespVO.SummaryCardRespVO> buildSummary(
            String code, List<ProjectReportExportRowRespVO> rows) {
        switch (code) {
            case "project_progress":
                return cards(card("项目数", count(rows, "项目"), "个"),
                        card("平均进度", average(rows, "项目", "progress_percent"), "%"),
                        card("状态数", count(rows, "项目状态"), "类"));
            case "overdue_projects":
                return cards(card("逾期项目", count(rows, "项目"), "个"),
                        card("平均逾期", average(rows, "项目", "overdue_days"), "天"));
            case "work_hours":
                // 筛选部门/人员后项目分区可能为空，按仍可见的一个分区统计，避免三种视角重复计数。
                String dimension = rows.stream().anyMatch(row -> "项目".equals(row.getDimension())) ? "项目"
                        : rows.stream().anyMatch(row -> "部门".equals(row.getDimension())) ? "部门" : "人员";
                return cards(card("涉及工序", distinct(rows, dimension, "process_task_id"), "道"),
                        card("报工数", sum(rows, dimension, "report_count"), "次"),
                        card("涉及项目", distinct(rows, dimension, "project_id"), "个"));
            case "capacity_stats":
                return cards(card("任务数", sum(rows, "工序", "task_count"), "个"),
                        card("完工任务", sum(rows, "工序", "finished_task_count"), "个"),
                        card("报工数", sum(rows, "工序", "report_count"), "次"));
            case "rework_stats":
                return cards(card("返工项目", summaryValue(rows, "reworked_project_count"), "个"),
                        card("返工记录", summaryValue(rows, "rework_count"), "次"),
                        card("返工成本", summaryValue(rows, "rework_cost_amount"), "元"));
            case "profit_rank":
                return cards(card("合同金额", sum(rows, "项目", "contract_amount"), "元"),
                        card("已回款", sum(rows, "项目", "received_amount"), "元"),
                        card("项目成本", sum(rows, "项目", "total_cost_amount"), "元"),
                        card("回款利润", sum(rows, "项目", "profit_amount"), "元"));
            case "material":
                return cards(card("领料金额", sum(rows, "项目", "amount"), "元"),
                        card("领料数量", sum(rows, "项目", "quantity"), ""),
                        card("物料种类", count(rows, "物料"), "种"));
            case "expense":
                return cards(card("费用金额", sum(rows, "项目", "amount"), "元"),
                        card("申请单", sum(rows, "项目", "apply_count"), "张"),
                        card("涉及项目", count(rows, "项目"), "个"));
            case "cost_structure":
                return cards(card("项目支出合计", sum(rows, "成本类型", "amount"), "元"),
                        card("台账记录", sum(rows, "成本类型", "ledger_count"), "条"),
                        card("成本类型", count(rows, "成本类型"), "类"));
            case "warning_list":
                return cards(card("预警物料", count(rows, "物料"), "种"),
                        card("高风险", countValue(rows, "warning_level", "高"), "种"),
                        card("中风险", countValue(rows, "warning_level", "中"), "种"));
            case "receipt_trend":
                return cards(card("回款金额", sum(rows, "日期", "receipt_amount"), "元"),
                        card("回款笔数", sum(rows, "日期", "receipt_count"), "笔"),
                        card("统计日期", count(rows, "日期"), "天"));
            case "customer_trend":
                return cards(card("回款金额", sum(rows, "客户/日期", "receipt_amount"), "元"),
                        card("回款笔数", sum(rows, "客户/日期", "receipt_count"), "笔"),
                        card("客户数", distinct(rows, "客户/日期", "customer_name"), "家"));
            case "monthly_cutoff":
                List<ProjectReportQueryRespVO.SummaryCardRespVO> monthly = new ArrayList<>();
                addPresentCard(monthly, rows, "订单项目", "order_project_count", "个");
                addPresentCard(monthly, rows, "订单金额", "order_amount", "元");
                addPresentCard(monthly, rows, "已审批回款", "approved_receipt_amount", "元");
                addPresentCard(monthly, rows, "回款笔数", "approved_receipt_count", "笔");
                addPresentCard(monthly, rows, "自然月项目成本", "monthly_project_cost", "元");
                return monthly;
            default:
                return Collections.emptyList();
        }
    }

    private void addPresentCard(List<ProjectReportQueryRespVO.SummaryCardRespVO> cards,
            List<ProjectReportExportRowRespVO> rows, String title, String field, String unit) {
        rows.stream().map(row -> attribute(row, field)).filter(Objects::nonNull).findFirst()
                .ifPresent(value -> cards.add(card(title, value, unit)));
    }

    private Map<String, Object> toRow(ProjectReportExportRowRespVO row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("dimension", row.getDimension());
        values.put("project_code", row.getProjectCode());
        values.put("project_name", row.getProjectName());
        values.put("biz_date", row.getBizDate());
        values.put("item_name", row.getItemName());
        values.put("metric_name", row.getMetricName());
        values.put("metric_value", row.getMetricValue());
        values.put("metric_unit", row.getMetricUnit());
        if (row.getAttributes() != null) {
            values.putAll(row.getAttributes());
        }
        return values;
    }

    private long count(List<ProjectReportExportRowRespVO> rows, String dimension) {
        return rows.stream().filter(row -> dimension.equals(row.getDimension())).count();
    }

    private long countValue(List<ProjectReportExportRowRespVO> rows, String field, Object expected) {
        return rows.stream().filter(row -> Objects.equals(attribute(row, field), expected)).count();
    }

    private long distinct(List<ProjectReportExportRowRespVO> rows, String dimension, String field) {
        return rows.stream().filter(row -> dimension.equals(row.getDimension()))
                .map(row -> attribute(row, field)).filter(Objects::nonNull).distinct().count();
    }

    private String sum(List<ProjectReportExportRowRespVO> rows, String dimension, String field) {
        return rows.stream().filter(row -> dimension.equals(row.getDimension()))
                .map(row -> number(attribute(row, field))).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add).stripTrailingZeros().toPlainString();
    }

    private String average(List<ProjectReportExportRowRespVO> rows, String dimension, String field) {
        List<BigDecimal> numbers = rows.stream().filter(row -> dimension.equals(row.getDimension()))
                .map(row -> number(attribute(row, field))).filter(Objects::nonNull).collect(Collectors.toList());
        if (numbers.isEmpty()) {
            return "0";
        }
        return numbers.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(numbers.size()), 2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private Object summaryValue(List<ProjectReportExportRowRespVO> rows, String field) {
        return rows.stream().map(row -> attribute(row, field)).filter(Objects::nonNull).findFirst().orElse(0);
    }

    private Object attribute(ProjectReportExportRowRespVO row, String field) {
        return row.getAttributes() == null ? null : row.getAttributes().get(field);
    }

    private BigDecimal number(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private List<ProjectReportQueryRespVO.SummaryCardRespVO> cards(
            ProjectReportQueryRespVO.SummaryCardRespVO... cards) {
        return Arrays.asList(cards);
    }

    private ProjectReportQueryRespVO.SummaryCardRespVO card(String title, Object value, String unit) {
        return new ProjectReportQueryRespVO.SummaryCardRespVO().setTitle(title).setValue(value).setUnit(unit);
    }

    private static Map<String, Definition> buildDefinitions() {
        Map<String, Definition> values = new LinkedHashMap<>();
        Definition project = definition("project_progress", "项目执行总览", "项目现在做到哪、处于什么状态、是否临近或超过计划完成日。", "个项目",
                section("项目明细", "项目", "个项目", projectColumns()),
                section("状态分布", "项目状态", "种状态", columns(column("status", "项目状态", 120), column("project_count", "项目数", 100, "right"))),
                section("进度分布", "进度区间", "个区间", columns(column("item_name", "进度区间", 120), column("project_count", "项目数", 100, "right"))));
        put(values, project, "project_progress", "project_status", "project_rank");
        put(values, definition("overdue_projects", "逾期项目", "列出已超过计划完成日且尚未完成的项目，明确逾期天数和当前进度。", "个项目",
                section("逾期项目明细", "项目", "个项目", columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180), column("status", "当前状态", 110), column("progress_percent", "当前进度", 110, "right"), column("plan_finish_date", "计划完成日", 120), column("overdue_days", "逾期天数", 100, "right")))), "overdue_projects");
        put(values, definition("work_hours", "报工统计", "按项目、历史报工部门和人员分组，组内逐工序查看数量和进度；不同工序数量不合计，工序进度不代表项目验收进度。", "条工序明细",
                section("按项目", "项目", "条工序明细", quantityColumns(false)),
                section("按部门", "部门", "条工序明细", quantityColumns(true)),
                section("按人员", "人员", "条工序明细", quantityColumns(true))), "work_hours");
        put(values, definition("capacity_stats", "工序生产统计", "逐道工序查看目标量、已报量和工序进度，保留项目及工序身份，不合计不同工序数量。", "道工序",
                section("工序生产明细", "工序", "道工序", quantityColumns(false))), "capacity_stats");
        put(values, definition("rework_stats", "返工质量分析", "查看返工项目、返工状态和返工成本，汇总项与项目明细分开展示。", "个统计项",
                section("返工项目", "项目", "个项目", columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180), column("rework_count", "返工次数", 100, "right"), column("latest_status", "最新状态", 110), column("rework_cost_amount", "返工成本", 120, "right"))),
                section("返工状态", "返工状态", "种状态", columns(column("latest_status", "返工状态", 130), column("rework_count", "记录数", 100, "right"), column("rework_cost_amount", "返工成本", 120, "right")))), "rework_stats");
        put(values, definition("profit_rank", "项目利润分析", "回款利润＝已回款－项目成本；合同金额单独展示，公司成本不计入。回款利润率以已回款为基数，尚未回款时暂记0%。", "个项目",
                section("项目利润明细", "项目", "个项目", columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180), column("contract_amount", "合同金额", 120, "right"), column("received_amount", "已回款", 120, "right"), column("total_cost_amount", "项目成本", 120, "right"), column("profit_amount", "回款利润", 120, "right"), column("profit_rate", "回款利润率", 100, "right")))), "profit_rank");
        put(values, definition("material", "领料分析", "按项目和物料统计领料；金额按实际耗用批次当前有效价格精确汇总后四舍五入保留两位小数。", "个统计项",
                section("按项目", "项目", "个项目", columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180), column("quantity", "领料数量", 110, "right"), column("amount", "领料金额", 120, "right"), column("requisition_count", "申请单", 90, "right"), column("item_count", "明细数", 90, "right"))),
                section("按物料", "物料", "种物料", columns(column("material_code", "物料编码", 150), column("material_name", "物料名称", 170), column("spec_model", "规格型号", 140), column("unit", "单位", 80), column("quantity", "领料数量", 110, "right"), column("amount", "领料金额", 120, "right"), column("item_count", "明细数", 90, "right")))), "material");
        put(values, definition("expense", "费用分析", "按有效项目成本统计材料、人工、外协、月费、运费及费用申请；申请单数仅统计费用申请。两张分组表不可相加。", "个统计项",
                section("按项目", "项目", "个项目", columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180), column("amount", "费用金额", 120, "right"), column("apply_count", "申请单", 90, "right"))),
                section("按费用类型", "费用类型", "种类型", columns(column("cost_type", "费用类型", 150), column("amount", "费用金额", 120, "right"), column("apply_count", "申请单", 90, "right")))), "expense");
        put(values, definition("cost_structure", "项目支出分类", "仅统计项目有效成本，不含公司成本。默认按支出类型分类；业务来源用于追溯，同一笔金额不能重复相加。", "个统计项",
                section("支出分类", "成本类型", "种类型", columns(column("cost_type", "成本类型", 150), column("amount", "成本金额", 120, "right"), column("ledger_count", "台账记录", 100, "right"))),
                section("业务来源", "来源类型", "种来源", columns(column("source_type", "业务来源", 150), column("amount", "成本金额", 120, "right"), column("ledger_count", "台账记录", 100, "right")))), "cost_structure");
        put(values, definition("warning_list", "库存预警", "查看低于或接近安全库存的物料、缺口和预警原因。", "种物料",
                section("预警物料", "物料", "种物料", columns(column("material_code", "物料编码", 150), column("material_name", "物料名称", 170), column("spec_model", "规格型号", 140), column("warning_level", "预警等级", 100), column("warning_reason", "预警原因", 210), column("current_stock", "当前库存", 110, "right"), column("available_stock", "可用库存", 110, "right"), column("safe_stock", "安全库存", 110, "right"), column("stock_gap", "库存缺口", 110, "right"), column("unit", "单位", 80)))), "warning_list");
        put(values, definition("receipt_trend", "回款趋势", "按回款日期查看已审批回款金额和笔数的变化。", "个日期",
                section("回款日期明细", "日期", "个日期", columns(column("receipt_date", "回款日期", 120), column("receipt_amount", "回款金额", 130, "right"), column("receipt_count", "回款笔数", 100, "right")))), "receipt_trend");
        put(values, definition("customer_trend", "客户回款分析", "按客户和回款日期查看已审批回款金额与笔数。", "条客户日期明细",
                section("客户回款明细", "客户/日期", "条明细", columns(column("receipt_date", "回款日期", 120), column("customer_name", "客户名称", 180), column("receipt_amount", "回款金额", 130, "right"), column("receipt_count", "回款笔数", 100, "right")))), "customer_trend");
        put(values, definition("monthly_cutoff", "月度经营快照", "订单与回款沿截止周期；项目和客户成本按所选日期所在自然月的当前有效金额统计。各分区独立筛选，不应相加。", "个指标",
                section("截止日经营指标", "截止日", "个指标", columns(column("biz_date", "截止日", 120), column("period_start", "期间开始", 120), column("period_end", "期间结束", 120), column("metric_name", "经营指标", 170), column("metric_value", "数值", 130, "right"), column("metric_unit", "单位", 80), column("reconstruction_mode", "统计口径", 190))),
                section("自然月成本合计", "自然月成本", "个指标", columns(column("period_start", "月份开始", 120), column("period_end", "月份结束", 120), column("metric_name", "经营指标", 170), column("amount", "成本金额（元）", 140, "right"))),
                section("按项目查看自然月成本", "项目成本", "个项目", columns(column("project_code", "项目编号", 140), column("project_name", "项目名称", 160), column("customer_name", "当前客户", 150), column("amount", "成本金额（元）", 140, "right"))),
                section("按客户查看自然月成本", "客户成本", "个客户", columns(column("customer_name", "客户名称", 160), column("amount", "成本金额（元）", 140, "right")))), "monthly_cutoff");
        return values;
    }

    private static List<ProjectReportQueryRespVO.ColumnRespVO> quantityColumns(boolean includeOwner) {
        List<ProjectReportQueryRespVO.ColumnRespVO> result = new ArrayList<>();
        if (includeOwner) {
            result.add(column("department_name", "报工部门", 140));
            result.add(column("user_name", "报工人员", 130));
        }
        result.addAll(columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180),
                column("process_code", "工序编码", 130), column("process_name", "工序名称", 150),
                column("target_qty", "工序目标量", 110, "right"),
                column("group_reported_qty", "本组已报量", 110, "right"),
                column("task_reported_qty", "工序累计已报量", 130, "right"),
                column("task_progress_percent", "工序进度", 110, "right"),
                column("report_count", "报工次数", 100, "right"), column("quantity_error", "数量提示", 210)));
        return result;
    }

    private static List<ProjectReportQueryRespVO.ColumnRespVO> projectColumns() {
        return columns(column("project_code", "项目编号", 160), column("project_name", "项目名称", 180),
                column("status", "当前状态", 110), column("progress_percent", "当前进度", 110, "right"),
                column("plan_finish_date", "计划完成日", 120));
    }

    private static Definition definition(String code, String name, String description, String totalLabel,
                                         SectionDefinition... sections) {
        return new Definition(code, name, description, totalLabel, Arrays.asList(sections));
    }

    private static SectionDefinition section(String title, String dimension, String totalUnit,
                                             List<ProjectReportQueryRespVO.ColumnRespVO> columns) {
        return new SectionDefinition(title, dimension, totalUnit, columns);
    }

    private static List<ProjectReportQueryRespVO.ColumnRespVO> columns(
            ProjectReportQueryRespVO.ColumnRespVO... columns) {
        return Arrays.asList(columns);
    }

    private static ProjectReportQueryRespVO.ColumnRespVO column(String field, String title, int width) {
        return column(field, title, width, "left");
    }

    private static ProjectReportQueryRespVO.ColumnRespVO column(String field, String title, int width, String align) {
        return new ProjectReportQueryRespVO.ColumnRespVO().setFieldCode(field).setTitle(title).setWidth(width)
                .setAlign(align).setSortable(true).setSummary(false);
    }

    private static void put(Map<String, Definition> values, Definition definition, String... codes) {
        for (String code : codes) {
            values.put(code, definition);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private static final class Definition {
        private final String canonicalCode;
        private final String name;
        private final String description;
        private final String totalLabel;
        private final List<SectionDefinition> sections;

        private Definition(String canonicalCode, String name, String description, String totalLabel,
                           List<SectionDefinition> sections) {
            this.canonicalCode = canonicalCode;
            this.name = name;
            this.description = description;
            this.totalLabel = totalLabel;
            this.sections = sections;
        }
    }

    private static final class SectionDefinition {
        private final String title;
        private final String dimension;
        private final String totalUnit;
        private final List<ProjectReportQueryRespVO.ColumnRespVO> columns;

        private SectionDefinition(String title, String dimension, String totalUnit,
                                  List<ProjectReportQueryRespVO.ColumnRespVO> columns) {
            this.title = title;
            this.dimension = dimension;
            this.totalUnit = totalUnit;
            this.columns = columns;
        }
    }

}
