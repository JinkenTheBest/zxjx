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
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Project outsourcing order.
 */
@TableName("project_outsourcing_order")
@KeySequence("project_outsourcing_order_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingOrderDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String orderNo;

    private Long projectId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String productNameSnapshot;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal productQtySnapshot;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String productUnitSnapshot;

    private Long planApprovalId;

    private Long vendorId;

    private String vendorCodeSnapshot;

    private String vendorNameSnapshot;

    private String orderType;

    /** 新虚拟维修流程标记；历史单保持false只读，不能由客户端设置。 */
    private Boolean virtualFlow;

    private String currency;

    private LocalDate plannedStartDate;

    private LocalDate plannedEndDate;

    private String status;

    private Long releasedBy;

    private LocalDateTime releasedAt;

    private LocalDateTime reconciliationTime;

    private String cancelReason;

    private String remark;

}
