package cn.iocoder.yudao.module.project.dal.dataobject.warranty;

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

/** Independent warranty and after-sales case persisted from a delivery signoff source. */
@TableName(value = "project_warranty_case", autoResultMap = true)
@KeySequence("project_warranty_case_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectWarrantyDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long signoffId;
    private Long projectId;
    private LocalDate warrantyStartDate;
    private LocalDate warrantyEndDate;
    private String warrantyStatus;
    private String afterSaleStatus;
    private Long responsibleUserId;
    private String problem;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentRefs;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Map<String, Object>> handlingRecords;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Map<String, Object>> history;

    private Integer version;
}
