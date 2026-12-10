package com.shiwensoft.frame.aigc.mapper;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AI 投标项目 Mapper 测试。
 *
 * @author pig
 * @date 2026-07-28
 */
class AiTenderProjectMapperTests {

	private static final String NAMESPACE = AiTenderProjectMapper.class.getName();

	private static final List<String> PROJECT_QUERY_IDS = List.of("selectProjectPage", "selectInScope",
			"selectCurrentInTenantForUpdate");

	@Test
	void projectQueriesShouldMapAutoIllustrationFlag() throws IOException {
		Configuration configuration = parseMapper();

		for (String queryId : PROJECT_QUERY_IDS) {
			MappedStatement statement = configuration.getMappedStatement(NAMESPACE + "." + queryId);
			assertThat(statement.getResultMaps().get(0).getResultMappings())
				.as(queryId + " 应显式映射自动配图开关")
				.anySatisfy(mapping -> {
					assertThat(mapping.getProperty()).isEqualTo("autoIllustration");
					assertThat(mapping.getColumn()).isEqualTo("auto_illustration_flag");
				});
		}
	}

	private Configuration parseMapper() throws IOException {
		Configuration configuration = new Configuration();
		try (InputStream input = getClass().getClassLoader().getResourceAsStream("mapper/AiTenderProjectMapper.xml")) {
			assertThat(input).as("AI 投标项目 Mapper XML").isNotNull();
			new XMLMapperBuilder(input, configuration, "mapper/AiTenderProjectMapper.xml",
					configuration.getSqlFragments()).parse();
		}
		return configuration;
	}

}
