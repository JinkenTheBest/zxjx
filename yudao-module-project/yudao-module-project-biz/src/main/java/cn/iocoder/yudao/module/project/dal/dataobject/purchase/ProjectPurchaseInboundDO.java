package cn.iocoder.yudao.module.project.dal.dataobject.purchase;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@TableName("project_purchase_inbound")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPurchaseInboundDO extends TenantBaseDO {
    @TableId
    private Long id;
    private String inboundNo;
    private Long projectId;
    private Long planApprovalId;
    private String planNo;
    private LocalDate inboundDate;
    private BigDecimal totalQty;
    private String status;
    private Long confirmUserId;
    private LocalDateTime confirmTime;
    private Long reverseUserId;
    private LocalDateTime reverseTime;
    private String reverseReason;
    private String remark;
}
