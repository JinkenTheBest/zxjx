package cn.iocoder.yudao.module.project.service.trace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectQualityTraceEventDTO {

    private String eventType;
    private Long eventId;
    private String eventNo;
    private LocalDateTime eventTime;
    private String status;
    private String result;
    private BigDecimal quantity;
    private Integer roundNo;
    private Long processTaskId;
    private List<Long> processTaskIds;
    private Long acceptanceId;
    private Long sourceAcceptanceId;
    private Long verifyAcceptanceId;
    private Long reworkId;
    private Long inboundId;
    private Long outboundId;
    private List<Long> acceptanceIds;
    private List<Long> materialIds;
    private List<ProjectQualityTraceItemDTO> items;
    private String relationScope;

}
