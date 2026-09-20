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
 * Project list view definition.
 */
@TableName(value = "project_list_view_def", autoResultMap = true)
@KeySequence("project_list_view_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectListViewDefDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private String viewCode;

    private String viewName;

    private String scene;

    private Integer ownerType;

    private Long ownerId;

    private Boolean defaultFlag;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> filterConfig;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> sortConfig;

    private Integer pageSize;

}
