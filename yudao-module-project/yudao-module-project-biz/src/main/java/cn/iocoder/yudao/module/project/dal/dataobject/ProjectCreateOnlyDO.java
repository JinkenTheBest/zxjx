package cn.iocoder.yudao.module.project.dal.dataobject;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.JdbcType;

import java.time.LocalDateTime;

/**
 * Base class for project ledger/result tables that have creation and logical-delete columns only.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public abstract class ProjectCreateOnlyDO extends ProjectTenantDO {

    @TableField(fill = FieldFill.INSERT, jdbcType = JdbcType.VARCHAR)
    private String creator;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

}
