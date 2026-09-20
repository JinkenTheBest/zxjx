package cn.iocoder.yudao.module.project.dal.dataobject.attachment;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * Project attachment record.
 */
@TableName("project_attachment_record")
@KeySequence("project_attachment_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAttachmentRecordDO extends TenantBaseDO {

    @TableId
    private Long id;

    private String objectCode;

    private Long bizId;

    private Long projectId;

    private String fileName;

    private String fileUrl;

    private String fileType;

    private Long fileSize;

    private Long uploadUserId;

    private LocalDateTime uploadTime;

    private String remark;

}
