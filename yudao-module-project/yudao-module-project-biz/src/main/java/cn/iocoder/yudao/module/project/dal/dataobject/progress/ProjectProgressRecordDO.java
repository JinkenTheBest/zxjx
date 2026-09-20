package cn.iocoder.yudao.module.project.dal.dataobject.progress;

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
import java.util.List;
import java.util.Map;

/**
 * Project progress record.
 */
@TableName(value = "project_progress_record", autoResultMap = true)
@KeySequence("project_progress_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProgressRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long projectId;

    private LocalDate reportDate;

    private BigDecimal progressPercent;

    private String projectStatus;

    private String content;

    private String problemDesc;

    private String handleMeasure;

    private String nextPlan;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> attachmentUrls;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

}
