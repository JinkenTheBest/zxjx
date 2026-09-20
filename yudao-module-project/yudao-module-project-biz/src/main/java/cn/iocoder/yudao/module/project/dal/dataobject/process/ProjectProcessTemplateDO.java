package cn.iocoder.yudao.module.project.dal.dataobject.process;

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
 * Project process template.
 */
@TableName("project_process_template")
@KeySequence("project_process_template_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProcessTemplateDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String templateCode;

    private String templateName;

    private Boolean enabled;

    private String remark;

}
