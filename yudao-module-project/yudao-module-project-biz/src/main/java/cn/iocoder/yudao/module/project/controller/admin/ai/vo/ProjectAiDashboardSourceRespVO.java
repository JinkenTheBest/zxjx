package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project AI dashboard source Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiDashboardSourceRespVO {

    private String id;
    private String findingId;
    private String sourceType;
    private String sourceNo;
    private String projectId;
    private String projectCode;
    private String projectName;
    private String label;
    private String value;
    private LocalDateTime capturedAt;

}
