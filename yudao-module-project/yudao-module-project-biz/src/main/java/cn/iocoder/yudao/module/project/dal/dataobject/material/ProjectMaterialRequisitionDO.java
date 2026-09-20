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

import java.util.Map;

/**
 * Project material requisition.
 */
@TableName(value = "project_material_requisition", autoResultMap = true)
@KeySequence("project_material_requisition_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectMaterialRequisitionDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long rootApplyId;

    private Long parentApplyId;

    private Integer versionNo;

    private Boolean latestFlag;

    private String requisitionNo;

    private Long projectId;

    private Long planApprovalId;

    private Long applicantUserId;

    private Long applicantDeptId;

    private String reason;

    private String processInstanceId;

    private String approvalStatus;

    private String aiRiskLevel;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

}
