package cn.iocoder.yudao.module.project.service.labor;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class ProjectProcessLaborServiceTest {
 private final ProjectProcessLaborService service=new ProjectProcessLaborService();
 private final ProjectProcessLaborMapper mapper=mock(ProjectProcessLaborMapper.class);
 private final ProjectCostLedgerPostingService posting=mock(ProjectCostLedgerPostingService.class);
 private final List<ProjectProcessLaborDO> rows=new ArrayList<>();
 private ProjectProcessTaskDO task;
 @BeforeEach void setup(){
  ReflectionTestUtils.setField(service,"laborMapper",mapper); ReflectionTestUtils.setField(service,"postingService",posting);
  task=ProjectProcessTaskDO.builder().id(2L).projectId(1L).ownerDeptId(3L).ownerUserId(4L).initialLaborAmount(new BigDecimal("300")).build();
  when(mapper.selectByTaskId(2L)).thenAnswer(i->new ArrayList<>(rows));
  when(mapper.selectByRequest(anyLong(),anyLong(),anyString())).thenAnswer(i->rows.stream().filter(r->Objects.equals(r.getRequestId(),i.getArgument(2))&&Objects.equals(r.getOperatorUserId(),i.getArgument(1))).findFirst().orElse(null));
  when(mapper.insert(any(ProjectProcessLaborDO.class))).thenAnswer(i->{ProjectProcessLaborDO r=i.getArgument(0);r.setId((long)rows.size()+1);rows.add(r);return 1;});
  when(mapper.updateById(any(ProjectProcessLaborDO.class))).thenReturn(1); when(posting.post(any())).thenReturn(90L);
 }
 @Test void pendingAccumulatesWithoutPostingAndPreservesOriginalOwner(){
  service.preserveInitial(task); service.recordAdditional(task,5L,6L,7L,"supplement","a",new BigDecimal("100"),LocalDate.now(),"r1",11L);
  task.setOwnerUserId(6L); service.preserveInitial(task);
  service.recordAdditional(task,5L,8L,7L,"reassign","b",new BigDecimal("50"),LocalDate.now(),"r2",12L);
  assertEquals(3,rows.size()); assertEquals(4L,rows.get(0).getOwnerUserId());
  assertEquals(new BigDecimal("450"),rows.get(2).getTotalLaborAmount()); verifyNoInteractions(posting);
 }
 @Test void startedOrPausedPostsOperationMonthDespiteFutureFeeDate(){
  task.setStartTime(LocalDateTime.now().minusMonths(1)); task.setStatus("paused");
  service.recordAdditional(task,5L,6L,7L,"reassign","a",new BigDecimal("100"),LocalDate.now().plusMonths(1),"r1",11L);
  verify(posting).post(argThat(p->p.getOccurDate().equals(LocalDate.now(ZoneId.of("Asia/Shanghai")))&&p.getPersonId().equals(6L)&&p.getAmount().compareTo(new BigDecimal("100"))==0&&p.getSourceType().equals("process_dispatch_labor")));
 }
 @Test void retryMatchesWholePayloadAndNeverRepeatsPosting(){
  task.setStartTime(LocalDateTime.now()); LocalDate date=LocalDate.now();
  service.recordAdditional(task,5L,6L,7L,"reassign","a",new BigDecimal("100"),date,"r1",11L);
  assertTrue(service.isRetry(task,5L,6L,7L,"reassign","a",new BigDecimal("100.00"),date,"r1"));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,8L,7L,"reassign","a",new BigDecimal("100"),date,"r1"));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"supplement","a",new BigDecimal("100"),date,"r1"));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"reassign","changed",new BigDecimal("100"),date,"r1"));
  verify(posting,times(1)).post(any());
 }
 @Test void validatesDatesAmountsAndIncompleteFields(){
  for(BigDecimal a:Arrays.asList(new BigDecimal("-1"),new BigDecimal(".001"),new BigDecimal("10000000000000000")))
   assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"reassign","a",a,LocalDate.now(),"r1"));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"reassign","a",BigDecimal.ONE,LocalDate.now().minusDays(1),"r1"));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"reassign","a",BigDecimal.ONE,null,null));
  assertFalse(service.isRetry(task,5L,6L,7L,"reassign","a",null,null,null)); verifyNoInteractions(posting);
 }
 @Test void failedPostingIsNotSuccess(){
  task.setStartTime(LocalDateTime.now()); when(posting.post(any())).thenReturn(null);
  assertThrows(ServiceException.class,()->service.recordAdditional(task,5L,6L,7L,"reassign",null,BigDecimal.ONE,LocalDate.now(),"r1",11L));
 }
 @Test void actualStartPostsEachFactOnceAndKeepsOriginalMonthAndOwner(){
  service.preserveInitial(task);
  service.recordAdditional(task,5L,6L,7L,"reassign","a",new BigDecimal("100"),LocalDate.now().plusMonths(2),"r1",11L);
  LocalDateTime start=LocalDateTime.of(2026,7,31,23,59);
  service.postAtStart(task,start);service.postAtStart(task,start.plusMonths(2));
  verify(posting,times(2)).post(any());
  verify(posting).post(argThat(p->p.getPersonId().equals(4L)&&p.getAmount().compareTo(new BigDecimal("300"))==0&&p.getOccurDate().equals(start.toLocalDate())&&p.getSourceType().equals("process_initial_labor")));
  verify(posting).post(argThat(p->p.getPersonId().equals(6L)&&p.getAmount().compareTo(new BigDecimal("100"))==0&&p.getOccurDate().equals(start.toLocalDate())&&p.getSourceType().equals("process_dispatch_labor")));
 }
 @Test void taxedInitialAndIndependentAdditionalKeepRawFactsAndPostEffectiveValuesOnce(){
  task.setInitialLaborAmount(new BigDecimal("113"));
  task.setTaxRate(new BigDecimal("13"));
  task.setNetInitialLaborAmount(new BigDecimal("100.00000000"));
  LocalDate requested = LocalDate.of(2026,8,1);
  LocalDateTime start = requested.plusDays(1).atStartOfDay();
  BigDecimal gross = new BigDecimal("106");
  BigDecimal rate = new BigDecimal("6");
  service.preserveInitial(task);
  service.recordAdditional(task,5L,6L,7L,"supplement","a",gross,rate,requested,"taxed",11L,requested);
  assertTrue(service.isRetry(task,5L,6L,7L,"supplement","a",gross,new BigDecimal("6.000"),requested,"taxed",requested));
  assertThrows(ServiceException.class,()->service.isRetry(task,5L,6L,7L,"supplement","a",gross,BigDecimal.ZERO,requested,"taxed",requested));
  assertEquals(new BigDecimal("113"),rows.get(0).getAmount());
  assertEquals(new BigDecimal("13"),rows.get(0).getTaxRate());
  assertEquals(gross,rows.get(1).getAmount());
  assertEquals(rate,rows.get(1).getTaxRate());
  assertEquals(new BigDecimal("100.00000000"),rows.get(1).getNetAmount());
  assertEquals(new BigDecimal("200.00000000"),rows.get(1).getTotalLaborAmount());
  service.postAtStart(task,start);
  service.postAtStart(task,start.plusDays(1));
  verify(posting,times(2)).post(argThat(p->p.getAmount().compareTo(new BigDecimal("100"))==0
   &&p.getOccurDate().equals(start.toLocalDate())));
  verify(posting,times(2)).post(any());
 }
 @Test void missingInitialSnapshotCannotInventZeroCostAtFirstStart(){
  task.setInitialLaborAmount(null);
  assertThrows(ServiceException.class,()->service.postAtStart(task,LocalDateTime.now()));
  assertTrue(rows.isEmpty());verifyNoInteractions(posting);
 }

}