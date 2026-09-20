package cn.iocoder.yudao.module.project.service.dispatch;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Data
@Builder
public class ProjectDispatchRecordReqDTO {

    private Long projectId;

    private Long processTaskId;

    private String actionType;

    private Long fromOwnerDeptId;

    private Long fromOwnerUserId;

    private Long toOwnerDeptId;

    private Long toOwnerUserId;

    private BigDecimal transferProgress;

    private String fromOwnerDeptName;

    private String fromOwnerUserName;

    private String toOwnerDeptName;

    private String toOwnerUserName;

    private String reason;

    private Long operatorUserId;

    private Map<String, Object> customData;

    private Map<String, Object> beforeSnapshot;

    private Map<String, Object> afterSnapshot;

    private String operatorUserName;

    private String remark;

}
