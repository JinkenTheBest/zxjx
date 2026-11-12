package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import lombok.Data;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;

/** 客户查看权限下的项目经营摘要，不包含项目编辑及内部扩展字段。 */
@Data
public class ProjectCustomerProjectRespVO {
    private Long id;
    private String projectCode;
    private String projectName;
    private String projectType;
    private String status;
    private String productName;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal productQty;
    private String productUnit;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal receivedAmount;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal totalCostAmount;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal profitAmount;
}
