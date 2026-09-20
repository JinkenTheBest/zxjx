package cn.iocoder.yudao.module.project.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableLogic;
import lombok.Data;

import java.io.Serializable;

/**
 * Base class for project lightweight tables that only contain tenant/logical-delete columns, without audit columns.
 */
@Data
public abstract class ProjectTenantDO implements Serializable {

    private Long tenantId;

    @TableLogic
    private Boolean deleted;

}
