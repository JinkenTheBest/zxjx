package cn.iocoder.yudao.module.project.dal.dataobject.cost;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 成本修订审计；不参与项目成本求和。 */
@TableName("project_cost_revision")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCostRevisionDO extends TenantBaseDO {
    @TableId
    private Long id;
    private Long ledgerId;
    private String revisionKey;
    private BigDecimal beforeAmount;
    private BigDecimal afterAmount;
    private BigDecimal beforeOriginalAmount;
    private BigDecimal afterOriginalAmount;
    private BigDecimal beforeTaxRate;
    private BigDecimal afterTaxRate;
    private BigDecimal beforeNetAmount;
    private BigDecimal afterNetAmount;
    private LocalDate beforeOccurDate;
    private LocalDate afterOccurDate;
    private String reason;
}
