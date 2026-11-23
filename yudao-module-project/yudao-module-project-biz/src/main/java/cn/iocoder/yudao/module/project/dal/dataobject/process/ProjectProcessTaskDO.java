package cn.iocoder.yudao.module.project.dal.dataobject.process;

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
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Project process task.
 */
@TableName(value = "project_process_task", autoResultMap = true)
@KeySequence("project_process_task_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProcessTaskDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long projectId;

    private Long templateId;

    private Long templateItemId;

    private String processCode;

    private String processName;

    private Integer sortNo;

    private BigDecimal weightPercent;

    private BigDecimal initialLaborAmount;
    private BigDecimal taxRate;
    private BigDecimal netInitialLaborAmount;

    private BigDecimal targetQty;

    private Long ownerDeptId;

    private Long ownerUserId;

    private String status;

    private BigDecimal progressPercent;

    private LocalDateTime startTime;

    private LocalDateTime finishTime;

    private LocalDate planStartDate;

    private LocalDate planFinishDate;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
