package cn.iocoder.yudao.module.project.dal.dataobject.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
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

import java.util.Map;

/**
 * Project AI analysis result.
 */
@TableName(value = "project_ai_analysis_result", autoResultMap = true)
@KeySequence("project_ai_analysis_result_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAiAnalysisResultDO extends ProjectCreateOnlyDO {

    @TableId
    private Long id;

    private Long taskId;

    private String bizType;

    private Long bizId;

    private String riskLevel;

    private String summary;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> resultJson;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> evidenceJson;

    private String modelName;

}
