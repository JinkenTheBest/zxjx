package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目返修完成 Request VO")
@Data
public class ProjectReworkFinishReqVO {

    @Schema(description = "返修成本金额", example = "88.50")
    @DecimalMin(value = "0.00", message = "返修成本金额不能小于 0")
    private BigDecimal costAmount;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "返修完成")
    private String remark;

}
