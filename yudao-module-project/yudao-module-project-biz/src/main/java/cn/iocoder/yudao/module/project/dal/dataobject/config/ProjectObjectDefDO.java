package cn.iocoder.yudao.module.project.dal.dataobject.config;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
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
 * Project business object definition.
 */
@TableName("project_object_def")
@KeySequence("project_object_def_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectObjectDefDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private String objectName;

    private String tableName;

    private Integer objectType;

    private Boolean enableProcess;

    private String defaultProcessKey;

    private Integer status;

    private String remark;

}
