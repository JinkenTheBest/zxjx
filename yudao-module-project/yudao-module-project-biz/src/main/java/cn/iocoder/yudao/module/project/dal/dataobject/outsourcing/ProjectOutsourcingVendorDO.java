package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Project outsourcing vendor.
 */
@TableName("project_outsourcing_vendor")
@KeySequence("project_outsourcing_vendor_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingVendorDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String vendorCode;

    @TableField("vendor_name")
    private String vendorName;

    private String status;

    private String contactName;

    private String contactPhone;

    private String taxNumber;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private BigDecimal defaultTaxRate;

    private String remark;

}
