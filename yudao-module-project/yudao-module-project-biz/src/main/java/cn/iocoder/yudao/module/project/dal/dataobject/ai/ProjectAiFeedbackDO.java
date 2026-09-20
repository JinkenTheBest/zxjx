package cn.iocoder.yudao.module.project.dal.dataobject.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Project AI feedback.
 */
@TableName("project_ai_feedback")
@KeySequence("project_ai_feedback_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAiFeedbackDO extends ProjectCreateOnlyDO {

    @TableId
    private Long id;

    private Long resultId;

    private Long taskId;

    private String bizType;

    private Long bizId;

    private String feedbackType;

    private String feedbackContent;

    private Long feedbackUserId;

}
