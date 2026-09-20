package cn.iocoder.yudao.module.project.dal.dataobject.delivery;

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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Project delivery signoff.
 */
@TableName(value = "project_delivery_signoff", autoResultMap = true)
@KeySequence("project_delivery_signoff_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectDeliverySignoffDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String signoffNo;

    private Long projectId;

    private Long outboundId;

    private String customerName;

    private String signoffUser;

    private LocalDate signoffDate;

    private String status;

    private LocalDate warrantyStartDate;

    private LocalDate warrantyEndDate;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
