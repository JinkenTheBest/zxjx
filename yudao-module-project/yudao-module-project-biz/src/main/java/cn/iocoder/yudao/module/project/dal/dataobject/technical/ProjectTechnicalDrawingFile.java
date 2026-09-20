package cn.iocoder.yudao.module.project.dal.dataobject.technical;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** 技术图纸引用：与准备单一起保存，保留上传时的文件名。 */
@Data
public class ProjectTechnicalDrawingFile {

    @NotBlank(message = "图纸文件名不能为空")
    @Size(max = 255, message = "图纸文件名不能超过 255 个字符")
    private String name;

    @NotBlank(message = "图纸文件地址不能为空")
    @Size(max = 500, message = "图纸地址不能超过 500 个字符")
    @Pattern(regexp = "https?://.+", message = "图纸文件地址格式不正确")
    private String url;

}
