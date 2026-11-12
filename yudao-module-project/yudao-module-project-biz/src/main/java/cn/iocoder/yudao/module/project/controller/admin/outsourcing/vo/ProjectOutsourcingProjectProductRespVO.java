package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "外协关联项目产品，名称可空，数量以十进制字符串返回")
@Data
public class ProjectOutsourcingProjectProductRespVO {
    private String productName;
    private String productQty;
    private String productUnit;
}
