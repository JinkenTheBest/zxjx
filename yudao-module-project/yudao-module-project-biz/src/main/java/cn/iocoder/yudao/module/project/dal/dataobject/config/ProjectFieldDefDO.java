package cn.iocoder.yudao.module.project.dal.dataobject.config;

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
 * Project configurable field definition.
 */
@TableName(value = "project_field_def", autoResultMap = true)
@KeySequence("project_field_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectFieldDefDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private String fieldCode;

    private String fieldName;

    private String fieldType;

    private Boolean coreFlag;

    private String physicalColumn;

    private Integer dataSourceType;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> dataSourceConfig;

    private String defaultValue;

    private Boolean required;

    private Boolean uniqueFlag;

    private Boolean readonlyFlag;

    private Boolean searchable;

    private Boolean sortable;

    private Boolean groupable;

    private Boolean exportable;

    private String formulaExpr;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> validateRule;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> extraConfig;

    private Integer sortNo;

    private Integer status;

}
