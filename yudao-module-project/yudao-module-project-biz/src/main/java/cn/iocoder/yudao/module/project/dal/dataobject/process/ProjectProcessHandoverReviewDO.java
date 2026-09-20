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

import java.time.LocalDateTime;
import java.util.List;

/**
 * Project process handover review.
 */
@TableName(value = "project_process_handover_review", autoResultMap = true)
@KeySequence("project_process_handover_review_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProcessHandoverReviewDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long projectId;

    private Long previousTaskId;

    private Long nextTaskId;

    private Integer reviewRound;

    private String status;

    private Long submittedBy;

    private LocalDateTime submittedAt;

    private Long reviewerUserId;

    private LocalDateTime reviewedAt;

    private String rejectReason;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    private String remark;

    private String reviewRemark;

}
