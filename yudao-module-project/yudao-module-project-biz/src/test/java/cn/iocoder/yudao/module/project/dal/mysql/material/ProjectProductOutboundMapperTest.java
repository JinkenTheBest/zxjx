package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProductOutboundMapperTest {

    @Test
    void testSumConfirmedQtyByProjectIdForUpdate_includesSignedOutbound() {
        ProjectProductOutboundMapper mapper = mock(ProjectProductOutboundMapper.class, CALLS_REAL_METHODS);
        when(mapper.selectObjs(any(QueryWrapper.class))).thenReturn(Collections.singletonList(BigDecimal.ZERO));

        mapper.sumConfirmedQtyByProjectIdForUpdate(10L);

        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper).selectObjs(queryCaptor.capture());
        QueryWrapper query = queryCaptor.getValue();
        query.getSqlSegment();
        Map<String, Object> parameters = query.getParamNameValuePairs();
        assertTrue(parameters.containsValue(ProjectOutboundStatusEnum.CONFIRMED.getStatus()));
        assertTrue(parameters.containsValue(ProjectOutboundStatusEnum.SIGNED.getStatus()));
        assertFalse(parameters.containsValue(ProjectOutboundStatusEnum.REVERSED.getStatus()));
    }

}
