package cn.iocoder.yudao.module.project.controller.admin.contract.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目合同 Response VO")
@Data
public class ProjectContractRespVO {

    @Schema(description = "合同 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "HT-2026-001")
    private String contractNo;

    @Schema(description = "客户编号，未选择时为空")
    private Long customerId;

    @Schema(description = "客户名称")
    private String customerName;

    @Schema(description = "同一数据权限范围内关联项目金额合计")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal contractAmount;

    @Schema(description = "附件 URL 列表")
    private List<String> attachmentUrls;

    @Schema(description = "合同状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "active")
    private String status;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "当前用户数据范围内的关联订单 ID")
    private List<Long> projectIds;

    @Schema(description = "关联项目名称，以项目ID为键")
    private Map<String, String> projectNames;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
