package cn.iocoder.yudao.module.project.service.material;

import javax.validation.Valid;

public interface ProjectStockBatchPostingService {

    ProjectStockBatchPostResultDTO postBatch(@Valid ProjectStockBatchPostReqDTO reqDTO);

}
