package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import lombok.Data;
import javax.validation.Valid;
import javax.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
@Data
public class ProjectPurchaseInboundSaveReqVO {
    private Long id;
    @NotBlank(message = "采购入库单号不能为空")
    @Size(max = 100)
    private String inboundNo;
    @NotNull(message = "请选择采购项目")
    private Long projectId;
    @NotNull(message = "请选择已通过的采购审批")
    private Long planApprovalId;
    @NotNull(message = "请选择入库日期")
    private LocalDate inboundDate;
    @Size(max = 500)
    private String remark;
    @Valid
    @NotEmpty(message = "请填写采购入库明细")
    @Size(max = 500)
    private List<Item> items;
    @Data
    public static class Item {
        @NotNull(message = "采购审批明细不能为空")
        private Long planItemId;
        @NotNull(message = "入库数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "入库数量必须大于0")
        @Digits(integer = 14, fraction = 4, message = "数量最多14位整数、4位小数")
        private BigDecimal qty;
    }
}
