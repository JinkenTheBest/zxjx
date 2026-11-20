package cn.iocoder.yudao.module.project.service.report;

import cn.idev.excel.FastExcelFactory;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Writes exactly the rows and order returned by the report query path.
 */
@Component
public class ProjectReportExcelWriter {

    private static final String SHEET_NAME = "数据";

    public void write(HttpServletResponse response, ProjectReportQueryRespVO result,
                      ProjectReportExportReqVO criteria) throws IOException {
        List<List<String>> head = buildHead(result);
        List<List<Object>> data = buildData(result, criteria);
        String filename = safeFilename(result.getReportName()) + ".xlsx";
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(filename));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8");
        FastExcelFactory.write(response.getOutputStream())
                .head(head)
                .autoCloseStream(false)
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy())
                .sheet(SHEET_NAME)
                .doWrite(data);
    }

    private List<List<String>> buildHead(ProjectReportQueryRespVO result) {
        List<List<String>> head = new ArrayList<>();
        head.add(Collections.singletonList("报表名称"));
        head.add(Collections.singletonList("筛选条件"));
        head.add(Collections.singletonList("分组条件"));
        head.add(Collections.singletonList("排序条件"));
        head.add(Collections.singletonList("统计截止日"));
        head.add(Collections.singletonList("数据分区"));
        for (ProjectReportQueryRespVO.ColumnRespVO column : exportColumns(result)) {
            head.add(Collections.singletonList(column.getTitle()));
        }
        return head;
    }

    private List<List<Object>> buildData(ProjectReportQueryRespVO result, ProjectReportExportReqVO criteria) {
        List<ProjectReportQueryRespVO.ColumnRespVO> columns = exportColumns(result);
        List<Map<String, Object>> rows = exportRows(result);
        if (rows.isEmpty()) {
            rows = Collections.singletonList(Collections.emptyMap());
        }
        String filters = formatFilters(criteria.getFilters());
        if (criteria.getStartMonth() != null && !criteria.getStartMonth().trim().isEmpty()) {
            filters = "统计月份：" + criteria.getStartMonth() + "至" + criteria.getEndMonth() + "；" + filters;
        }
        final String filterText = filters;
        String groups = join(criteria.getGroupBy());
        String sorts = formatSorts(criteria.getSorts());
        return rows.stream().map(row -> {
            List<Object> values = new ArrayList<>();
            values.add(result.getReportName());
            values.add(filterText);
            values.add(groups);
            values.add(sorts);
            values.add(criteria.getAsOfDate());
            values.add(row.get("_section"));
            columns.forEach(column -> values.add(displayValue(result.getReportCode(), row, column.getFieldCode())));
            return values;
        }).collect(Collectors.toList());
    }

    private List<ProjectReportQueryRespVO.ColumnRespVO> exportColumns(ProjectReportQueryRespVO result) {
        if (result.getSections() == null || result.getSections().isEmpty()) {
            return result.getColumns();
        }
        Map<String, ProjectReportQueryRespVO.ColumnRespVO> columns = new java.util.LinkedHashMap<>();
        result.getSections().forEach(section -> section.getColumns().forEach(
                column -> columns.putIfAbsent(column.getFieldCode(), column)));
        return new ArrayList<>(columns.values());
    }

    private List<Map<String, Object>> exportRows(ProjectReportQueryRespVO result) {
        if (result.getSections() == null || result.getSections().isEmpty()) {
            if (result.getRows() == null) {
                return Collections.emptyList();
            }
            return result.getRows().stream().map(row -> {
                Map<String, Object> exportRow = new java.util.LinkedHashMap<>(row);
                exportRow.put("_section", "分组结果");
                return exportRow;
            }).collect(Collectors.toList());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        result.getSections().forEach(section -> section.getRows().forEach(row -> {
            Map<String, Object> exportRow = new java.util.LinkedHashMap<>(row);
            exportRow.put("_section", section.getTitle());
            rows.add(exportRow);
        }));
        return rows;
    }

    private String formatFilters(List<ProjectReportQueryReqVO.FilterReqVO> filters) {
        if (filters == null || filters.isEmpty()) {
            return "无";
        }
        return filters.stream()
                .map(filter -> filter.getFieldCode() + " " + filter.getOperator() + " " + String.valueOf(filter.getValue()))
                .collect(Collectors.joining("；"));
    }

    private String formatSorts(List<ProjectReportQueryReqVO.SortReqVO> sorts) {
        if (sorts == null || sorts.isEmpty()) {
            return "默认顺序";
        }
        return sorts.stream().map(sort -> sort.getFieldCode() + " " + sort.getOrder())
                .collect(Collectors.joining("；"));
    }

    private String join(List<String> values) {
        return values == null || values.isEmpty() ? "不分组" : String.join("、", values);
    }

    private Object displayValue(String reportCode, Map<String, Object> row, String field) {
        Object value = row.get(field);
        if ("profit_rate".equals(field) && row.containsKey(field)
                && "profit_rank".equals(ProjectReportReceiptClosure.normalizeCode(reportCode))) {
            return ProjectReportPresentationRegistry.formatProfitRate(value == null ? null : new BigDecimal(String.valueOf(value)));
        }
        if (value == null) return null;
        String dimension = String.valueOf(row.get("dimension"));
        String code = reportCode == null ? "" : reportCode.replace('-', '_');
        if ("item_name".equals(field) && row.get("itemDimensions") instanceof List) {
            List<?> dimensions = ((List<?>) row.get("itemDimensions")).stream().distinct().collect(Collectors.toList());
            if (!dimensions.isEmpty()) {
                List<String> labels = new ArrayList<>();
                for (Object item : dimensions) {
                    Map<String,Object> entry = new java.util.LinkedHashMap<>(row);
                    entry.remove("itemDimensions"); entry.put("dimension",item);
                    labels.add(String.valueOf(displayValue(reportCode, entry, field))
                            + (dimensions.size() > 1 ? "（" + item + "）" : ""));
                }
                return String.join(" / ", labels);
            }
        }
        boolean type = "cost_type".equals(field) || ("item_name".equals(field)
                && ("成本类型".equals(dimension) || "费用类型".equals(dimension)
                        || ("expense".equals(code) && row.get("dimension") == null)));
        boolean source = "source_type".equals(field) || ("item_name".equals(field) && "来源类型".equals(dimension));
        if (type) {
            switch (String.valueOf(value)) {
                case "purchase": return "采购";
                case "material": return "材料";
                case "labor": return "人工";
                case "freight": return "运费";
                case "manufacturing": return "制造费用";
                case "social_insurance": return "五险一金";
                case "rework": return "返工";
                case "outsourcing": return "外协";
                case "expense": return "费用";
                case "service": return "服务";
                case "loss": return "损耗";
                case "adjustment": return "调整";
                case "outsourcing_service": return "外协服务费";
                case "outsourcing_loss": return "外协损耗";
                case "outsourcing_adjustment": return "外协调整";
                case "other": return "其他";
                default: return value;
            }
        }
        if (source) {
            switch (String.valueOf(value)) {
                case "project_purchase_inbound": return "采购入库";
                case "project_purchase_inbound_reverse": return "采购入库冲销";
                case "cost_apply": return "费用申请";
                case "material_requisition": return "领料申请";
                case "rework_record": return "返工记录";
                case "process_initial_labor": return "工序初始工费";
                case "process_dispatch_labor": return "工序追加工费";
                case "monthly_manufacturing_allocation": return "制造费用分摊";
                case "monthly_social_insurance_allocation": return "五险一金分摊";
                case "repair_labor": return "维修普通工费";
                case "freight_allocation": return "运费分配";
                case "rework_labor": return "返工工费";
                case "work_report": return "报工";
                case "outsourcing_reconciliation": return "外协对账";
                case "outsourcing_reconciliation_reverse": return "外协对账冲销";
                default: return value;
            }
        }
        return value;
    }

    private String safeFilename(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "项目报表";
        }
        return value.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

}
