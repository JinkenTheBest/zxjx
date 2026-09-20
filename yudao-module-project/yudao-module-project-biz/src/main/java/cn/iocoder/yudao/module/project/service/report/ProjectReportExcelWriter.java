package cn.iocoder.yudao.module.project.service.report;

import cn.idev.excel.FastExcelFactory;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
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
        FastExcelFactory.write(response.getOutputStream())
                .head(head)
                .autoCloseStream(false)
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy())
                .sheet(SHEET_NAME)
                .doWrite(data);
        String filename = safeFilename(result.getReportName()) + ".xlsx";
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(filename));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8");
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
        String groups = join(criteria.getGroupBy());
        String sorts = formatSorts(criteria.getSorts());
        return rows.stream().map(row -> {
            List<Object> values = new ArrayList<>();
            values.add(result.getReportName());
            values.add(filters);
            values.add(groups);
            values.add(sorts);
            values.add(criteria.getAsOfDate());
            values.add(row.get("_section"));
            columns.forEach(column -> values.add(row.get(column.getFieldCode())));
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

    private String safeFilename(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "项目报表";
        }
        return value.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

}
