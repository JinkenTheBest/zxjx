package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@Data
public class ProjectMobileApplicationAttachmentReqVO {
    @NotBlank(message = "附件关联对象不能为空")
    private String objectCode;
    @NotNull(message = "申请编号不能为空")
    @Positive(message = "申请编号无效")
    private Long bizId;
    @NotBlank(message = "附件名称不能为空")
    @Size(max = 200, message = "附件名称过长")
    private String fileName;
    @NotBlank(message = "附件地址不能为空")
    @Size(max = 500, message = "附件地址过长")
    private String fileUrl;
}
