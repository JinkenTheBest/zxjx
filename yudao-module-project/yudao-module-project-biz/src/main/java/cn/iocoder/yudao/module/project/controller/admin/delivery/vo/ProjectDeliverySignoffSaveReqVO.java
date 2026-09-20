package cn.iocoder.yudao.module.project.controller.admin.delivery.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 客户签收新增 Request VO")
@Data
public class ProjectDeliverySignoffSaveReqVO {

    @Schema(description = "签收记录 ID", example = "1024")
    private Long id;

    @Schema(description = "签收单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "QS-001")
    @NotEmpty(message = "签收单号不能为空")
    private String signoffNo;

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "项目不能为空")
    private Long projectId;

    @Schema(description = "出库/送货单 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    @NotNull(message = "出库/送货单不能为空")
    private Long outboundId;

    @Schema(description = "客户名称", example = "客户A")
    private String customerName;

    @Schema(description = "签收人", example = "张三")
    private String signoffUser;

    @Schema(description = "签收日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-07-09")
    @NotNull(message = "签收日期不能为空")
    private LocalDate signoffDate;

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

}
