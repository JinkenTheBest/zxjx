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

@TableName("project_outsourcing_reconciliation_loss")
@KeySequence("project_outsourcing_reconciliation_loss_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationLossDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long reconciliationId;
    private Long orderItemId;
    private BigDecimal quantity;
    private String responsibility;
    private String reason;
    private BigDecimal unitCost;
    private BigDecimal amount;

}
