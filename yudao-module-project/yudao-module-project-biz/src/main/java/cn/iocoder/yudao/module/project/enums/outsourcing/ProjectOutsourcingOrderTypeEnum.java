package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingOrderTypeEnum implements ArrayValuable<String> {

    PROCESSING("PROCESSING", "委外加工"),
    REPAIR("REPAIR", "委外维修");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingOrderTypeEnum::getType)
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
