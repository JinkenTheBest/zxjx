package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingLossResponsibilityEnum implements ArrayValuable<String> {

    COMPANY("COMPANY", "本公司"),
    VENDOR("VENDOR", "供应商");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingLossResponsibilityEnum::getResponsibility)
            .toArray(String[]::new);

    private final String responsibility;
    private final String name;

    public static boolean isValid(String responsibility) {
        return Arrays.stream(values()).anyMatch(item -> item.responsibility.equals(responsibility));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
