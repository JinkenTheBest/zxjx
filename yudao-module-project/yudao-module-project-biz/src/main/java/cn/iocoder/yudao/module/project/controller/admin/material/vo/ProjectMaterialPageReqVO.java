package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目物料分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectMaterialPageReqVO extends PageParam {

    @Schema(description = "物料编码", example = "MAT-001")
    private String materialCode;

    @Schema(description = "物料名称", example = "液压油")
    private String materialName;

    @Schema(description = "规格型号", example = "46#")
    private String specModel;

    @Schema(description = "预警等级", example = "low")
    private String warningLevel;

    @Schema(description = "状态", example = "0")
    private Integer status;

}
