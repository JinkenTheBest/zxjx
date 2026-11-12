package cn.iocoder.yudao.module.project.controller.admin.material.vo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectInboundRespVO extends ProjectProductInboundRespVO {
    private String inboundType;
    private String ownerType;
    private BigDecimal totalQty;
    private Long planApprovalId;
    private String planNo;
}
