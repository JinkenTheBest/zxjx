package cn.iocoder.yudao.module.project.service.material;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.Valid;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBatchPostReqDTO {

    private String requestId;

    private String action;

    private String bizType;

    private Long bizId;

    @Valid
    private List<ProjectStockMutationDTO> mutations;

}
