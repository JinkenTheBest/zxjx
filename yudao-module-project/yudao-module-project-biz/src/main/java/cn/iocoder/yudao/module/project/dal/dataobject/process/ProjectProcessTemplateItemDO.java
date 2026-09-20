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

import java.math.BigDecimal;

/**
 * Project process template item.
 */
@TableName("project_process_template_item")
@KeySequence("project_process_template_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProcessTemplateItemDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long templateId;

    private String processCode;

    private String processName;

    private Integer sortNo;

    private BigDecimal weightPercent;

    private Long defaultOwnerDeptId;

    private Long defaultOwnerUserId;

    private String remark;

}
