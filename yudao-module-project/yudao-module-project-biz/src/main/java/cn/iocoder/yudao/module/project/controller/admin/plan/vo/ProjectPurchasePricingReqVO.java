package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "采购节点定价请求，数量及总额由服务端计算")
public class ProjectPurchasePricingReqVO {
    @NotBlank(message = "采购定价任务不能为空")
    private String taskId;
    @Valid
    @NotEmpty(message = "采购定价明细不能为空")
    @Size(max = 500, message = "采购定价明细不能超过500条")
    private List<@NotNull(message = "采购定价明细不能为空") Item> items;

    @Data
    public static class Item {
        @NotNull(message = "采购定价明细ID不能为空")
        private Long id;
        private BigDecimal unitPrice;
        private String materialName;
        private String specModel;
        private String unit;
    }
}
