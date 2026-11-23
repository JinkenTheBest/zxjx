package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "管理后台 - 逐月上报返工实际工费")
public class ProjectReworkLaborCreateReqVO {
    @NotNull(message = "返工工费上报失败：金额不能为空")
    @DecimalMin(value = "0", message = "返工工费上报失败：金额不能小于0")
    @Digits(integer = 16, fraction = 2, message = "返工工费上报失败：金额最多16位整数和2位小数")
    private BigDecimal costAmount;
    private BigDecimal taxRate;
    @NotNull(message = "返工工费上报失败：费用日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;
    @NotBlank(message = "返工工费上报失败：提交标识不能为空")
    @Size(max = 64, message = "返工工费上报失败：提交标识不能超过64个字符")
    private String requestId;
    @Size(max = 500, message = "返工工费上报失败：备注不能超过500个字符")
    private String remark;
}
