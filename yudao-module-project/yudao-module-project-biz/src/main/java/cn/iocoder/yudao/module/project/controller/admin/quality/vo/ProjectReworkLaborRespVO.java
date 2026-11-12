package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProjectReworkLaborRespVO {
    private Long id;
    private Long reworkId;
    private Long projectId;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal costAmount;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;
    private String laborMonth;
    private String remark;
    private LocalDateTime createTime;
    private String creatorName;
}
