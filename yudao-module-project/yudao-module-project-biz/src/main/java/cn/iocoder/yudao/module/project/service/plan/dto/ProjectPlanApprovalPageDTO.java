package cn.iocoder.yudao.module.project.service.plan.dto;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectPlanApprovalPageDTO extends PageParam {

    private String planNo;

    private Long projectId;

    private String planType;

    private Boolean purchaseOnly;

    private Boolean excludeFullyInbound;

    private String status;

    private Long applicantUserId;

    private Long applicantDeptId;

}
