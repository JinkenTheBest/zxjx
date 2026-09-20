package cn.iocoder.yudao.module.project.controller.admin.material.vo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.Pattern;
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectInboundPageReqVO extends ProjectProductInboundPageReqVO {
    @Pattern(regexp = "acceptance|purchase", message = "入库类型必须为验收入库或采购入库")
    private String inboundType;
}
