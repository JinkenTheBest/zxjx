package cn.iocoder.yudao.module.project.service.trace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectQualityTraceQueryDTO {

    private Long projectId;
    private String productName;
    private String acceptanceNo;
    private String customerName;
    private Long processTaskId;

    @Builder.Default
    private Integer pageNo = 1;
    @Builder.Default
    private Integer pageSize = 10;

}
