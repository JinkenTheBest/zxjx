package cn.iocoder.yudao.module.project.service.trace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectQualityTraceResultDTO {

    private Long projectId;
    private String projectCode;
    private String projectName;
    private String productName;
    private String specModel;
    private String customerName;
    private Boolean outboundBatchLinked;
    private List<ProjectQualityTraceEventDTO> events;

}
