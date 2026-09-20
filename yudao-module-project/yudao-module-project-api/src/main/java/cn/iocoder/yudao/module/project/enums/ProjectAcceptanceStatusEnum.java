package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAcceptanceStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待验收"),
    PROCESSING("processing", "验收中"),
    QUALIFIED("qualified", "验收合格"),
    UNQUALIFIED("unqualified", "验收不合格"),
    MIXED("mixed", "部分合格"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectAcceptanceStatusEnum::getStatus)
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
