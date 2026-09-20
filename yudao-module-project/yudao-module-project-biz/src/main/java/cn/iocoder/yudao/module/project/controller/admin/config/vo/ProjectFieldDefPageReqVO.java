package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project field definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectFieldDefPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "cost_apply")
    private String objectCode;

    @Schema(description = "Field code", example = "amount")
    private String fieldCode;

    @Schema(description = "Field name", example = "Amount")
    private String fieldName;

    @Schema(description = "Field type", example = "money")
    private String fieldType;

    @Schema(description = "Whether core field", example = "false")
    private Boolean coreFlag;

    @Schema(description = "Status", example = "0")
    private Integer status;

}
