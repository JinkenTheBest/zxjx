package cn.iocoder.yudao.module.project.dal.dataobject.ai;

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

import java.time.LocalDate;

/**
 * Project AI analysis task.
 */
@TableName("project_ai_analysis_task")
@KeySequence("project_ai_analysis_task_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAiAnalysisTaskDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String taskNo;

    private String bizType;

    private Long bizId;

    private String triggerType;

    private String scopeKey;

    private Long scopeUserId;

    private LocalDate snapshotDate;

    private Long snapshotVersion;

    private String executionToken;

    private String status;

    private String errorMessage;

}
