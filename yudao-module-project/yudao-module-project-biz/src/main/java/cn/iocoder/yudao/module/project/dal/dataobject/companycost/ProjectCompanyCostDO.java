package cn.iocoder.yudao.module.project.dal.dataobject.companycost;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 独立公司账本，不关联项目。派生来源的写入由 PH2-048 后续接入。 */
@TableName("project_company_cost")
@KeySequence("project_company_cost_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCompanyCostDO extends TenantBaseDO {
    @TableId private Long id;
    private LocalDate occurDate;
    private String costType;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netAmount;
    private String purpose;
    private String remark;
    private String sourceType;
    private Long sourceId;
    private Long sourceDocumentId;
    private String requestId;
    private Long operatorUserId;
}
