package cn.iocoder.yudao.module.project.dal.dataobject.config;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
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
 * Project field permission.
 */
@TableName("project_field_permission")
@KeySequence("project_field_permission_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectFieldPermissionDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private String objectCode;

    private String fieldCode;

    private Long roleId;

    private Long userId;

    private String scene;

    private Boolean visible;

    private Boolean editable;

}
