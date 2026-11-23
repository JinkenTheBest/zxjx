package cn.iocoder.yudao.module.project.dal.dataobject.labor;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
/** 工序原始工费及每次追加的不可追溯改人事实。 */
@TableName("project_process_labor")
@KeySequence("project_process_labor_seq")
@Data @EqualsAndHashCode(callSuper=true) @Builder @NoArgsConstructor @AllArgsConstructor
public class ProjectProcessLaborDO extends TenantBaseDO {
 @TableId private Long id;
 private Long projectId;
 private Long processTaskId;
 private String kind;
 private String actionType;
 private BigDecimal amount;
 private BigDecimal taxRate;
 private BigDecimal netAmount;
 private Long ownerDeptId;
 private Long ownerUserId;
 private Long operatorUserId;
 private String reason;
 private String requestId;
 private LocalDate feeDate;
 private LocalDate occurDate;
 private Long ledgerId;
 private Long dispatchHistoryId;
 private BigDecimal totalLaborAmount;
}
