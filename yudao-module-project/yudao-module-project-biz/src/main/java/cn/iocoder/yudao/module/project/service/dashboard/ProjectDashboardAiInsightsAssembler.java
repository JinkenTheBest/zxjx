package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardAiInsightsRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class ProjectDashboardAiInsightsAssembler {

    ProjectDashboardAiInsightsRespVO buildAiInsights(List<ProjectAiAnalysisResultDO> results) {
        return new ProjectDashboardAiInsightsRespVO()
                .setTotalResultCount((long) results.size())
                .setHighRiskCount(countAiResultsByRiskLevel(results, "high"))
                .setMediumRiskCount(countAiResultsByRiskLevel(results, "medium"))
                .setNormalRiskCount(countAiResultsByRiskLevel(results, "normal"))
                .setLatestAnalysisTime(findLatestAnalysisTime(results))
                .setRiskDistributionList(buildRiskDistributionList(results))
                .setInsightList(buildAiInsightList(results));
    }

    private LocalDateTime findLatestAnalysisTime(List<ProjectAiAnalysisResultDO> results) {
        return results.stream()
                .map(ProjectAiAnalysisResultDO::getCreateTime)
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);
    }

    private List<ProjectDashboardAiInsightsRespVO.RiskDistributionRespVO> buildRiskDistributionList(
            List<ProjectAiAnalysisResultDO> results) {
        if (results.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Long> riskCountMap = results.stream()
                .collect(Collectors.groupingBy(result ->
                                ProjectDashboardCommon.defaultRiskLevel(result.getRiskLevel()),
                        TreeMap::new, Collectors.counting()));
        return riskCountMap.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, Long> entry) ->
                                ProjectDashboardCommon.riskLevelRank(entry.getKey()))
                        .thenComparing(Map.Entry::getKey))
                .map(entry -> new ProjectDashboardAiInsightsRespVO.RiskDistributionRespVO()
                        .setRiskLevel(entry.getKey())
                        .setCount(entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardAiInsightsRespVO.AiInsightRespVO> buildAiInsightList(
            List<ProjectAiAnalysisResultDO> results) {
        if (results.isEmpty()) {
            return Collections.emptyList();
        }
        return results.stream()
                .map(result -> new ProjectDashboardAiInsightsRespVO.AiInsightRespVO()
                        .setResultId(result.getId())
                        .setTaskId(result.getTaskId())
                        .setBizType(result.getBizType())
                        .setBizId(result.getBizId())
                        .setRiskLevel(ProjectDashboardCommon.defaultRiskLevel(result.getRiskLevel()))
                        .setSummary(result.getSummary())
                        .setModelName(result.getModelName())
                        .setAnalysisTime(result.getCreateTime())
                        .setResultJson(result.getResultJson())
                        .setEvidenceJson(result.getEvidenceJson()))
                .collect(Collectors.toList());
    }

    private Long countAiResultsByRiskLevel(List<ProjectAiAnalysisResultDO> results, String riskLevel) {
        return results.stream()
                .filter(result -> riskLevel.equals(ProjectDashboardCommon.defaultRiskLevel(result.getRiskLevel())))
                .count();
    }

}
