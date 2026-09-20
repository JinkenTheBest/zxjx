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
 * Project product outbound document.
 */
@TableName(value = "project_product_outbound", autoResultMap = true)
@KeySequence("project_product_outbound_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProductOutboundDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String outboundNo;

    private Long projectId;

    private String customerName;

    private LocalDate outboundDate;

    private String vehicleNo;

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

    private String signoffStatus;

    private LocalDateTime signoffTime;

    private LocalDate warrantyStartDate;

    private LocalDate warrantyEndDate;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
