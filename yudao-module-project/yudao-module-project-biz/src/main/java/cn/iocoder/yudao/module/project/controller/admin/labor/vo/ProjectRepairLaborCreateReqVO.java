package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import lombok.Data;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ProjectRepairLaborCreateReqVO {
    @NotNull(message = "维修普通工费新增失败：项目不能为空")
    @Positive(message = "维修普通工费新增失败：项目编号必须大于零")
    private Long projectId;
    @NotNull(message = "维修普通工费新增失败：请选择部门")
    @Positive(message = "维修普通工费新增失败：部门编号必须大于零")
    private Long ownerDeptId;
    @NotNull(message = "维修普通工费新增失败：请选择负责人")
    @Positive(message = "维修普通工费新增失败：负责人编号必须大于零")
    private Long ownerUserId;
    @NotNull(message = "维修普通工费新增失败：金额不能为空")
    @DecimalMin(value = "0", message = "维修普通工费新增失败：金额不能为负数")
    @Digits(integer = 16, fraction = 2, message = "维修普通工费新增失败：金额最多16位整数和2位小数")
    private BigDecimal amount;
    private BigDecimal taxRate;
    @NotNull(message = "维修普通工费新增失败：费用日期不能为空")
    private LocalDate feeDate;
    @NotBlank(message = "维修普通工费新增失败：提交标识不能为空")
    @Size(max = 64, message = "维修普通工费新增失败：提交标识不能超过64个字符")
    private String requestId;
}
