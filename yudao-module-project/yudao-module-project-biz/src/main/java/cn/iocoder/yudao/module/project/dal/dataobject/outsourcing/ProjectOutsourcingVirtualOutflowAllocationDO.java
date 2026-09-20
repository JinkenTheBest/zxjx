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

/**
 * Project outsourcing virtual warehouse outflow allocation.
 */
@TableName("project_outsourcing_virtual_outflow_allocation")
@KeySequence("project_outsourcing_virtual_outflow_allocation_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingVirtualOutflowAllocationDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String outflowType;

    private Long outflowId;

    private Long outflowItemId;

    private Long sourceIssueItemId;

    private Long sourceStockLedgerId;

    private BigDecimal quantity;

    private BigDecimal unitCost;

    private BigDecimal amount;

}
