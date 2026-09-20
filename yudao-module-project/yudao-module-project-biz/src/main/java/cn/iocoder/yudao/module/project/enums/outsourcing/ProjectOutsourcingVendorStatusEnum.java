package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingVendorStatusEnum implements ArrayValuable<String> {

    ACTIVE("ACTIVE", "启用"),
    DISABLED("DISABLED", "停用");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingVendorStatusEnum::getStatus)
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
