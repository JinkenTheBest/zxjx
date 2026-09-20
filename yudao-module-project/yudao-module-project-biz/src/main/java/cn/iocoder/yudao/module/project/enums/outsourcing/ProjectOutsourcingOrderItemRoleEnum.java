package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingOrderItemRoleEnum implements ArrayValuable<String> {

    INPUT("INPUT", "投入物料"),
    OUTPUT("OUTPUT", "产出物料");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingOrderItemRoleEnum::getRole)
            .toArray(String[]::new);

    private final String role;
    private final String name;

    public static boolean isValid(String role) {
        return Arrays.stream(values()).anyMatch(item -> item.role.equals(role));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
