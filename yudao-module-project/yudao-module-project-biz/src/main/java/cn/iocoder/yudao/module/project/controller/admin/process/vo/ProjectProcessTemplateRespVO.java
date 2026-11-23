package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin - project process template Response VO")
@Data
public class ProjectProcessTemplateRespVO {

    @Schema(description = "Process template ID", example = "1024")
    private Long id;

    @Schema(description = "Process template code", example = "GX-MAIN")
    private String templateCode;

    @Schema(description = "Process template name", example = "Main repair process")
    private String templateName;

    @Schema(description = "Whether enabled", example = "true")
    private Boolean enabled;

    @Schema(description = "Remark", example = "Default process")
    private String remark;

    @Schema(description = "Template items")
    private List<Item> items;

    @Schema(description = "工序数量", example = "4")
    private Long itemCount;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

    @Schema(description = "Admin - project process template item Response VO")
    @Data
    public static class Item {

        @Schema(description = "Template item ID", example = "2048")
        private Long id;

        @Schema(description = "Template ID", example = "1024")
        private Long templateId;

        @Schema(description = "Process code", example = "disassemble")
        private String processCode;

        @Schema(description = "Process name", example = "Disassemble")
        private String processName;

        @Schema(description = "Sort number", example = "1")
        private Integer sortNo;

        @Schema(description = "Weight percent", example = "40.0000")
        private BigDecimal weightPercent;

        /** 整道工序固定总费用，不是单价。 */
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal initialLaborAmount;
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal taxRate;
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal netInitialLaborAmount;
        @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.databind.ser.std.ToStringSerializer.class)
        private BigDecimal targetQty;
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private java.time.LocalDate planStartDate;
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private java.time.LocalDate planFinishDate;

        @Schema(description = "Default owner department ID", example = "200")
        private Long defaultOwnerDeptId;

        @Schema(description = "Default owner user ID", example = "300")
        private Long defaultOwnerUserId;

        @Schema(description = "Remark", example = "First process")
        private String remark;

    }

}
