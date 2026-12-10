package com.shiwensoft.frame.mp.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.mp.entity.WxMsg;
import com.shiwensoft.frame.mp.service.WxMsgService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WxFansMsgControllerTests {

	@Test
	@SuppressWarnings({ "rawtypes", "unchecked" })
	void conversationQueryRestrictsMessagesToAccountAndFan() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), WxMsg.class);
		WxMsgService service = mock(WxMsgService.class);
		WxFansMsgController controller = new WxFansMsgController(service);
		WxMsg filter = new WxMsg();
		filter.setAppId("test-account");
		filter.setWxUserId(42L);
		Page<WxMsg> page = new Page<>(1, 20);

		controller.getWxMsgPage(page, filter);

		ArgumentCaptor<LambdaQueryWrapper<WxMsg>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
		verify(service).page(same(page), captor.capture());
		LambdaQueryWrapper<WxMsg> query = captor.getValue();
		assertThat(query.getSqlSegment()).contains("app_id =", "wx_user_id =");
		assertThat(query.getParamNameValuePairs()).containsValues("test-account", 42L);
	}

}
