package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("project_outsourcing_reconciliation")
@KeySequence("project_outsourcing_reconciliation_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationDO extends TenantBaseDO {

    @TableId
    private Long id;
    private String reconciliationNo;
    private Long orderId;
    private Long projectId;
    private String status;
    private Integer activeSlot;
    private BigDecimal serviceGrossAmount;
    private BigDecimal serviceNetAmount;
    private BigDecimal serviceTaxAmount;
    private BigDecimal companyLossCost;
    private BigDecimal vendorLossDeduction;
    private BigDecimal adjustmentAmount;
    private BigDecimal payableAmount;
    private BigDecimal finalPayableAmount;
    private BigDecimal finalTaxRate;
    private BigDecimal finalNetPayableAmount;

    public BigDecimal getEffectivePayableAmount() {
        return ProjectTaxMoney.effective(
                finalPayableAmount == null ? payableAmount : finalPayableAmount, finalNetPayableAmount);
    }
    @JsonIgnore
    @ToString.Exclude
    @TableField(select = false)
    private String receiptSnapshotJson;
    private String requestId;
    private Long confirmedBy;
    private LocalDateTime confirmedAt;
    private String reverseRequestId;
    private Long reversedBy;
    private LocalDateTime reversedAt;
    private String reverseReason;
    private String remark;

}
