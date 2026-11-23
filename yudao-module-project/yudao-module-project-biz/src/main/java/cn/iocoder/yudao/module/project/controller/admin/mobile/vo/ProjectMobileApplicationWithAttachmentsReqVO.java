package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import lombok.Data;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

public class ProjectMobileApplicationWithAttachmentsReqVO {
    @Data
    public static class Attachment {
        @NotBlank(message = "附件名称不能为空")
        @Size(max = 200, message = "附件名称过长")
        private String fileName;
        @NotBlank(message = "附件地址不能为空")
        @Size(max = 500, message = "附件地址过长")
        private String fileUrl;
    }

    @Data
    public static class Cost {
        @NotBlank(message = "申请请求编号不能为空")
        @Size(max = 128, message = "申请请求编号过长")
        private String requestId;
        @NotNull(message = "费用申请不能为空")
        @Valid private ProjectMobileCostApplyCreateReqVO application;
        @NotNull(message = "附件列表不能为空")
        @Size(max = 10, message = "附件最多上传十个")
        private List<@NotNull @Valid Attachment> attachments;
    }

    @Data
    public static class Material {
        @NotBlank(message = "申请请求编号不能为空")
        @Size(max = 128, message = "申请请求编号过长")
        private String requestId;
        @NotNull(message = "领料申请不能为空")
        @Valid private ProjectMobileMaterialRequisitionCreateReqVO application;
        @NotNull(message = "附件列表不能为空")
        @Size(max = 10, message = "附件最多上传十个")
        private List<@NotNull @Valid Attachment> attachments;
    }
}
