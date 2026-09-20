package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

@Schema(description = "Admin/Mobile - Project process task finish Request VO")
@Data
public class ProjectProcessTaskFinishReqVO {

    @Schema(description = "Process task ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "Process task cannot be empty")
    private Long id;

    @Schema(description = "Handover attachment URL list")
    private List<String> attachmentUrls;

    @Schema(description = "Finish or handover remark", example = "Process completed")
    @Size(max = 500, message = "Remark cannot exceed 500 characters")
    private String remark;

}
