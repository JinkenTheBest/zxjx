package cn.iocoder.yudao.module.project.dal.dataobject.config;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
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
 * Project form group definition.
 */
@TableName(value = "project_form_group_def", autoResultMap = true)
@KeySequence("project_form_group_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectFormGroupDefDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private Long formId;

    private String groupCode;

    private String groupName;

    private String icon;

    private Boolean collapsible;

    private Boolean defaultExpand;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> visibleRule;

    private Integer sortNo;

}
