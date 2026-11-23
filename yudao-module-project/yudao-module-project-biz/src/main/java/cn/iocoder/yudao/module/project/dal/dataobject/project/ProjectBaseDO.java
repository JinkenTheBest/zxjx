package cn.iocoder.yudao.module.project.dal.dataobject.project;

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
 * Project base archive.
 */
@TableName(value = "project_base", autoResultMap = true)
@KeySequence("project_base_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectBaseDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String projectCode;

    private String projectName;

    private String projectType;

    private String customerName;

    private Long customerId;

    private String contactNo;

    private LocalDate orderDate;

    private String productName;

    private String specModel;

    private BigDecimal productQty;

    private String productUnit;

    private Long parentProjectId;

    private Long sourceProjectId;

    private Long contractId;

    private Long ownerUserId;

    private Long ownerDeptId;

    private String status;

    private String acceptanceStatus;

    private BigDecimal contractAmount;

    private BigDecimal taxRate;

    private BigDecimal netAmount;

    private BigDecimal receivedAmount;

    private BigDecimal totalCostAmount;

    private BigDecimal profitAmount;

    private BigDecimal profitRate;

    private BigDecimal progressPercent;

    private LocalDate startDate;

    /** 回厂日期（选填）。 */
    private LocalDate returnToFactoryDate;

    private LocalDate planFinishDate;

    private LocalDate finishDate;

    private LocalDate warrantyStartDate;

    private LocalDate warrantyEndDate;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

    public BigDecimal getEffectiveContractAmount() {
        return ProjectTaxMoney.effective(contractAmount, netAmount);
    }

}
