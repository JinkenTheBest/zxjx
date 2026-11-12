package cn.iocoder.yudao.module.project.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.time.LocalDate;

@TableName("project_customer")
@KeySequence("project_customer_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCustomerDO extends TenantBaseDO {
    @TableId
    private Long id;
    private String customerName;
    private LocalDate customerDate;
}
