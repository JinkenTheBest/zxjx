package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 实仓编码校验；项目只用于业务追踪，不构成库存余额维度。 */
@Slf4j
public final class ProjectSingleWarehouse {
    public static final Long PROJECT_ID = 0L;
    public static final String CODE = "default";
    public static final String NAME = "默认仓库";

    private ProjectSingleWarehouse() { }

    public static boolean isPhysical(String code) {
        return code != null && !code.trim().isEmpty()
                && !code.trim().regionMatches(true, 0, "outsourcing:", 0, 12);
    }

    public static String normalize(String code) {
        if (!isPhysical(code)) {
            log.warn("库存记账失败：缺少真实仓库或选择了外协虚拟仓，仓库编码={}", code);
            throw new ServiceException(BAD_REQUEST.getCode(), "库存记账失败：请选择真实仓库，外协虚拟仓不能记入库存余额");
        }
        return code.trim();
    }
}
