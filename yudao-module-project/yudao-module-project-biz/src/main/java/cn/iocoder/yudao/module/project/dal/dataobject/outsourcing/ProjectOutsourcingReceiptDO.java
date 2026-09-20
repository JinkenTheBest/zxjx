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

import java.time.LocalDateTime;

/**
 * Project outsourcing receipt.
 */
@TableName("project_outsourcing_receipt")
@KeySequence("project_outsourcing_receipt_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReceiptDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String receiptNo;

    private Long orderId;

    private Long projectId;

    private String status;

    private String requestId;

    private Long confirmedBy;

    private LocalDateTime confirmedAt;

    private String reverseRequestId;

    private Long reversedBy;

    private LocalDateTime reversedAt;

    private String reverseReason;

    private String remark;

}
