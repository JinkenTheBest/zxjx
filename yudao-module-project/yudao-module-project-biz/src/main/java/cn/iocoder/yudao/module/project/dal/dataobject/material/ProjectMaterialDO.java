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
import java.util.Map;

/**
 * Project material archive.
 */
@TableName(value = "project_material", autoResultMap = true)
@KeySequence("project_material_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectMaterialDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String materialCode;

    private String materialName;

    private String specModel;

    private String unit;

    private BigDecimal safeStock;

    private BigDecimal maxStock;

    private BigDecimal currentStock;

    private BigDecimal availableStock;

    private BigDecimal referencePrice;
    private BigDecimal taxRate;
    private BigDecimal netReferencePrice;

    private String warningLevel;

    private Integer status;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

}
