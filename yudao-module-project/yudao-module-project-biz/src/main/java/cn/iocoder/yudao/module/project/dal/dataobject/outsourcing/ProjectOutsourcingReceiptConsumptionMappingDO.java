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
 * Project outsourcing receipt draft consumption mapping.
 */
@TableName("project_outsourcing_receipt_consumption_mapping")
@KeySequence("project_outsourcing_receipt_consumption_mapping_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReceiptConsumptionMappingDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long receiptId;

    private Long outputReceiptItemId;

    private Integer sortNo;

    private Long sourceIssueItemId;

    private Long sourceOrderItemId;

    private BigDecimal quantity;

}
