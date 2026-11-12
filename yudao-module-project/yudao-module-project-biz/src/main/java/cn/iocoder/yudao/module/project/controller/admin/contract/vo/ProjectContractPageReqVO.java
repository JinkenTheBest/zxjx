package cn.iocoder.yudao.module.project.controller.admin.contract.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.Positive;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目合同分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectContractPageReqVO extends PageParam {

    @Schema(description = "合同编号", example = "HT-2026-001")
    private String contractNo;

    @Schema(description = "客户编号，选填")
    @Positive(message = "客户编号必须大于0")
    private Long customerId;

    @Schema(description = "合同状态", example = "active")
    private String status;

}
