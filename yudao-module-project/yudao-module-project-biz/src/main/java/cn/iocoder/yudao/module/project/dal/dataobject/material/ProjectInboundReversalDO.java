package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.time.LocalDateTime;

/** 每次数量冲销申请独立保存；拒绝后不覆盖原申请或原审批实例。 */
@TableName("project_inbound_reversal")
@Data @EqualsAndHashCode(callSuper = true) @Builder @NoArgsConstructor @AllArgsConstructor
public class ProjectInboundReversalDO extends TenantBaseDO {
    public static final String OBJECT_CODE = "project_inbound_reversal";
    public static final String BUSINESS_PREFIX = "inbound_reversal:";
    @TableId private Long id;
    private String sourceType;
    private Long sourceDocumentId;
    private String sourceNo;
    private Long warehouseId;
    private Long projectId;
    private String requestKey;
    private String reason;
    private Long applicantUserId;
    private LocalDateTime submitTime;
    private String processDefinitionKey;
    private String processInstanceId;
    private String approvalStatus;
    private Long decisionUserId;
    private String decisionReason;
    private LocalDateTime decisionTime;
}
