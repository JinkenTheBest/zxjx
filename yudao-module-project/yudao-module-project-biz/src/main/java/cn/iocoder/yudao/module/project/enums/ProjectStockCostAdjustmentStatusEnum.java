package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import java.util.Arrays;

/** 库存成本调整专属状态；状态转换由后续领域服务校验。 */
@Getter
@AllArgsConstructor
public enum ProjectStockCostAdjustmentStatusEnum implements ArrayValuable<String> {
    DRAFT("draft", "草稿"),
    WAREHOUSE_PENDING("warehouse_pending", "待仓库核对"),
    FINANCE_PENDING("finance_pending", "待财务审核"),
    POSTED("posted", "已入账"),
    REJECTED("rejected", "已拒绝");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ProjectStockCostAdjustmentStatusEnum::getStatus).toArray(String[]::new);
    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }
}
