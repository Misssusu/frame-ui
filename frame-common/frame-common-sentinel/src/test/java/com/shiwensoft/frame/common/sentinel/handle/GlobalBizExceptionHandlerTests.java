package com.shiwensoft.frame.common.sentinel.handle;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.util.R;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

import java.lang.reflect.Method;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalBizExceptionHandlerTests {

	@Test
	void dataAccessExceptionMustNotExposeSql() throws Exception {
		String sql = "select password, salt from sys_user where username = 'admin'";
		BadSqlGrammarException exception = new BadSqlGrammarException("query", sql, new SQLException("syntax error"));
		ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(GlobalBizExceptionHandler.class);
		Method method = resolver.resolveMethodByThrowable(exception);

		assertThat(method).isNotNull();
		try (Entry entry = SphU.entry("dataAccessExceptionMustNotExposeSql")) {
			R<?> result = (R<?>) method.invoke(new GlobalBizExceptionHandler(), exception);

			assertThat(result.getCode()).isEqualTo(CommonConstants.FAIL);
			assertThat(result.getMsg()).isEqualTo("数据库调用异常，请联系管理员处理");
			assertThat(result.getData()).isNull();
			assertThat(method.getAnnotation(ResponseStatus.class).value()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
			assertThat(entry.getError()).isSameAs(exception);
		}
	}

}
