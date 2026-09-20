package cn.iocoder.yudao.module.project.dal.dataobject.print;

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
 * Project print template.
 */
@TableName(value = "project_print_template", autoResultMap = true)
@KeySequence("project_print_template_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPrintTemplateDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private String templateCode;

    private String templateName;

    private String documentType;

    private Integer version;

    private Boolean activeFlag;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> contentConfig;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> fieldConfig;

    private String remark;

}
