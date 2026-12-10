package com.shiwensoft.frame.admin.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.admin.api.dto.MessageNoticeDTO;
import com.shiwensoft.frame.admin.api.entity.SysMessageEntity;
import com.shiwensoft.frame.admin.api.entity.SysMessageRelationEntity;
import com.shiwensoft.frame.admin.mapper.SysMessageMapper;
import com.shiwensoft.frame.admin.mapper.SysMessageRelationMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SysMessageNoticeTests {

	@Test
	void flowNoticeUsesSharedMessageAndReceiverAndDeduplicatesRetries() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "notice"), SysMessageEntity.class);
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "relation"), SysMessageRelationEntity.class);
		var mapper = mock(SysMessageMapper.class);
		var relations = mock(SysMessageRelationMapper.class);
		var service = new SysMessageServiceImpl(null, null, relations, null, null, null, null);
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
		var saved = new AtomicReference<SysMessageEntity>();
		when(mapper.selectOne(any(LambdaQueryWrapper.class))).thenAnswer(invocation -> saved.get());
		when(mapper.insert(any(SysMessageEntity.class))).thenAnswer(invocation -> {
			SysMessageEntity entity = invocation.getArgument(0);
			entity.setId(123L);
			saved.set(entity);
			return 1;
		});
		var notice = new MessageNoticeDTO();
		notice.setCategory("1");
		notice.setTitle("待办:财务审批");
		notice.setContent("请打开审批任务处理");
		notice.setUserIds(List.of(1001L));
		notice.setBusinessType("FLOW_TASK");
		notice.setBusinessId("task-A");
		notice.setRequestKey("flow:event-A");
		assertThat(service.sendNotice(notice).getData()).isEqualTo(123L);
		assertThat(service.sendNotice(notice).getData()).isEqualTo(123L);
		verify(mapper, times(1)).insert(any(SysMessageEntity.class));
		assertThat(saved.get().getBusinessType()).isEqualTo("FLOW_TASK");
		assertThat(saved.get().getBusinessId()).isEqualTo("task-A");
		assertThat(saved.get().getRequestKey()).isEqualTo("flow:event-A");
		var recipient = ArgumentCaptor.forClass(SysMessageRelationEntity.class);
		verify(relations, times(1)).insert(recipient.capture());
		assertThat(recipient.getValue().getMsgId()).isEqualTo(123L);
		assertThat(recipient.getValue().getUserId()).isEqualTo(1001L);
	}
}
