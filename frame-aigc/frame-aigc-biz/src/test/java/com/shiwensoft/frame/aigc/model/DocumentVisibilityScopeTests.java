package com.shiwensoft.frame.aigc.model;

import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link DocumentVisibilityScope} 单元测试。
 *
 * @author frame
 * @date 2026-08-10
 */
class DocumentVisibilityScopeTests {

	@Test
	void restrictedIdsCopiesInputList() {
		List<Long> ids = new ArrayList<>(List.of(1L));

		DocumentVisibilityScope scope = DocumentVisibilityScope.restrictedIds(ids);
		ids.add(2L);

		assertThat(scope.documentIds()).containsExactly(1L);
		assertThatThrownBy(() -> scope.documentIds().add(3L)).isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void restrictedIdsRejectsEmptyListInsteadOfEncodingDenyAll() {
		assertThatThrownBy(() -> DocumentVisibilityScope.restrictedIds(List.of()))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
