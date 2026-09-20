package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Project product inbound document.
 */
@TableName(value = "project_product_inbound", autoResultMap = true)
@KeySequence("project_product_inbound_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProductInboundDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String inboundNo;

    private Long projectId;

    private String deliveryUnit;

    private LocalDate inboundDate;

    private String warehouseCode;

    private String warehouseName;

    private BigDecimal totalQty;

    private String status;

    private Long confirmUserId;

    private LocalDateTime confirmTime;

    private Boolean reversed;

    private Long reverseSourceId;

    private String reverseReason;

    private String idempotencyKey;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
