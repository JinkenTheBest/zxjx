package cn.iocoder.yudao.module.project.service.trace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectQualityTraceItemDTO {

    private Long itemId;
    private Long acceptanceId;
    private Long materialId;
    private BigDecimal quantity;

}
