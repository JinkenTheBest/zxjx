package cn.iocoder.yudao.module.project.dal.dataobject.receipt;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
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
 * Project receipt record.
 */
@TableName(value = "project_receipt_record", autoResultMap = true)
@KeySequence("project_receipt_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectReceiptRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String receiptNo;

    private Long projectId;

    private BigDecimal receiptAmount;

    private LocalDate receiptDate;

    private String payerName;

    private String processInstanceId;

    private String approvalStatus;

    private String remark;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

}
