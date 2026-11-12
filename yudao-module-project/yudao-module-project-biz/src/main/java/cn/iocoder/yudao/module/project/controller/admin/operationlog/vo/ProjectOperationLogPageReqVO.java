package cn.iocoder.yudao.module.project.controller.admin.operationlog.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

@Schema(description = "管理后台 - 项目操作日志分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOperationLogPageReqVO extends PageParam {

    @Schema(description = "项目 ID；多项目采购计划、公司领料可不传，仍按原单可见范围授权", example = "100")
    @Positive(message = "项目 ID 必须大于 0")
    private Long projectId;

    @Schema(description = "业务对象编码", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_product_outbound")
    @NotBlank(message = "业务对象编码不能为空")
    private String objectCode;

    @Schema(description = "业务记录 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    @NotNull(message = "业务记录不能为空")
    @Positive(message = "业务记录 ID 必须大于 0")
    private Long bizId;
}
