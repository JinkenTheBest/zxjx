package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目返修完成 Request VO")
@Data
public class ProjectReworkFinishReqVO {

    @Schema(description = "旧客户端兼容字段；携带金额时提示先逐月上报工费", example = "88.50")
    private BigDecimal costAmount;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "返修完成")
    private String remark;

}
