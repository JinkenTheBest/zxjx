package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutboundStatusEnum implements ArrayValuable<String> {

    DRAFT("draft", "草稿"),
    CONFIRMED("confirmed", "已确认"),
    PARTIAL_OUTBOUND("partial_outbound", "部分发货"),
    DELIVERED("delivered", "已发货"),
    SIGNED("signed", "已签收"),
    REVERSED("reversed", "已反冲"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutboundStatusEnum::getStatus)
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
