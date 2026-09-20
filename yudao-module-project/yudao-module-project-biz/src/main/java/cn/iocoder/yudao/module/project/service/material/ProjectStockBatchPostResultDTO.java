package cn.iocoder.yudao.module.project.service.material;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBatchPostResultDTO {

    private String requestId;

    private List<Long> ledgerIds;

    private Map<String, Long> ledgerIdByIdempotencyKey;

    private Map<String, String> warehouseNameByIdempotencyKey;

}
