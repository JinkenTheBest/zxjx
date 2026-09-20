package cn.iocoder.yudao.module.project.dal.dataobject.report;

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
 * Project work report.
 */
@TableName(value = "project_work_report", autoResultMap = true)
@KeySequence("project_work_report_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectWorkReportDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String requestId;

    private Long projectId;

    private Long processTaskId;

    private Long reportUserId;

    private Long reportDeptId;

    private LocalDate reportDate;

    private BigDecimal workHours;

    private BigDecimal completedQty;

    private BigDecimal progressPercent;

    private String reportContent;

    private String problemDesc;

    private String nextPlan;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String status;

}
