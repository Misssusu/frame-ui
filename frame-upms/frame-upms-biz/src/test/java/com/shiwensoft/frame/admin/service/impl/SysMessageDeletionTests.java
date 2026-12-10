package com.shiwensoft.frame.admin.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.admin.api.entity.SysMessageRelationEntity;
import com.shiwensoft.frame.admin.api.entity.SysMessageEntity;
import com.shiwensoft.frame.admin.api.dto.FlowMessageRemovalDTO;
import com.shiwensoft.frame.admin.mapper.SysMessageMapper;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import com.shiwensoft.frame.admin.mapper.SysMessageRelationMapper;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SysMessageDeletionTests {

    @Test
    void deletesOnlyTheCurrentUsersReceipt() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "relation"), SysMessageRelationEntity.class);
        var relations = mock(SysMessageRelationMapper.class);
        var service = new SysMessageServiceImpl(null, null, relations, null, null, null, null);
        var user = mock(FrameUser.class);
        when(user.getId()).thenReturn(1001L);
        try {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
            assertThat(service.removeUserMessage(123L)).isTrue();
        } finally {
            SecurityContextHolder.clearContext();
        }
        var condition = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(relations).delete(condition.capture());
        assertThat(condition.getValue().getSqlSegment()).contains("msg_id =", "user_id =");
        assertThat(condition.getValue().getParamNameValuePairs().values()).containsExactlyInAnyOrder(123L, 1001L);
        verifyNoMoreInteractions(relations);

        // 流程撤销必须同时匹配任务、事件和接收人，不能误删新分配的通知。
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "message"), SysMessageEntity.class);
        var messages = mock(SysMessageMapper.class);
        ReflectionTestUtils.setField(service, "baseMapper", messages);
        var message = new SysMessageEntity();
        message.setId(456L);
        when(messages.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(message));
        var removal = new FlowMessageRemovalDTO();
        removal.setTaskId("task-A");
        removal.setRequestKey("flow:event-A");
        removal.setUserId(1002L);
        service.removeFlowNotice(removal);
        var messageCondition = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(messages).selectList(messageCondition.capture());
        assertThat(messageCondition.getValue().getSqlSegment()).contains("business_type =", "business_id =", "request_key =");
        assertThat(messageCondition.getValue().getParamNameValuePairs().values())
                .containsExactlyInAnyOrder("FLOW_TASK", "task-A", "flow:event-A");
        verify(relations, times(2)).delete(condition.capture());
        assertThat(condition.getValue().getSqlSegment()).contains("msg_id =", "user_id =");
        assertThat(condition.getValue().getParamNameValuePairs().values()).containsExactlyInAnyOrder(456L, 1002L);
    }
}
