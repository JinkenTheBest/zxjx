package cn.iocoder.yudao.module.project.dal.dataobject.ai;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Tenant-bound Qwen connection configuration.
 */
@TableName("project_ai_qwen_credential")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectAiQwenCredentialDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String apiKey;

    private String apiHost;
    private String chatModel;
    private String embeddingModel;

}
