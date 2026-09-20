package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectTechnicalPrepareStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待确认"),
    CONFIRMED("confirmed", "已确认"),
    RETURNED("returned", "已退回"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectTechnicalPrepareStatusEnum::getStatus)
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
