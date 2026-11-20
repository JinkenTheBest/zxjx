package cn.iocoder.yudao.module.project.dal.dataobject.plan;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

/** Approved purchasing quantities are tracked per immutable submitted plan item. */
@TableName("project_plan_purchase_item")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPlanPurchaseItemDO extends ProjectTenantDO {
    @TableId
    private Long id;
    private Long planApprovalId;
    private Long materialId;
    private String ownerType;
    private Long projectId;
    private String materialName;
    private String specModel;
    private String unit;
    private Boolean manualMaterial;
    private BigDecimal qty;
    private BigDecimal unitPrice;
}
