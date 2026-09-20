package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

@TableName("project_outsourcing_reconciliation_charge")
@KeySequence("project_outsourcing_reconciliation_charge_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationChargeDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long reconciliationId;
    private String chargeType;
    private Long orderItemId;
    private Long lossId;
    private String settlementBasis;
    private BigDecimal quantity;
    private BigDecimal taxIncludedUnitPrice;
    private BigDecimal taxRate;
    private BigDecimal grossAmount;
    private BigDecimal netAmount;
    private BigDecimal taxAmount;
    private String remark;

}
