package cn.iocoder.yudao.module.project.dal.dataobject.quality;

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
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Project rework record.
 */
@TableName(value = "project_rework_record", autoResultMap = true)
@KeySequence("project_rework_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectReworkRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String reworkNo;

    private Long projectId;

    private Long acceptanceId;

    private Integer roundNo;

    private String status;

    private String reason;

    private String requirement;

    private LocalDateTime startTime;

    private LocalDateTime finishTime;

    private Long verifyAcceptanceId;

    private BigDecimal costAmount;

    private BigDecimal taxRate;

    private BigDecimal netCostAmount;

    public BigDecimal getEffectiveCostAmount() {
        return ProjectTaxMoney.effective(costAmount, netCostAmount);
    }

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
