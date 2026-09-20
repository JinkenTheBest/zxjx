package cn.iocoder.yudao.module.project.controller.admin.delivery.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 客户签收 Response VO")
@Data
public class ProjectDeliverySignoffRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "签收记录 ID", example = "1024")
    private Long id;

    @Schema(description = "签收单号", example = "QS-001")
    private String signoffNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "出库/送货单 ID", example = "200")
    private Long outboundId;

    @Schema(description = "出库/送货单号")
    private String outboundNo;

    @Schema(description = "客户名称", example = "客户A")
    private String customerName;

    @Schema(description = "签收人", example = "张三")
    private String signoffUser;

    @Schema(description = "签收日期", example = "2026-07-09")
    private LocalDate signoffDate;

    @Schema(description = "签收状态", example = "signed")
    private String status;

    @Schema(description = "质保开始日期", example = "2026-07-09")
    private LocalDate warrantyStartDate;

    @Schema(description = "质保结束日期", example = "2027-07-08")
    private LocalDate warrantyEndDate;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "客户已签收")
    private String remark;

    @Schema(description = "真实签收操作日志，按操作时间和日志顺序排列")
    private List<ReviewRecord> reviewRecords;

    @Schema(description = "历史签收记录缺失说明，不使用签收人或签收日期补造确认记录")
    private String reviewRecordMessage;

    @Data
    public static class ReviewRecord {

        private String actionName;

        @Schema(description = "本次日志快照中的签收状态，不代表单据当前状态")
        private String status;

        private String operatorUserName;
        private LocalDateTime operateTime;
        private String reason;
    }

}
