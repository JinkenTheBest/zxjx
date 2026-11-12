package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目验收申请新增 Request VO")
@Data
public class ProjectAcceptanceApplicationCreateReqVO {

    @NotNull(message = "项目不能为空")
    private Long projectId;

    @javax.validation.constraints.NotBlank(message = "验收申请提交标识不能为空")
    @Size(max = 100, message = "幂等请求号不能超过 100 个字符")
    private String requestId;

    @NotNull(message = "申请数量不能为空")
    @DecimalMin(value = "0.0001", message = "申请数量必须大于零")
    @Digits(integer = 14, fraction = 4, message = "申请数量最多 14 位整数和 4 位小数")
    private BigDecimal batchQty;

    private Long sourceAcceptanceId;
    private Long reworkId;
    private List<String> attachmentUrls;
    private Map<String, Object> customData;

    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;

}
