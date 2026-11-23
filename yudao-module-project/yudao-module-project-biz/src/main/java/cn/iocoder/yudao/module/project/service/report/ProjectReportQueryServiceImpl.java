package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_COLUMN_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_CONDITION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_FIELD_UNSUPPORTED;

@Service
@Validated
public class ProjectReportQueryServiceImpl implements ProjectReportQueryService {

    private static final String REPORT_SCENE = "report";
    private static final Map<String, Function<ProjectReportExportRowRespVO, Object>> ROW_FIELD_READERS =
            buildRowFieldReaders();
    private static final Map<String, String> ROW_FIELD_CANONICAL_NAMES = buildRowFieldCanonicalNames();
    private static final Set<String> SUMMARY_FIELD_CANONICAL_NAMES = buildSummaryFieldCanonicalNames();
    private static final Set<String> ATTRIBUTE_FIELD_NAMES = buildAttributeFieldNames();

    @Resource
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Resource
    private ProjectListColumnDefMapper projectListColumnDefMapper;
    @Resource
    private ProjectReportExportService projectReportExportService;
    @Resource
    private ProjectReportPresentationRegistry projectReportPresentationRegistry;

    @Override
    public ProjectReportQueryRespVO queryReport(ProjectReportQueryReqVO reqVO) {
        ProjectReportReceiptClosure.requireAvailable(reqVO.getReportCode());
        ProjectListViewDefDO reportDef = validateReportDef(reqVO.getReportCode());
        ProjectReportReceiptClosure.requireAvailable(reportDef.getViewCode());
        rejectDeferredCapabilities(reqVO);
        ProjectReportMonthRange.of(reqVO.getReportCode(), reqVO.getStartMonth(), reqVO.getEndMonth());

        List<ProjectListColumnDefDO> visibleColumns = projectListColumnDefMapper.selectListByViewId(reportDef.getId())
                .stream()
                .filter(column -> Boolean.TRUE.equals(column.getVisible()))
                .filter(column -> !ProjectReportReceiptClosure.isClosedField(column.getFieldCode()))
                .collect(Collectors.toList());
        if (visibleColumns.isEmpty()) {
            throw exception(REPORT_QUERY_COLUMN_EMPTY);
        }
        visibleColumns.forEach(column -> validateFieldSupported(column.getFieldCode()));
        List<String> groupBy = emptyFieldsIfNull(reqVO.getGroupBy());
        groupBy.forEach(this::validateFieldSupported);
        if (reqVO.getFilters() != null) {
            reqVO.getFilters().forEach(filter -> validateFieldSupported(filter.getFieldCode()));
        }
        if (reqVO.getSorts() != null) {
            reqVO.getSorts().forEach(sort -> validateFieldSupported(sort.getFieldCode()));
        }
        boolean detailReport = isDetailReport(reqVO.getReportCode());
        List<ProjectListColumnDefDO> outputColumns = groupBy.isEmpty() || detailReport ? visibleColumns
                : resolveGroupedColumns(visibleColumns, groupBy);

        String reportCode = ProjectReportReceiptClosure.normalizeCode(reqVO.getReportCode());
        List<ProjectReportQueryReqVO.FilterReqVO> filters = emptyIfNull(reqVO.getFilters());
        ProjectReportExportReqVO exportReq = new ProjectReportExportReqVO().setReportCode(reqVO.getReportCode())
                .setAsOfDate(reqVO.getAsOfDate()).setProjectId(reqVO.getProjectId())
                .setStartMonth(reqVO.getStartMonth()).setEndMonth(reqVO.getEndMonth());
        List<ProjectReportQueryReqVO.FilterReqVO> materialFilters = "material".equals(reportCode)
                ? filters.stream().filter(filter -> isMaterialDetailFilter(filter.getFieldCode())).collect(Collectors.toList())
                : Collections.emptyList();
        ProjectReportExportResult exportResult;
        if (materialFilters.isEmpty()) {
            exportResult = projectReportExportService.exportReport(exportReq);
        } else {
            exportResult = projectReportExportService.exportMaterialReport(exportReq, (project, material) -> {
                Map<String, Object> attributes = new HashMap<>();
                attributes.put("material_code", material == null ? null : material.getMaterialCode());
                attributes.put("material_name", material == null ? null : material.getMaterialName());
                ProjectReportExportRowRespVO row = new ProjectReportExportRowRespVO()
                        .setProjectCode(project == null ? null : project.getProjectCode())
                        .setProjectName(project == null ? null : project.getProjectName())
                        .setAttributes(attributes);
                return materialFilters.stream().allMatch(filter -> value(row, filter.getFieldCode()) != null
                        && matches(row, filter));
            });
            filters = filters.stream().filter(filter -> !isMaterialDetailFilter(filter.getFieldCode()))
                    .collect(Collectors.toList());
        }
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>(emptyIfNull(exportResult.getRows()));
        if ("expense".equals(reportCode) && filters.stream()
                .anyMatch(filter -> "cost_type".equals(canonicalField(filter.getFieldCode())))) {
            // 按项目聚合的行没有费用类型，不能参与费用类型的等值或不等值比较。
            rows.removeIf(row -> !"费用类型".equals(row.getDimension()));
        }
        rows = applyFilters(rows, filters);

        boolean includeItemDimensions = "cost_structure".equals(reqVO.getReportCode().trim()
                .toLowerCase(Locale.ROOT).replace('-', '_'));
        List<Map<String, Object>> projectedRows;
        if (groupBy.isEmpty() || detailReport) {
            applySorts(rows, reqVO.getSorts());
            // 明细报表按所选字段排列，保留不同工序、项目及客户的原始粒度。
            if (detailReport && !groupBy.isEmpty()) {
                Comparator<ProjectReportExportRowRespVO> groupOrder = null;
                for (String field : groupBy) {
                    Comparator<ProjectReportExportRowRespVO> next = (left, right) -> compareValues(value(left, field), value(right, field));
                    groupOrder = groupOrder == null ? next : groupOrder.thenComparing(next);
                }
                rows.sort(groupOrder);
            }
            projectedRows = rows.stream()
                    .map(row -> projectRow(row, visibleColumns, includeItemDimensions))
                    .collect(Collectors.toList());
        } else {
            projectedRows = groupRows(rows, groupBy, outputColumns, includeItemDimensions);
            applyMapSorts(projectedRows, reqVO.getSorts(), outputColumns);
        }

        ProjectReportQueryRespVO response = new ProjectReportQueryRespVO()
                .setReportCode(reportDef.getViewCode())
                .setReportName(reportDef.getViewName())
                .setColumns(outputColumns.stream().map(column -> toColumnRespVO(column, reqVO.getReportCode())).collect(Collectors.toList()))
                .setRows(projectedRows)
                .setTotal((long) projectedRows.size());
        List<ProjectReportExportRowRespVO> presentationRows = rows;
        if ("project_progress".equals(reportCode) && filters.stream().anyMatch(filter ->
                ProjectReportProgressDistribution.DETAIL_FIELDS.contains(canonicalField(filter.getFieldCode())))) {
            presentationRows = ProjectReportProgressDistribution.rebuild(rows);
        }
        projectReportPresentationRegistry.decorate(reqVO.getReportCode(), response, presentationRows, !groupBy.isEmpty());
        return response;
    }

    private boolean isDetailReport(String reportCode) {
        String code = reportCode.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return "work_hours".equals(code) || "capacity_stats".equals(code) || "monthly_cutoff".equals(code);
    }

    private boolean isMaterialDetailFilter(String fieldCode) {
        String field = canonicalField(fieldCode);
        return "project_code".equals(field) || "project_name".equals(field)
                || "material_code".equals(field) || "material_name".equals(field);
    }

    private ProjectListViewDefDO validateReportDef(String reportCode) {
        ProjectListViewDefDO reportDef = projectListViewDefMapper.selectByViewCode(reportCode);
        if (reportDef == null || !REPORT_SCENE.equals(reportDef.getScene())) {
            throw exception(REPORT_QUERY_DEF_NOT_EXISTS);
        }
        return reportDef;
    }

    private void rejectDeferredCapabilities(ProjectReportQueryReqVO reqVO) {
        if (Boolean.TRUE.equals(reqVO.getAiAnalyze())) {
            throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
    }

    private List<ProjectReportExportRowRespVO> applyFilters(List<ProjectReportExportRowRespVO> rows,
                                                            List<ProjectReportQueryReqVO.FilterReqVO> filters) {
        if (filters == null || filters.isEmpty()) {
            return rows;
        }
        return rows.stream()
                .filter(row -> matchesAll(row, filters))
                .collect(Collectors.toList());
    }

    private boolean matchesAll(ProjectReportExportRowRespVO row, List<ProjectReportQueryReqVO.FilterReqVO> filters) {
        for (ProjectReportQueryReqVO.FilterReqVO filter : filters) {
            if (!matches(row, filter)) {
                return false;
            }
        }
        return true;
    }

    private boolean matches(ProjectReportExportRowRespVO row, ProjectReportQueryReqVO.FilterReqVO filter) {
        Object actual = value(row, filter.getFieldCode());
        Object expected = filter.getValue();
        String operator = filter.getOperator().trim().toLowerCase(Locale.ROOT);
        // 零项目金额的毛利率无定义，只有显式的空值等值条件可以匹配它。
        boolean undefinedProfitRate = actual == null && "profit_rate".equals(filter.getFieldCode());
        switch (operator) {
            case "=":
            case "eq":
                return (!undefinedProfitRate || expected == null) && compareValues(actual, expected) == 0;
            case "!=":
            case "ne":
                return (!undefinedProfitRate || expected == null) && compareValues(actual, expected) != 0;
            case "contains":
                return actual != null && expected != null && String.valueOf(actual).contains(String.valueOf(expected));
            case "between":
                return matchesBetween(actual, expected) && !undefinedProfitRate;
            case ">":
            case "gt":
                return !undefinedProfitRate && compareValues(actual, expected) > 0;
            case ">=":
            case "ge":
                return !undefinedProfitRate && compareValues(actual, expected) >= 0;
            case "<":
            case "lt":
                return !undefinedProfitRate && compareValues(actual, expected) < 0;
            case "<=":
            case "le":
                return !undefinedProfitRate && compareValues(actual, expected) <= 0;
            default:
                throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
    }

    private boolean matchesBetween(Object actual, Object expected) {
        if (!(expected instanceof List) || ((List<?>) expected).size() != 2) {
            throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
        List<?> range = (List<?>) expected;
        return compareValues(actual, range.get(0)) >= 0 && compareValues(actual, range.get(1)) <= 0;
    }

    private void applySorts(List<ProjectReportExportRowRespVO> rows, List<ProjectReportQueryReqVO.SortReqVO> sorts) {
        Comparator<ProjectReportExportRowRespVO> comparator = null;
        for (ProjectReportQueryReqVO.SortReqVO sort : sorts == null ? Collections.<ProjectReportQueryReqVO.SortReqVO>emptyList() : sorts) {
            Comparator<ProjectReportExportRowRespVO> current =
                    (left, right) -> compareValues(value(left, sort.getFieldCode()), value(right, sort.getFieldCode()));
            String order = sort.getOrder().trim().toLowerCase(Locale.ROOT);
            if ("desc".equals(order)) {
                current = current.reversed();
            } else if (!"asc".equals(order)) {
                throw exception(REPORT_QUERY_CONDITION_INVALID);
            }
            comparator = comparator == null ? current : comparator.thenComparing(current);
        }
        Comparator<ProjectReportExportRowRespVO> stableOrder = Comparator
                .comparing(ProjectReportExportRowRespVO::getProjectCode,
                        Comparator.nullsFirst(String::compareTo))
                .thenComparing(ProjectReportExportRowRespVO::getItemName,
                        Comparator.nullsFirst(String::compareTo))
                .thenComparing(ProjectReportExportRowRespVO::getBizDate,
                        Comparator.nullsFirst(LocalDate::compareTo))
                .thenComparing(ProjectReportExportRowRespVO::getDimension,
                        Comparator.nullsFirst(String::compareTo));
        comparator = comparator == null ? stableOrder : comparator.thenComparing(stableOrder);
        rows.sort(comparator);
    }

    private void applyMapSorts(List<Map<String, Object>> rows, List<ProjectReportQueryReqVO.SortReqVO> sorts,
                               List<ProjectListColumnDefDO> columns) {
        if (sorts == null || sorts.isEmpty()) {
            return;
        }
        Comparator<Map<String, Object>> comparator = null;
        for (ProjectReportQueryReqVO.SortReqVO sort : sorts) {
            String outputFieldCode = resolveOutputFieldCode(sort.getFieldCode(), columns);
            Comparator<Map<String, Object>> current =
                    (left, right) -> compareValues(left.get(outputFieldCode), right.get(outputFieldCode));
            String order = sort.getOrder().trim().toLowerCase(Locale.ROOT);
            if ("desc".equals(order)) {
                current = current.reversed();
            } else if (!"asc".equals(order)) {
                throw exception(REPORT_QUERY_CONDITION_INVALID);
            }
            comparator = comparator == null ? current : comparator.thenComparing(current);
        }
        rows.sort(comparator);
    }

    private List<ProjectListColumnDefDO> resolveGroupedColumns(List<ProjectListColumnDefDO> visibleColumns,
                                                               List<String> groupBy) {
        List<ProjectListColumnDefDO> outputColumns = visibleColumns.stream()
                .filter(column -> containsField(groupBy, column.getFieldCode()) || Boolean.TRUE.equals(column.getSummary()))
                .collect(Collectors.toList());
        for (String groupField : groupBy) {
            resolveOutputFieldCode(groupField, outputColumns);
        }
        outputColumns.stream()
                .filter(column -> Boolean.TRUE.equals(column.getSummary()))
                .forEach(this::validateSummaryField);
        boolean hasSummaryColumn = outputColumns.stream().anyMatch(column -> Boolean.TRUE.equals(column.getSummary()));
        if (!hasSummaryColumn) {
            throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
        return outputColumns;
    }

    private List<Map<String, Object>> groupRows(List<ProjectReportExportRowRespVO> rows, List<String> groupBy,
                                                List<ProjectListColumnDefDO> columns, boolean includeItemDimensions) {
        List<ProjectListColumnDefDO> summaryColumns = columns.stream()
                .filter(column -> Boolean.TRUE.equals(column.getSummary()))
                .collect(Collectors.toList());
        Map<List<Object>, Map<String, Object>> groupedRows = new LinkedHashMap<>();
        for (ProjectReportExportRowRespVO row : rows) {
            List<Object> groupKey = groupBy.stream()
                    .map(field -> value(row, field))
                    .collect(Collectors.toList());
            Map<String, Object> groupedRow = groupedRows.computeIfAbsent(groupKey,
                    key -> newGroupedRow(row, groupBy, columns, summaryColumns));
            if (includeItemDimensions) appendItemDimension(groupedRow, row);
            for (ProjectListColumnDefDO summaryColumn : summaryColumns) {
                BigDecimal current = toSummaryBigDecimal(groupedRow.get(summaryColumn.getFieldCode()));
                BigDecimal increment = toSummaryBigDecimal(value(row, summaryColumn.getFieldCode()));
                groupedRow.put(summaryColumn.getFieldCode(), current.add(increment).toPlainString());
            }
        }
        return new ArrayList<>(groupedRows.values());
    }

    private Map<String, Object> newGroupedRow(ProjectReportExportRowRespVO row, List<String> groupBy,
                                              List<ProjectListColumnDefDO> columns,
                                              List<ProjectListColumnDefDO> summaryColumns) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (String groupField : groupBy) {
            values.put(resolveOutputFieldCode(groupField, columns), value(row, groupField));
        }
        summaryColumns.forEach(column -> values.put(column.getFieldCode(), BigDecimal.ZERO.toPlainString()));
        return values;
    }

    private Map<String, Object> projectRow(ProjectReportExportRowRespVO row, List<ProjectListColumnDefDO> columns,
                                           boolean includeItemDimensions) {
        Map<String, Object> values = new LinkedHashMap<>();
        columns.forEach(column -> values.put(column.getFieldCode(), value(row, column.getFieldCode())));
        if (row.getAttributes() != null) {
            row.getAttributes().forEach((field, attribute) -> {
                if (!ProjectReportReceiptClosure.isClosedField(field)) values.put(field, attribute);
            });
        }
        if (includeItemDimensions) appendItemDimension(values, row);
        return values;
    }

    // 展示元数据不参与分组键、统计或列配置，避免把同名自由费用类型误当来源码。
    @SuppressWarnings("unchecked")
    private void appendItemDimension(Map<String, Object> values, ProjectReportExportRowRespVO row) {
        if ((!values.containsKey("item_name") && !values.containsKey("itemName")) || row.getDimension() == null) return;
        List<String> dimensions = (List<String>) values.computeIfAbsent("itemDimensions", key -> new ArrayList<String>());
        if (!dimensions.contains(row.getDimension())) dimensions.add(row.getDimension());
    }

    private ProjectReportQueryRespVO.ColumnRespVO toColumnRespVO(ProjectListColumnDefDO column, String reportCode) {
        String title = column.getTitle();
        if ("profit_rank".equals(ProjectReportReceiptClosure.normalizeCode(reportCode))) {
            if ("contract_amount".equals(column.getFieldCode())) title = "项目金额";
            if ("profit_amount".equals(column.getFieldCode())) title = "项目利润";
            if ("profit_rate".equals(column.getFieldCode())) title = "毛利率";
        }
        return new ProjectReportQueryRespVO.ColumnRespVO()
                .setFieldCode(column.getFieldCode())
                .setTitle(title)
                .setWidth(column.getWidth())
                .setFixed(column.getFixed())
                .setAlign(column.getAlign())
                .setSortable(column.getSortable())
                .setSummary(column.getSummary());
    }

    private Object value(ProjectReportExportRowRespVO row, String fieldCode) {
        Function<ProjectReportExportRowRespVO, Object> reader = ROW_FIELD_READERS.get(fieldCode);
        if (reader != null) {
            return reader.apply(row);
        }
        if (ATTRIBUTE_FIELD_NAMES.contains(fieldCode) && row.getAttributes() != null) {
            return row.getAttributes().get(fieldCode);
        }
        throw exception(REPORT_QUERY_FIELD_UNSUPPORTED);
    }

    private void validateFieldSupported(String fieldCode) {
        canonicalField(fieldCode);
    }

    private int compareValues(Object left, Object right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }
        BigDecimal leftNumber = toBigDecimal(left);
        BigDecimal rightNumber = toBigDecimal(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber);
        }
        LocalDate leftDate = toLocalDate(left);
        LocalDate rightDate = toLocalDate(right);
        if (leftDate != null && rightDate != null) {
            return leftDate.compareTo(rightDate);
        }
        return String.valueOf(left).compareTo(String.valueOf(right));
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            return new BigDecimal(String.valueOf(value));
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal toSummaryBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal number = toBigDecimal(value);
        if (number == null) {
            throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
        return number;
    }

    private LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate) {
            return (LocalDate) value;
        }
        try {
            return LocalDate.parse(String.valueOf(value));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private <T> List<T> emptyIfNull(List<T> rows) {
        return rows == null ? Collections.emptyList() : rows;
    }

    private List<String> emptyFieldsIfNull(List<String> fields) {
        return fields == null ? Collections.emptyList() : fields;
    }

    private boolean containsField(List<String> fields, String fieldCode) {
        return fields.stream().anyMatch(field -> sameField(field, fieldCode));
    }

    private boolean sameField(String left, String right) {
        return canonicalField(left).equals(canonicalField(right));
    }

    private String resolveOutputFieldCode(String fieldCode, List<ProjectListColumnDefDO> columns) {
        validateFieldSupported(fieldCode);
        return columns.stream()
                .filter(column -> sameField(fieldCode, column.getFieldCode()))
                .map(ProjectListColumnDefDO::getFieldCode)
                .findFirst()
                .orElseThrow(() -> exception(REPORT_QUERY_CONDITION_INVALID));
    }

    private String canonicalField(String fieldCode) {
        String canonicalField = ROW_FIELD_CANONICAL_NAMES.get(fieldCode);
        if (canonicalField == null && ATTRIBUTE_FIELD_NAMES.contains(fieldCode)) {
            return fieldCode;
        }
        if (canonicalField == null) {
            throw exception(REPORT_QUERY_FIELD_UNSUPPORTED);
        }
        return canonicalField;
    }

    private void validateSummaryField(ProjectListColumnDefDO column) {
        if (!SUMMARY_FIELD_CANONICAL_NAMES.contains(canonicalField(column.getFieldCode()))) {
            throw exception(REPORT_QUERY_CONDITION_INVALID);
        }
    }

    private static Map<String, Function<ProjectReportExportRowRespVO, Object>> buildRowFieldReaders() {
        Map<String, Function<ProjectReportExportRowRespVO, Object>> readers = new HashMap<>();
        put(readers, "report_name", "reportName", ProjectReportExportRowRespVO::getReportName);
        put(readers, "dimension", "dimension", ProjectReportExportRowRespVO::getDimension);
        put(readers, "project_code", "projectCode", ProjectReportExportRowRespVO::getProjectCode);
        put(readers, "project_name", "projectName", ProjectReportExportRowRespVO::getProjectName);
        put(readers, "biz_date", "bizDate", ProjectReportExportRowRespVO::getBizDate);
        put(readers, "item_name", "itemName", ProjectReportExportRowRespVO::getItemName);
        put(readers, "metric_name", "metricName", ProjectReportExportRowRespVO::getMetricName);
        put(readers, "metric_value", "metricValue", ProjectReportExportRowRespVO::getMetricValue);
        put(readers, "metric_unit", "metricUnit", ProjectReportExportRowRespVO::getMetricUnit);
        put(readers, "remark", "remark", ProjectReportExportRowRespVO::getRemark);
        return readers;
    }

    private static Map<String, String> buildRowFieldCanonicalNames() {
        Map<String, String> names = new HashMap<>();
        put(names, "report_name", "report_name", "reportName");
        put(names, "dimension", "dimension", "dimension");
        put(names, "project_code", "project_code", "projectCode");
        put(names, "project_name", "project_name", "projectName");
        put(names, "biz_date", "biz_date", "bizDate");
        put(names, "item_name", "item_name", "itemName");
        put(names, "metric_name", "metric_name", "metricName");
        put(names, "metric_value", "metric_value", "metricValue");
        put(names, "metric_unit", "metric_unit", "metricUnit");
        put(names, "remark", "remark", "remark");
        return names;
    }

    private static Set<String> buildSummaryFieldCanonicalNames() {
        Set<String> names = new HashSet<>();
        names.add("metric_value");
        return names;
    }

    private static Set<String> buildAttributeFieldNames() {
        Set<String> names = new HashSet<>();
        Collections.addAll(names,
                "status", "progress_percent", "plan_finish_date", "project_count", "total_project_count",
                "contract_amount", "total_cost_amount", "profit_amount", "profit_rate",
                "work_hours", "report_count", "department_name", "user_name", "material_code", "material_name",
                "spec_model", "unit", "quantity", "requisition_count", "item_count", "cost_type", "source_type",
                "amount", "apply_count", "ledger_count", "warning_level", "warning_reason", "current_stock",
                "available_stock", "safe_stock", "stock_gap", "overdue_days", "accepted_project_count",
                "reworked_project_count", "rework_rate", "rework_count", "active_count", "completed_count",
                "latest_status", "rework_cost_amount", "process_code", "process_name", "task_count",
                "finished_task_count", "completion_rate", "customer_name", "period_start", "period_end",
                "reconstruction_mode", "order_project_count", "order_amount", "monthly_project_cost",
                "project_id", "process_task_id", "target_qty", "group_reported_qty",
                "task_reported_qty", "task_progress_percent", "quantity_error");
        return names;
    }

    private static void put(Map<String, Function<ProjectReportExportRowRespVO, Object>> readers, String snakeCase,
                            String camelCase, Function<ProjectReportExportRowRespVO, Object> reader) {
        readers.put(snakeCase, reader);
        readers.put(camelCase, reader);
    }

    private static void put(Map<String, String> names, String canonicalName, String snakeCase, String camelCase) {
        names.put(snakeCase, canonicalName);
        names.put(camelCase, canonicalName);
    }

}
