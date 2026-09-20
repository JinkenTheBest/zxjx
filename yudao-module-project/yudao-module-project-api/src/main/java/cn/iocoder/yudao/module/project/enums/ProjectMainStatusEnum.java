package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectMainStatusEnum implements ArrayValuable<String> {

    DRAFT("draft", "草稿"),
    OPENED("opened", "已开单"),
    TECHNICAL_PREPARING("technical_preparing", "技术准备中"),
    TECHNICAL_CONFIRMED("technical_confirmed", "技术已确认"),
    PENDING_DISPATCH("pending_dispatch", "待分派"),
    DISPATCHED("dispatched", "已分派"),
    PRODUCING("producing", "生产中"),
    PENDING_ACCEPTANCE("pending_acceptance", "待验收"),
    REWORKING("reworking", "返修中"),
    PENDING_INBOUND("pending_inbound", "待入库"),
    PARTIAL_INBOUND("partial_inbound", "部分入库"),
    PENDING_OUTBOUND("pending_outbound", "待发货"),
    PARTIAL_OUTBOUND("partial_outbound", "部分发货"),
    DELIVERED("delivered", "已发货"),
    WARRANTY("warranty", "售后/质保中"),
    COMPLETED("completed", "已完成"),
    CANCELLED("cancelled", "已取消"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectMainStatusEnum::getStatus)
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
