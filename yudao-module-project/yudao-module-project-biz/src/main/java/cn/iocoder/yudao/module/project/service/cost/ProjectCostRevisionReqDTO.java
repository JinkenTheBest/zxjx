package cn.iocoder.yudao.module.project.service.cost;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 来源领域完成权限与业务校验后传入，修订键须使用持久化来源操作ID。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCostRevisionReqDTO {
    private Long projectId;
    private Long ledgerId;
    private String revisionKey;
    private BigDecimal expectedAmount;
    private BigDecimal amount;
    private BigDecimal beforeOriginalAmount;
    private BigDecimal afterOriginalAmount;
    private BigDecimal beforeTaxRate;
    private BigDecimal afterTaxRate;
    private BigDecimal beforeNetAmount;
    private BigDecimal afterNetAmount;
    private LocalDate expectedOccurDate;
    private LocalDate occurDate;
    private String reason;
}
