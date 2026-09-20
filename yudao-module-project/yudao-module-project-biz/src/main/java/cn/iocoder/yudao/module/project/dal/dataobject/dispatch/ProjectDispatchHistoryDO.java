package cn.iocoder.yudao.module.project.dal.dataobject.dispatch;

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
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Project dispatch history.
 */
@TableName(value = "project_dispatch_history", autoResultMap = true)
@KeySequence("project_dispatch_history_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectDispatchHistoryDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long projectId;

    private Long processTaskId;

    private String actionType;

    private Long fromOwnerDeptId;

    private Long fromOwnerUserId;

    private Long toOwnerDeptId;

    private Long toOwnerUserId;

    private BigDecimal transferProgress;

    private String fromOwnerDeptName;

    private String fromOwnerUserName;

    private String toOwnerDeptName;

    private String toOwnerUserName;

    private String reason;

    private Long operatorUserId;

    private LocalDateTime operateTime;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> beforeSnapshot;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> afterSnapshot;

    private String operatorUserName;

    private String remark;

}
