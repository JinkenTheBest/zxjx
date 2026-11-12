package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PRODUCT_INBOUND;

@Data
@Schema(description = "管理后台 - 入库数量冲销申请")
public class ProjectInboundReversalSubmitReqVO {
    @NotBlank(message = "冲销原单类型不能为空")
    @Pattern(regexp = PURCHASE_INBOUND + "|" + PRODUCT_INBOUND, message = "冲销原单类型无效")
    private String sourceType;
    @NotNull(message = "冲销原单编号不能为空") @Positive(message = "冲销原单编号无效")
    private Long sourceDocumentId;
    @NotNull(message = "冲销仓库不能为空") @Positive(message = "冲销仓库编号无效")
    private Long warehouseId;
    @NotBlank(message = "冲销请求幂等键不能为空")
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,100}", message = "冲销请求幂等键无效")
    private String requestKey;
    @NotBlank(message = "请填写冲销原因")
    private String reason;
}
