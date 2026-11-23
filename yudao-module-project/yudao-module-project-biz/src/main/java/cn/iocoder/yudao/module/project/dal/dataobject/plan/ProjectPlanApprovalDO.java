package cn.iocoder.yudao.module.project.dal.dataobject.plan;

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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Project plan approval document.
 */
@TableName(value = "project_plan_approval", autoResultMap = true)
@KeySequence("project_plan_approval_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPlanApprovalDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String planNo;

    private Long projectId;

    private Long sourceId;

    private String planType;

    /** 新建采购或转为采购后为 true，新建非采购为 false，历史申请为空。 */
    private Boolean manualMaterialPurchase;

    private String supplier;

    private BigDecimal amount;

    private BigDecimal taxRate;

    private BigDecimal netAmount;

    private BigDecimal budget;

    private BigDecimal budgetTaxRate;

    private BigDecimal netBudget;

    private String status;

    private String processInstanceId;

    private Long applicantUserId;

    private Long applicantDeptId;

    private LocalDateTime submitTime;

    private LocalDateTime approveTime;

    private String content;

    private String reason;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

    private LocalDateTime firstNodeCompletedAt;

    private String firstNodeTaskId;

    private String firstNodeDefinitionKey;

    public BigDecimal getEffectiveAmount() {
        return ProjectTaxMoney.effective(amount, netAmount);
    }

}
