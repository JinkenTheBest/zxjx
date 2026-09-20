package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingReceiptItemTypeEnum implements ArrayValuable<String> {

    PROCESSED_OUTPUT("PROCESSED_OUTPUT", "加工产出"),
    INPUT_CONSUMPTION("INPUT_CONSUMPTION", "投入消耗"),
    UNUSED_INPUT_RETURN("UNUSED_INPUT_RETURN", "余料退回"),
    REPAIRED_RETURN("REPAIRED_RETURN", "维修返还");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingReceiptItemTypeEnum::getType)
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
