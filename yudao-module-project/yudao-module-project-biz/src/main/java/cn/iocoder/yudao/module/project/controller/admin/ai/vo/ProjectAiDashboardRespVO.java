package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - Project AI dashboard Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiDashboardRespVO {

    @Schema(description = "Snapshot run ID", example = "9007199254740993")
    private String runId;

    @Schema(description = "Dashboard status", example = "success")
    private String status;

    @Schema(description = "Snapshot generation time")
    private LocalDateTime generatedAt;

    @Schema(description = "Human-readable data scope")
    private String scopeLabel;

    @Schema(description = "Rule versions captured by the snapshot")
    private Map<String, String> ruleVersions = new LinkedHashMap<>();

    @Schema(description = "Fixed, sanitized failure marker")
    private String errorMessage;

    @Schema(description = "Five fixed dashboard sections")
    private List<Section> sections = new ArrayList<>();

    @Data
    @Accessors(chain = true)
    public static class Section {

        private String key;
        private String title;
        private String status;
        private String summary;
        private List<Metric> metrics = new ArrayList<>();
        private List<Finding> findings = new ArrayList<>();
        private Integer sourceCount = 0;
    }

    @Data
    @Accessors(chain = true)
    public static class Metric {

        private String label;
        private String value;
    }

    @Data
    @Accessors(chain = true)
    public static class Finding {

        private String id;
        private String title;
        private String detail;
        private String level;
        private List<Metric> metrics = new ArrayList<>();
        private Integer sourceCount = 0;
    }

}
