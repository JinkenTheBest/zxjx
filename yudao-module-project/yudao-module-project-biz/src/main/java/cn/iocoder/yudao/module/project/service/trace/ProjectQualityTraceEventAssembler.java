package cn.iocoder.yudao.module.project.service.trace;

import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceEventDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceItemDTO;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ProjectQualityTraceEventAssembler {

    private static final Map<String, Integer> EVENT_ORDER = new HashMap<>();

    static {
        EVENT_ORDER.put("process_task", 10);
        EVENT_ORDER.put("handover", 20);
        EVENT_ORDER.put("acceptance", 30);
        EVENT_ORDER.put("rework", 40);
        EVENT_ORDER.put("inbound", 50);
        EVENT_ORDER.put("outbound", 60);
        EVENT_ORDER.put("signoff", 70);
    }

    private ProjectQualityTraceEventAssembler() {
    }

    static List<ProjectQualityTraceEventDTO> assemble(List<ProjectProcessTaskDO> tasks,
            List<ProjectProcessHandoverReviewDO> handovers,
            List<ProjectAcceptanceRecordDO> acceptances,
            List<ProjectReworkRecordDO> reworks,
            List<ProjectProductInboundDO> inbounds,
            List<ProjectProductInboundItemDO> inboundItems,
            List<ProjectProductOutboundDO> outbounds,
            List<ProjectProductOutboundItemDO> outboundItems,
            List<ProjectDeliverySignoffDO> signoffs) {
        List<ProjectQualityTraceEventDTO> events = new ArrayList<>();
        tasks.forEach(task -> events.add(toTaskEvent(task)));
        handovers.forEach(handover -> events.add(toHandoverEvent(handover)));
        acceptances.forEach(acceptance -> events.add(toAcceptanceEvent(acceptance)));
        reworks.forEach(rework -> events.add(toReworkEvent(rework)));
        Map<Long, List<ProjectProductInboundItemDO>> inboundItemsByInboundId = inboundItems.stream()
                .collect(Collectors.groupingBy(ProjectProductInboundItemDO::getInboundId));
        Map<Long, List<ProjectProductOutboundItemDO>> outboundItemsByOutboundId = outboundItems.stream()
                .collect(Collectors.groupingBy(ProjectProductOutboundItemDO::getOutboundId));
        inbounds.forEach(inbound -> events.add(toInboundEvent(inbound,
                inboundItemsByInboundId.getOrDefault(inbound.getId(), java.util.Collections.emptyList()))));
        outbounds.forEach(outbound -> events.add(toOutboundEvent(outbound,
                outboundItemsByOutboundId.getOrDefault(outbound.getId(), java.util.Collections.emptyList()))));
        signoffs.forEach(signoff -> events.add(toSignoffEvent(signoff)));
        events.sort(eventComparator());
        return events;
    }

    private static ProjectQualityTraceEventDTO toTaskEvent(ProjectProcessTaskDO task) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("process_task").eventId(task.getId()).eventNo(task.getProcessCode())
                .eventTime(firstNonNull(task.getStartTime(), task.getFinishTime(), task.getCreateTime()))
                .status(task.getStatus()).processTaskId(task.getId()).relationScope("project_process")
                .build();
    }

    private static ProjectQualityTraceEventDTO toHandoverEvent(ProjectProcessHandoverReviewDO handover) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("handover").eventId(handover.getId())
                .eventTime(firstNonNull(handover.getSubmittedAt(), handover.getReviewedAt(), handover.getCreateTime()))
                .status(handover.getStatus()).roundNo(handover.getReviewRound())
                .processTaskId(handover.getPreviousTaskId())
                .processTaskIds(distinctIds(java.util.Arrays.asList(
                        handover.getPreviousTaskId(), handover.getNextTaskId()), Function.identity()))
                .relationScope("process_task_pair")
                .build();
    }

    private static ProjectQualityTraceEventDTO toAcceptanceEvent(ProjectAcceptanceRecordDO acceptance) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("acceptance").eventId(acceptance.getId()).eventNo(acceptance.getAcceptanceNo())
                .eventTime(toDateTime(acceptance.getAcceptanceDate(), acceptance.getCreateTime()))
                .status(acceptance.getStatus()).result(acceptance.getResult()).quantity(acceptance.getBatchQty())
                .processTaskId(acceptance.getProcessTaskId()).acceptanceId(acceptance.getId())
                .sourceAcceptanceId(acceptance.getSourceAcceptanceId())
                .reworkId(acceptance.getReworkId()).relationScope("acceptance_batch")
                .build();
    }

    private static ProjectQualityTraceEventDTO toReworkEvent(ProjectReworkRecordDO rework) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("rework").eventId(rework.getId()).eventNo(rework.getReworkNo())
                .eventTime(firstNonNull(rework.getStartTime(), rework.getFinishTime(), rework.getCreateTime()))
                .status(rework.getStatus()).roundNo(rework.getRoundNo()).acceptanceId(rework.getAcceptanceId())
                .verifyAcceptanceId(rework.getVerifyAcceptanceId())
                .reworkId(rework.getId()).relationScope("acceptance_rework")
                .build();
    }

    private static ProjectQualityTraceEventDTO toInboundEvent(ProjectProductInboundDO inbound,
            List<ProjectProductInboundItemDO> items) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("inbound").eventId(inbound.getId()).eventNo(inbound.getInboundNo())
                .eventTime(firstNonNull(inbound.getConfirmTime(),
                        toDateTime(inbound.getInboundDate(), null), inbound.getCreateTime()))
                .status(inbound.getStatus()).quantity(inbound.getTotalQty()).inboundId(inbound.getId())
                .acceptanceIds(distinctIds(items, ProjectProductInboundItemDO::getAcceptanceRecordId))
                .materialIds(distinctIds(items, ProjectProductInboundItemDO::getMaterialId))
                .items(items.stream().map(item -> ProjectQualityTraceItemDTO.builder()
                        .itemId(item.getId()).acceptanceId(item.getAcceptanceRecordId())
                        .materialId(item.getMaterialId()).quantity(item.getQty()).build())
                        .collect(Collectors.toList()))
                .relationScope("acceptance_batch").build();
    }

    private static ProjectQualityTraceEventDTO toOutboundEvent(ProjectProductOutboundDO outbound,
            List<ProjectProductOutboundItemDO> items) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("outbound").eventId(outbound.getId()).eventNo(outbound.getOutboundNo())
                .eventTime(firstNonNull(outbound.getConfirmTime(),
                        toDateTime(outbound.getOutboundDate(), null), outbound.getCreateTime()))
                .status(outbound.getStatus()).quantity(outbound.getTotalQty()).outboundId(outbound.getId())
                .materialIds(distinctIds(items, ProjectProductOutboundItemDO::getMaterialId))
                .items(items.stream().map(item -> ProjectQualityTraceItemDTO.builder()
                        .itemId(item.getId()).materialId(item.getMaterialId()).quantity(item.getQty()).build())
                        .collect(Collectors.toList()))
                .relationScope("project_material").build();
    }

    private static ProjectQualityTraceEventDTO toSignoffEvent(ProjectDeliverySignoffDO signoff) {
        return ProjectQualityTraceEventDTO.builder()
                .eventType("signoff").eventId(signoff.getId()).eventNo(signoff.getSignoffNo())
                .eventTime(toDateTime(signoff.getSignoffDate(), signoff.getCreateTime()))
                .status(signoff.getStatus()).outboundId(signoff.getOutboundId())
                .relationScope("outbound").build();
    }

    private static <T> List<Long> distinctIds(List<T> records, Function<T, Long> idGetter) {
        return new ArrayList<>(records.stream().map(idGetter).filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private static Comparator<ProjectQualityTraceEventDTO> eventComparator() {
        return Comparator.comparing(ProjectQualityTraceEventDTO::getEventTime,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(event -> EVENT_ORDER.getOrDefault(event.getEventType(), Integer.MAX_VALUE))
                .thenComparing(ProjectQualityTraceEventDTO::getEventId,
                        Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private static LocalDateTime toDateTime(LocalDate date, LocalDateTime fallback) {
        return date == null ? fallback : date.atStartOfDay();
    }

    private static LocalDateTime firstNonNull(LocalDateTime first, LocalDateTime second, LocalDateTime third) {
        return first != null ? first : second != null ? second : third;
    }

}
