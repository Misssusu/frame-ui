package com.shiwensoft.frame.common.data.datascope;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DataScopeSqlInjectorTests {

	@Test
	void registersDataScopeAndJoinStatementsTogether() {
		MybatisConfiguration configuration = new MybatisConfiguration();
		GlobalConfig globalConfig = new GlobalConfig();
		globalConfig.setDbConfig(new GlobalConfig.DbConfig());
		globalConfig.setSqlInjector(new DataScopeSqlInjector());
		GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);

		configuration.addMapper(TestMapper.class);

		String namespace = TestMapper.class.getName() + ".";
		assertThat(configuration.getMappedStatementNames()).contains(namespace + "selectListByScope",
				namespace + "selectPageByScope", namespace + "selectCountByScope", namespace + "selectJoinList",
				namespace + "selectJoinPage", namespace + "selectJoinCount", namespace + "selectById");
	}

	interface TestMapper extends FrameBaseMapper<TestEntity> {
	}

	@TableName("injector_test")
	static class TestEntity {

		@TableId
		private Long id;

	}

}
