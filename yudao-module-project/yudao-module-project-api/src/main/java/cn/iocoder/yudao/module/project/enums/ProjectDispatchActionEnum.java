package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectDispatchActionEnum implements ArrayValuable<String> {

    DISPATCH("dispatch", "派工"),
    SUPPLEMENT("supplement", "补派"),
    REASSIGN("reassign", "改派"),
    WITHDRAW("withdraw", "撤回");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectDispatchActionEnum::getAction)
            .toArray(String[]::new);

    private final String action;
    private final String name;

    public static boolean isValid(String action) {
        return Arrays.stream(values()).anyMatch(item -> item.action.equals(action));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
