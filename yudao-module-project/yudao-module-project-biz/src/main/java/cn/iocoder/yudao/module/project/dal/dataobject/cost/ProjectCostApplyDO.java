package cn.iocoder.yudao.module.project.dal.dataobject.cost;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Project cost application.
 */
@TableName(value = "project_cost_apply", autoResultMap = true)
@KeySequence("project_cost_apply_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCostApplyDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long rootApplyId;

    private Long parentApplyId;

    private Integer versionNo;

    private Boolean latestFlag;

    private String applyNo;

    private Long projectId;

    private Long planApprovalId;

    private Long applicantUserId;

    private Long applicantDeptId;

    private String costType;

    private BigDecimal amount;

    private BigDecimal taxRate;

    private BigDecimal netAmount;

    private LocalDate occurDate;

    private String description;

    private String processInstanceId;

    private String approvalStatus;

    private String aiRiskLevel;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    public BigDecimal getEffectiveAmount() {
        return ProjectTaxMoney.effective(amount, netAmount);
    }

}
