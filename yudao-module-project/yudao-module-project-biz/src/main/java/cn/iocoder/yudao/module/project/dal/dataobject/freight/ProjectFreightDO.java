package cn.iocoder.yudao.module.project.dal.dataobject.freight;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
@TableName(value = "project_freight", autoResultMap = true)
@KeySequence("project_freight_seq")
@Data @EqualsAndHashCode(callSuper = true) @Builder @NoArgsConstructor @AllArgsConstructor
public class ProjectFreightDO extends TenantBaseDO {
    @TableId private Long id;
    private LocalDate occurDate;
    private String direction;
    private BigDecimal totalAmount;
    private BigDecimal effectiveTotalAmount;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;
    private String requestId;
    private Long operatorUserId;
}
