package cn.iocoder.yudao.module.project.controller.admin.attachment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目业务附件关联 Response VO")
@Data
public class ProjectAttachmentRecordRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long id;
    private String objectCode;
    private Long bizId;
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;
    private String fileName;
    private String fileUrl;
    private String fileType;
    private Long fileSize;
    private Long uploadUserId;
    @Schema(description = "上传人名称")
    private String uploadUserName;
    private LocalDateTime uploadTime;
    private String remark;
    private LocalDateTime createTime;

}
