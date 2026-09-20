package cn.iocoder.yudao.module.project.service.material;

import javax.validation.Valid;

public interface ProjectStockBalanceService {

    void increaseStock(@Valid ProjectStockAdjustReqDTO reqDTO);

    void decreaseStock(@Valid ProjectStockAdjustReqDTO reqDTO);

}
