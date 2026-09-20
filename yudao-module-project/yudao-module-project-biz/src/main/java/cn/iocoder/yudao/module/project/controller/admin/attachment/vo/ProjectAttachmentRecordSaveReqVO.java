package cn.iocoder.yudao.module.project.controller.admin.attachment.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Max;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.PositiveOrZero;
import javax.validation.constraints.Size;
import java.net.URI;

@Schema(description = "管理后台 - 项目业务附件关联创建 Request VO")
@Data
public class ProjectAttachmentRecordSaveReqVO {

    private static final long MAX_FILE_SIZE = 16L * 1024 * 1024;

    @Schema(description = "业务对象编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "project_base")
    @NotBlank(message = "业务对象编码不能为空")
    @Size(max = 64, message = "业务对象编码不能超过 64 个字符")
    private String objectCode;

    @Schema(description = "业务记录 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "业务记录 ID 不能为空")
    @Positive(message = "业务记录 ID 必须大于 0")
    private Long bizId;

    @Schema(description = "文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "现场照片.jpg")
    @NotBlank(message = "文件名不能为空")
    @Size(max = 200, message = "文件名不能超过 200 个字符")
    private String fileName;

    @Schema(description = "已有文件地址", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "文件地址不能为空")
    @Size(max = 500, message = "文件地址不能超过 500 个字符")
    private String fileUrl;

    @Schema(description = "MIME 类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "image/jpeg")
    @NotBlank(message = "文件类型不能为空")
    @Size(max = 64, message = "文件类型不能超过 64 个字符")
    private String fileType;

    @Schema(description = "文件大小（字节）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "文件大小不能为空")
    @PositiveOrZero(message = "文件大小不能小于 0")
    @Max(value = MAX_FILE_SIZE, message = "文件大小不能超过 16MB")
    private Long fileSize;

    @Schema(description = "备注")
    private String remark;

    @AssertTrue(message = "文件地址必须是有效的 http(s) URL")
    @JsonIgnore
    public boolean isFileUrlValid() {
        if (fileUrl == null || fileUrl.trim().isEmpty() || fileUrl.length() > 500) {
            return true;
        }
        try {
            URI uri = URI.create(fileUrl);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @AssertTrue(message = "文件类型必须是有效的 MIME 类型")
    @JsonIgnore
    public boolean isFileTypeValid() {
        if (fileType == null || fileType.trim().isEmpty() || fileType.length() > 64) {
            return true;
        }
        return fileType.matches("^[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+$");
    }

}
