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
 * Project form field definition.
 */
@TableName(value = "project_form_field_def", autoResultMap = true)
@KeySequence("project_form_field_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectFormFieldDefDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private Long formId;

    private Long groupId;

    private String fieldCode;

    private String componentType;

    private String label;

    private String placeholder;

    private Integer span;

    private Boolean required;

    private Boolean readonly;

    private Boolean hidden;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> visibleRule;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> linkageRule;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> componentProps;

    private Integer sortNo;

}
