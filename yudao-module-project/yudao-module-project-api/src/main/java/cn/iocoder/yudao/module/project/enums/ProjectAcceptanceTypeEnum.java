package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAcceptanceTypeEnum implements ArrayValuable<String> {

    INITIAL("initial", "初验"),
    REINSPECTION("reinspection", "复验");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectAcceptanceTypeEnum::getType)
            .toArray(String[]::new);

    private final String type;
    private final String name;

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(item -> item.type.equals(type));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
