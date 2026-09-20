package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - Project dashboard AI insights response")
@Data
@Accessors(chain = true)
public class ProjectDashboardAiInsightsRespVO {

    @Schema(description = "Recent AI result count", example = "20")
    private Long totalResultCount;

    @Schema(description = "High risk result count", example = "3")
    private Long highRiskCount;

    @Schema(description = "Medium risk result count", example = "5")
    private Long mediumRiskCount;

    @Schema(description = "Normal risk result count", example = "12")
    private Long normalRiskCount;

    @Schema(description = "Latest AI analysis time")
    private LocalDateTime latestAnalysisTime;

    @Schema(description = "Risk-level distribution")
    private List<RiskDistributionRespVO> riskDistributionList;

    @Schema(description = "Recent AI insight list")
    private List<AiInsightRespVO> insightList;

    @Schema(description = "Risk-level distribution item")
    @Data
    @Accessors(chain = true)
    public static class RiskDistributionRespVO {

        @Schema(description = "Risk level", example = "high")
        private String riskLevel;

        @Schema(description = "Result count", example = "3")
        private Long count;

    }

    @Schema(description = "AI insight item")
    @Data
    @Accessors(chain = true)
    public static class AiInsightRespVO {

        @Schema(description = "AI result ID", example = "1")
        private Long resultId;

        @Schema(description = "AI task ID", example = "10")
        private Long taskId;

        @Schema(description = "Business object type", example = "project")
        private String bizType;

        @Schema(description = "Business object ID", example = "1001")
        private Long bizId;

        @Schema(description = "Risk level", example = "high")
        private String riskLevel;

        @Schema(description = "AI summary")
        private String summary;

        @Schema(description = "Model or rule engine name", example = "rule-engine-v1")
        private String modelName;

        @Schema(description = "AI analysis time")
        private LocalDateTime analysisTime;

        @Schema(description = "Structured AI result")
        private Map<String, Object> resultJson;

        @Schema(description = "Evidence data")
        private Map<String, Object> evidenceJson;

    }

}
