package cn.iocoder.yudao.module.project.service.material;

import lombok.Data;

/** 内部应用契约。幂等键代表同一次提交；拒绝后再次提交必须使用新键。 */
@Data
public class ProjectInboundReversalSubmitReqDTO {
    private String sourceType;
    private Long sourceDocumentId;
    private Long warehouseId;
    private String requestKey;
    private String reason;
}
