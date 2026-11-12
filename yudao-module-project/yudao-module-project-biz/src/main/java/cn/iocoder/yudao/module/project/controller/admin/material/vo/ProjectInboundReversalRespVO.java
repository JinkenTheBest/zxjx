package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "管理后台 - 每次入库数量冲销申请及审批结果")
public class ProjectInboundReversalRespVO {
    @JsonSerialize(using = ToStringSerializer.class) private Long id;
    private String sourceType;
    @JsonSerialize(using = ToStringSerializer.class) private Long sourceDocumentId;
    private String sourceNo;
    @JsonSerialize(using = ToStringSerializer.class) private Long warehouseId;
    private String warehouseName;
    @JsonSerialize(using = ToStringSerializer.class) private Long projectId;
    private String reason;
    @JsonSerialize(using = ToStringSerializer.class) private Long applicantUserId;
    private String applicantUserName;
    private LocalDateTime submitTime;
    private String processDefinitionKey;
    private String processInstanceId;
    private String approvalStatus;
    @JsonSerialize(using = ToStringSerializer.class) private Long decisionUserId;
    private String decisionUserName;
    private String decisionReason;
    private LocalDateTime decisionTime;
    @Schema(description = "原入库单物料与冲销数量，仅详情返回")
    private List<Item> items;

    @Data
    public static class Item {
        @JsonSerialize(using = ToStringSerializer.class) private Long id;
        @JsonSerialize(using = ToStringSerializer.class) private Long materialId;
        private String materialName;
        private String specModel;
        private String unit;
        private BigDecimal quantity;
    }
}
