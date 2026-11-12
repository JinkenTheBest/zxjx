package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import lombok.Builder;
import lombok.Data;

/** 申请占量独立于验收记录/入库容量；编号与数量用字符串避免客户端精度丢失。 */
@Data
@Builder
public class ProjectAcceptanceApplicationCapacityRespVO {
    private String projectId;
    private String projectType;
    private String productQty;
    private String appliedQty;
    private String remainingQty;
}
