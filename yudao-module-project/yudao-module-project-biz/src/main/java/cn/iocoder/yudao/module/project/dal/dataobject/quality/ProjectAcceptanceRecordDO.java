package cn.iocoder.yudao.module.project.dal.dataobject.quality;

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
import java.util.List;
import java.util.Map;

/**
 * Project acceptance record.
 */
@TableName(value = "project_acceptance_record", autoResultMap = true)
@KeySequence("project_acceptance_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAcceptanceRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String acceptanceNo;

    private Long projectId;

    private Long processTaskId;

    private String acceptanceType;

    private Long sourceAcceptanceId;

    private Long reworkId;

    private String status;

    private String result;

    private LocalDate acceptanceDate;

    private Long inspectorUserId;

    private BigDecimal batchQty;

    private BigDecimal qualifiedQty;

    private BigDecimal unqualifiedQty;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
