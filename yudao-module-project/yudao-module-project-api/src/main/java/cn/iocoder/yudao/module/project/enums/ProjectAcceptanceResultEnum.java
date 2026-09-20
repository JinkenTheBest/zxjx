package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAcceptanceResultEnum implements ArrayValuable<String> {

    QUALIFIED("qualified", "合格"),
    UNQUALIFIED("unqualified", "不合格"),
    MIXED("mixed", "部分合格");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectAcceptanceResultEnum::getResult)
            .toArray(String[]::new);

    private final String result;
    private final String name;

    public static boolean isValid(String result) {
        return Arrays.stream(values()).anyMatch(item -> item.result.equals(result));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
