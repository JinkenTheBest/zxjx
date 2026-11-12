package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import javax.validation.groups.Default;
import java.time.LocalDate;

@Schema(description = "管理后台 - 客户新增/编辑请求")
@Data
public class ProjectCustomerSaveReqVO {
    public interface Update extends Default {}

    @Schema(description = "客户编号，编辑必填")
    @NotNull(message = "客户编辑失败：客户编号不能为空", groups = Update.class)
    @Positive(message = "客户保存失败：客户编号必须大于零")
    private Long id;

    @Schema(description = "客户名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "客户保存失败：客户名称不能为空")
    @Size(max = 255, message = "客户保存失败：客户名称不能超过255个字符")
    private String customerName;

    @Schema(description = "业务创建日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户保存失败：客户创建日期不能为空")
    private LocalDate customerDate;
}
