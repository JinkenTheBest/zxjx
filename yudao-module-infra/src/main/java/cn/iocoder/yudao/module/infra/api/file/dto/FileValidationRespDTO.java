package cn.iocoder.yudao.module.infra.api.file.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 已验证的基础设施文件元数据。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileValidationRespDTO {

    private Long id;
    private String name;
    private String url;
    private String type;
    private Long size;

}
