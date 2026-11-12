package cn.iocoder.yudao.module.project.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.Positive;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目合同新增/修改 Request VO")
@Data
public class ProjectContractSaveReqVO {

    @Schema(description = "合同编号，手动输入且租户内唯一", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "HT-2026-001")
    @NotBlank(message = "合同编号不能为空")
    @Size(max = 64, message = "合同编号长度不能超过 64 个字符")
    private String contractNo;

    @Schema(description = "客户编号，选填")
    @Positive(message = "客户编号必须大于0")
    private Long customerId;

    @Schema(description = "附件 URL 列表")
    private List<String> attachmentUrls;

    @Schema(description = "备注", example = "年度框架合同")
    private String remark;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

}
