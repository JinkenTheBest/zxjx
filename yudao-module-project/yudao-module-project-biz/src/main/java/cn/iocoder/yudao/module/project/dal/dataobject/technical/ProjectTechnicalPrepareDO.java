package cn.iocoder.yudao.module.project.dal.dataobject.technical;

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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Project technical preparation document.
 */
@TableName(value = "project_technical_prepare", autoResultMap = true)
@KeySequence("project_technical_prepare_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectTechnicalPrepareDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String prepareNo;

    private Long projectId;

    private Long technicalOwnerUserId;

    private String status;

    private String drawingUrl;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<ProjectTechnicalDrawingFile> drawingFiles;

    private String drawingDescription;

    private String processRequirement;

    private String technicalRequirement;

    private String safetyRequirement;

    private Long confirmUserId;

    private LocalDateTime confirmTime;

    private String returnReason;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> customData;

    private String remark;

}
