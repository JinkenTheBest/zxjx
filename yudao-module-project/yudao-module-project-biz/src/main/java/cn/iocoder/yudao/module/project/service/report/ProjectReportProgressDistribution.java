package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** 从筛选后仍可见的项目明细计算状态和验收进度分布。 */
final class ProjectReportProgressDistribution {

    static final List<String> DETAIL_FIELDS = Collections.unmodifiableList(Arrays.asList(
            "project_code", "project_name", "status", "progress_percent", "plan_finish_date"));
    private static final List<String> BUCKET_LABELS = Arrays.asList("0-25", "25-50", "50-75", "75-100", "100");
    private static final BigDecimal COMPLETE = BigDecimal.valueOf(100);
    private static final int BUCKET_WIDTH = 25;

    private ProjectReportProgressDistribution() {
    }

    static List<ProjectReportExportRowRespVO> rebuild(List<ProjectReportExportRowRespVO> filteredRows) {
        List<ProjectReportExportRowRespVO> projects = filteredRows.stream()
                .filter(row -> "项目".equals(row.getDimension()))
                .collect(Collectors.toCollection(ArrayList::new));
        if (projects.isEmpty()) {
            return projects;
        }

        Map<String, Long> statuses = new TreeMap<>();
        long[] progressCounts = new long[BUCKET_LABELS.size()];
        for (ProjectReportExportRowRespVO project : projects) {
            statuses.merge(Objects.toString(project.getAttributes().get("status"), "未知状态"), 1L, Long::sum);
            BigDecimal progress = (BigDecimal) project.getAttributes().get("progress_percent");
            if (progress != null && progress.signum() >= 0) {
                int bucket = progress.compareTo(COMPLETE) >= 0 ? BUCKET_LABELS.size() - 1 : progress.intValue() / BUCKET_WIDTH;
                progressCounts[bucket]++;
            }
        }
        statuses.forEach((status, count) -> {
            ProjectReportExportRowRespVO row = distributionRow("项目状态", status, count);
            row.getAttributes().put("status", status);
            projects.add(row);
        });
        for (int index = 0; index < BUCKET_LABELS.size(); index++) {
            projects.add(distributionRow("进度区间", BUCKET_LABELS.get(index), progressCounts[index]));
        }
        return projects;
    }

    private static ProjectReportExportRowRespVO distributionRow(String dimension, String label, long count) {
        ProjectReportExportRowRespVO row = new ProjectReportExportRowRespVO().setReportName("项目进度")
                .setDimension(dimension).setItemName(label).setMetricName("项目数量").setMetricValue(String.valueOf(count));
        row.getAttributes().put("project_count", count);
        return row;
    }
}
