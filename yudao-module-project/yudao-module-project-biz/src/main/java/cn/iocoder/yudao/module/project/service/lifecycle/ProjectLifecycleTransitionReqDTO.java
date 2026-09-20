package cn.iocoder.yudao.module.project.service.lifecycle;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectLifecycleTransitionReqDTO {

    private Long projectId;

    private String targetStatus;

    private String actionType;

    private String actionName;

    private String reason;

    private Long operatorUserId;

    private Long operatorDeptId;

    private String remark;

}
