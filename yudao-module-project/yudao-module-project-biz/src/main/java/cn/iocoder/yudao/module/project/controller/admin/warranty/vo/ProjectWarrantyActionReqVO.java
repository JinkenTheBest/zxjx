package cn.iocoder.yudao.module.project.controller.admin.warranty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

@Schema(description = "管理后台 - 质保售后动作 Request VO")
@Data
public class ProjectWarrantyActionReqVO {

    @Schema(description = "质保记录 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "300")
    @NotNull(message = "质保记录不能为空")
    private Long warrantyId;

    @Schema(description = "责任人 ID", example = "31")
    private Long responsibleUserId;

    @Schema(description = "问题或处理记录", example = "设备无法启动")
    @Size(max = 1000, message = "问题或处理记录不能超过 1000 个字符")
    private String content;

    @Schema(description = "正式附件记录引用，不是文件 URL")
    @Size(max = 100, message = "附件引用不能超过 100 条")
    private List<String> attachmentRefs;
}
