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
 * Project form definition.
 */
@TableName(value = "project_form_def", autoResultMap = true)
@KeySequence("project_form_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectFormDefDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private String formCode;

    private String formName;

    private String scene;

    private Integer version;

    private Boolean activeFlag;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> layoutConfig;

}
