package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.admin.api.feign.RemoteRoleService;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentRoleMapper;
import com.shiwensoft.frame.aigc.support.handler.rag.DocumentVisibilityScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiDocumentRoleServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026-08-10
 */
@ExtendWith(MockitoExtension.class)
class AiDocumentRoleServiceImplTests {

	@Mock
	private AiDocumentRoleMapper mapper;

	private AiDocumentRoleServiceImpl service;

	@BeforeEach
	void setUp() {
		service = spy(new AiDocumentRoleServiceImpl(mock(RemoteRoleService.class)));
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
	}

	@Test
	void resolveReturnsDenyAllWhenDatasetHasNoDocuments() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of());

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of(1L));

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.DENY_ALL);
		assertThat(scope.documentIds()).isEmpty();
	}

	@Test
	void resolveReturnsUnrestrictedWhenNoDocumentHasRoleRestriction() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of(row(100L, null), row(101L, null)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of());

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.UNRESTRICTED);
		assertThat(scope.documentIds()).isEmpty();
	}

	@Test
	void resolveReturnsUnrestrictedAndMatchedDocumentsWhenRestrictionsExist() {
		when(mapper.selectDocumentRoleRows(10L))
			.thenReturn(List.of(row(100L, null), row(101L, 1L), row(101L, 2L), row(102L, 3L)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of(2L));

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.RESTRICTED_IDS);
		assertThat(scope.documentIds()).containsExactly(100L, 101L);
	}

	@Test
	void resolveReturnsOnlyUnrestrictedDocumentsForCallerWithoutRoles() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of(row(100L, null), row(101L, 1L)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of());

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.RESTRICTED_IDS);
		assertThat(scope.documentIds()).containsExactly(100L);
	}

	@Test
	void resolveTreatsNullRoleCollectionAsNoRoles() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of(row(100L, null), row(101L, 1L)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, null);

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.RESTRICTED_IDS);
		assertThat(scope.documentIds()).containsExactly(100L);
	}

	@Test
	void resolveReturnsDenyAllWhenEveryDocumentIsRestrictedAndNoRoleMatches() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of(row(100L, 1L), row(101L, 2L)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of(3L));

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.DENY_ALL);
		assertThat(scope.documentIds()).isEmpty();
	}

	@Test
	void resolveKeepsRestrictedModeEvenWhenCallerCanAccessEveryDocument() {
		when(mapper.selectDocumentRoleRows(10L)).thenReturn(List.of(row(100L, 1L), row(101L, 1L)));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of(1L));

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.RESTRICTED_IDS);
		assertThat(scope.documentIds()).containsExactly(100L, 101L);
	}

	@Test
	void resolveFailsClosedWhenRoleRowsCannotBeQueried() {
		when(mapper.selectDocumentRoleRows(10L)).thenThrow(new IllegalStateException("database unavailable"));

		DocumentVisibilityScope scope = service.resolveDocumentVisibility(10L, List.of(1L));

		assertThat(scope.mode()).isEqualTo(DocumentVisibilityScope.Mode.DENY_ALL);
		assertThat(scope.documentIds()).isEmpty();
	}

	@Test
	@SuppressWarnings("unchecked")
	void replaceRoleIdsDeletesOldRowsAndBatchSavesDeduplicatedNewRows() {
		when(mapper.delete(any())).thenReturn(2);
		doReturn(true).when(service).saveBatch(anyCollection());

		service.replaceRoleIds(100L, Arrays.asList(1L, null, 1L, 2L));

		verify(mapper).delete(any());
		ArgumentCaptor<Collection<AiDocumentRoleEntity>> captor = ArgumentCaptor.forClass(Collection.class);
		verify(service).saveBatch(captor.capture());
		assertThat(captor.getValue()).extracting(AiDocumentRoleEntity::getDocumentId).containsOnly(100L);
		assertThat(captor.getValue()).extracting(AiDocumentRoleEntity::getRoleId).containsExactly(1L, 2L);
	}

	@Test
	void replaceRoleIdsWithEmptyListOnlyDeletesOldRows() {
		when(mapper.delete(any())).thenReturn(2);

		service.replaceRoleIds(100L, List.of());

		verify(mapper).delete(any());
		verify(service, org.mockito.Mockito.never()).saveBatch(anyCollection());
	}

	private AiDocumentRoleEntity row(Long documentId, Long roleId) {
		AiDocumentRoleEntity row = new AiDocumentRoleEntity();
		row.setDocumentId(documentId);
		row.setRoleId(roleId);
		return row;
	}

}
