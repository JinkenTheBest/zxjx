package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "返工工费授权更正")
public class ProjectReworkCostRevisionReqVO {
    @NotNull(message = "返工工费更正失败：金额不能为空")
    @DecimalMin(value = "0", message = "返工工费更正失败：金额不能为负")
    @Digits(integer = 16, fraction = 2, message = "返工工费更正失败：金额最多16位整数和2位小数")
    private BigDecimal costAmount;
    private BigDecimal taxRate;
    @NotNull(message = "返工工费更正失败：费用日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;
    @NotNull(message = "返工工费更正失败：原金额不能为空")
    private BigDecimal expectedAmount;
    @NotNull(message = "返工工费更正失败：原费用日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expectedFeeDate;
    @NotBlank(message = "返工工费更正失败：提交标识不能为空")
    @Size(max = 64, message = "返工工费更正失败：提交标识最多64个字符")
    private String requestId;
    @NotBlank(message = "返工工费更正失败：原因不能为空")
    @Size(max = 500, message = "返工工费更正失败：原因最多500个字符")
    private String reason;
}
