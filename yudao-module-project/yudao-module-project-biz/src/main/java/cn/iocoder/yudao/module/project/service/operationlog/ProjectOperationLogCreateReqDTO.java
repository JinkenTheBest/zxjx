package cn.iocoder.yudao.module.project.service.operationlog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOperationLogCreateReqDTO {

    private String objectCode;

    private Long bizId;

    private Long projectId;

    private String actionType;

    private String actionName;

    private String reason;

    private Long operatorUserId;

    private Long operatorDeptId;

    private Map<String, Object> beforeSnapshot;

    private Map<String, Object> afterSnapshot;

    private String remark;

}
