package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectDispatchStatusEnum implements ArrayValuable<String> {

    PENDING_DISPATCH("pending_dispatch", "待分派"),
    DISPATCHED("dispatched", "已分派"),
    PRODUCING("producing", "生产中"),
    COMPLETED("completed", "已完成"),
    REASSIGNED("reassigned", "已改派"),
    WITHDRAWN("withdrawn", "已撤回");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectDispatchStatusEnum::getStatus)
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
