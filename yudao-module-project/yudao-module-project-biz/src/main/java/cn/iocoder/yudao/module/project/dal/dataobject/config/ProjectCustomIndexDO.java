package cn.iocoder.yudao.module.project.dal.dataobject.config;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Project custom field search index.
 */
@TableName("project_custom_index")
@KeySequence("project_custom_index_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCustomIndexDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private String objectCode;

    private Long dataId;

    private String fieldCode;

    private String fieldValueText;

    private BigDecimal fieldValueNumber;

    private LocalDate fieldValueDate;

    private LocalDateTime fieldValueDatetime;

}
