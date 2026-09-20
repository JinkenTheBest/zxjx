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
 * Project list column definition.
 */
@TableName(value = "project_list_column_def", autoResultMap = true)
@KeySequence("project_list_column_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectListColumnDefDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private Long viewId;

    private String fieldCode;

    private String title;

    private Integer width;

    private String fixed;

    private String align;

    private Boolean visible;

    private Boolean sortable;

    private Boolean summary;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> formatConfig;

    private Integer sortNo;

}
