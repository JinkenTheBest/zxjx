package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class ProjectRepairLaborSummaryRespVO {
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal totalAmount;
    private Boolean locked;
    private String lockReason;
}
