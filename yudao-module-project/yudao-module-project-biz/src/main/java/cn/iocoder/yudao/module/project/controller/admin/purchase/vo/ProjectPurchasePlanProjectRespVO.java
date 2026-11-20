package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
@Data
public class ProjectPurchasePlanProjectRespVO {
    private Long id;
    private String ownerType;
    private String projectName;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean fullyReceived;
}
