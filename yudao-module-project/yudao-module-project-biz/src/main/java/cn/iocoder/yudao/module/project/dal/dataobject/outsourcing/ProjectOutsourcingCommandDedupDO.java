package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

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
 * Project outsourcing command deduplication record.
 */
@TableName(value = "project_outsourcing_command_dedup", autoResultMap = true)
@KeySequence("project_outsourcing_command_dedup_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingCommandDedupDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String requestId;

    private String action;

    private String businessType;

    private Long businessId;

    private String requestHash;

    private String status;

    private Long resultId;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> resultJson;

}
