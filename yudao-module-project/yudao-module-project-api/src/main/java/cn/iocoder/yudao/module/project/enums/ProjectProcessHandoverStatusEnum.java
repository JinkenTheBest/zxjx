package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectProcessHandoverStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待审核"),
    APPROVED("approved", "已通过"),
    REJECTED("rejected", "已驳回");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectProcessHandoverStatusEnum::getStatus)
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
