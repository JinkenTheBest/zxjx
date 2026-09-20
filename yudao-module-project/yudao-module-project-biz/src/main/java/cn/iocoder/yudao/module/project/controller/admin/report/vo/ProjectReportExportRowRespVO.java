package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import cn.idev.excel.annotation.ExcelIgnore;
import cn.idev.excel.annotation.ExcelProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Schema(description = "Admin - Project report export row")
@Data
@Accessors(chain = true)
public class ProjectReportExportRowRespVO {

    @ExcelProperty("报表名称")
    @Schema(description = "Report name", example = "费用统计")
    private String reportName;

    @ExcelProperty("维度")
    @Schema(description = "Dimension", example = "项目")
    private String dimension;

    @ExcelProperty("项目编号")
    @Schema(description = "Project code", example = "PJ-2026-001")
    private String projectCode;

    @ExcelProperty("项目名称")
    @Schema(description = "Project name", example = "Hydraulic support overhaul")
    private String projectName;

    @ExcelProperty("项目日期")
    @Schema(description = "Business date")
    private LocalDate bizDate;

    @ExcelProperty("项目")
    @Schema(description = "Item name", example = "labor")
    private String itemName;

    @ExcelProperty("指标")
    @Schema(description = "Metric name", example = "费用金额")
    private String metricName;

    @ExcelProperty("数值")
    @Schema(description = "Metric value", example = "150.00")
    private String metricValue;

    @ExcelProperty("单位")
    @Schema(description = "Metric unit", example = "元")
    private String metricUnit;

    @ExcelProperty("备注")
    @Schema(description = "Remark")
    private String remark;

    @ExcelIgnore
    @Schema(description = "Structured report fields used by query and presentation")
    private Map<String, Object> attributes = new LinkedHashMap<>();

}
