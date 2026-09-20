package cn.iocoder.yudao.module.project.dal.dataobject.operationlog;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.AbstractJsonTypeHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Project operation log.
 */
@TableName(value = "project_operation_log", autoResultMap = true)
@KeySequence("project_operation_log_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOperationLogDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private Long bizId;

    private Long projectId;

    private String actionType;

    private String actionName;

    private String reason;

    private Long operatorUserId;

    private Long operatorDeptId;

    private LocalDateTime operateTime;

    @TableField(typeHandler = SnapshotTypeHandler.class)
    private Map<String, Object> beforeSnapshot;

    @TableField(typeHandler = SnapshotTypeHandler.class)
    private Map<String, Object> afterSnapshot;

    private String remark;

    public static class SnapshotTypeHandler extends AbstractJsonTypeHandler<Object> {

        public SnapshotTypeHandler(Class<?> type) {
            super(type);
        }

        public SnapshotTypeHandler(Class<?> type, Field field) {
            super(type, field);
        }

        @Override
        public Object parse(String json) {
            return JsonUtils.parseObject(json, new TypeReference<Map<String, Object>>() {
            });
        }

        @Override
        public String toJson(Object obj) {
            return JsonUtils.toJsonString(obj);
        }

    }

}
