package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProjectRepairLaborRespVO {
    private Long id;
    private Long projectId;
    private Long ownerDeptId;
    private String ownerDeptName;
    private Long ownerUserId;
    private String ownerUserName;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal amount;
    private LocalDate feeDate;
    private Long operatorUserId;
    private String operatorName;
    private LocalDateTime createTime;
}
