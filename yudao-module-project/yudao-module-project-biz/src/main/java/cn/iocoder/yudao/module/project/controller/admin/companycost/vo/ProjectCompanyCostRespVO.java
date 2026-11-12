package cn.iocoder.yudao.module.project.controller.admin.companycost.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProjectCompanyCostRespVO {
    private Long id;
    private LocalDate occurDate;
    private String costType;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal amount;
    private String purpose;
    private String remark;
    private String sourceType;
    private Long sourceId;
    private Long sourceDocumentId;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private String sourceDocumentNo;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private String sourceExpenseMonth;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private String sourceExpenseType;
    private Long operatorUserId;
    private String operatorName;
    private LocalDateTime createTime;
}
