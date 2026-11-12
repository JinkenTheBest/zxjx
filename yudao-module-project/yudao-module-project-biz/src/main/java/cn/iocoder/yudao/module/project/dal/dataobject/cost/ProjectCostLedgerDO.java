package cn.iocoder.yudao.module.project.dal.dataobject.cost;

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
import java.time.LocalDate;

/**
 * Project cost ledger.
 */
@TableName("project_cost_ledger")
@KeySequence("project_cost_ledger_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCostLedgerDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long projectId;

    private String sourceType;

    private Long sourceId;

    private Long sourceDocumentId;

    private Long personId;

    private String costType;

    private BigDecimal amount;

    private BigDecimal workHours;

    private LocalDate occurDate;

    private String remark;

    private String idempotencyKey;

    private Boolean reverseFlag;

    private Long reverseSourceId;

}
