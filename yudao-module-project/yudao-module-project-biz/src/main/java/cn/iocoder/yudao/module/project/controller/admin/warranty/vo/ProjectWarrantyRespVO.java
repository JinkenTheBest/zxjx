package cn.iocoder.yudao.module.project.controller.admin.warranty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 质保记录 Response VO")
@Data
public class ProjectWarrantyRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long id;
    private Long signoffId;

    @Schema(description = "关联签收单号")
    private String signoffNo;
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;
    private LocalDate warrantyStartDate;
    private LocalDate warrantyEndDate;
    private String warrantyStatus;
    private String afterSaleStatus;
    private Long responsibleUserId;

    @Schema(description = "售后负责人姓名")
    private String responsibleUserName;
    private String problem;
    private List<String> attachmentRefs;
    @Schema(description = "原处理记录及按 operatorUserId 补充的 operatorUserName")
    private List<Map<String, Object>> handlingRecords;
    @Schema(description = "原历史动作及按 operatorUserId 补充的 operatorUserName")
    private List<Map<String, Object>> history;
    private Integer version;
}
