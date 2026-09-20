package cn.iocoder.yudao.module.project.dal.dataobject.ai;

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

import java.util.Map;

/**
 * Project AI rule definition.
 */
@TableName(value = "project_ai_rule_def", autoResultMap = true)
@KeySequence("project_ai_rule_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAiRuleDefDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String ruleCode;

    private String ruleName;

    private String bizObject;

    private String analysisType;

    private String ruleType;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> ruleConfig;

    private String promptTemplate;

    private Boolean enabled;

    private Integer sortNo;

    /** Optimistic-lock version of the rule definition. */
    private Long version;

}
