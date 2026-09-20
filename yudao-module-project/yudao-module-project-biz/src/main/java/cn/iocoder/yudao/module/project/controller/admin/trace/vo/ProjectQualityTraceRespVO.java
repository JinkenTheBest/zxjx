package cn.iocoder.yudao.module.project.controller.admin.trace.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 项目质量追溯 Response VO")
@Data
public class ProjectQualityTraceRespVO {

    private Long projectId;
    private String projectCode;
    private String projectName;
    private String productName;
    private String specModel;
    private String customerName;

    @Schema(description = "出库是否具备验收批次直接关联；当前模型固定为 false")
    private Boolean outboundBatchLinked;

    private List<Event> events;

    @Data
    public static class Event {
        private String eventType;
        private Long eventId;
        private String eventNo;
        private LocalDateTime eventTime;
        private String status;
        private String result;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal quantity;
        private Integer roundNo;
        private Long processTaskId;
        private List<Long> processTaskIds;
        private Long acceptanceId;
        private Long sourceAcceptanceId;
        private Long verifyAcceptanceId;
        private Long reworkId;
        private Long inboundId;
        private Long outboundId;
        private List<Long> acceptanceIds;
        private List<Long> materialIds;
        private List<Item> items;
        private String relationScope;
    }

    @Data
    public static class Item {
        private Long itemId;
        private Long acceptanceId;
        private Long materialId;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal quantity;
    }

}
