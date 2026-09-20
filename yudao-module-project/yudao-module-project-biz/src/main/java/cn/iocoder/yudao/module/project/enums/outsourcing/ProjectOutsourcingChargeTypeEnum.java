package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingChargeTypeEnum implements ArrayValuable<String> {

    SERVICE_FEE("SERVICE_FEE", "服务费"),
    LOSS_DEDUCTION("LOSS_DEDUCTION", "损失扣款"),
    OTHER_ADJUSTMENT("OTHER_ADJUSTMENT", "其他调整");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingChargeTypeEnum::getType)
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
