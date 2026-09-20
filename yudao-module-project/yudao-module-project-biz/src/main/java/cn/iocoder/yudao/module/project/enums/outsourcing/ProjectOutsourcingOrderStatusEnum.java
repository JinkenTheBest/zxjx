package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingOrderStatusEnum implements ArrayValuable<String> {

    DRAFT("DRAFT", "草稿"),
    RELEASED("RELEASED", "已下达"),
    IN_PROGRESS("IN_PROGRESS", "进行中"),
    PARTIALLY_RECEIVED("PARTIALLY_RECEIVED", "部分收货"),
    PENDING_RECONCILIATION("PENDING_RECONCILIATION", "待对账"),
    RECONCILED("RECONCILED", "已对账"),
    CANCELLED("CANCELLED", "已取消");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingOrderStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    public static boolean isValid(String status) {
        return Arrays.stream(values()).anyMatch(item -> item.status.equals(status));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
