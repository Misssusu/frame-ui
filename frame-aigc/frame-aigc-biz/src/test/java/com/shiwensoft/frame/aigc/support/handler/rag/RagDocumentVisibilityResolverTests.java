package com.shiwensoft.frame.aigc.support.handler.rag;

import com.shiwensoft.frame.admin.api.feign.RemoteRoleService;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO;
import com.shiwensoft.frame.aigc.support.handler.parse.AiDatasetParseModelResolver;
import java.util.ArrayList;
import java.util.Collection;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetUserEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentRoleEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetUserMapper;
import com.shiwensoft.frame.aigc.mapper.AiDocumentRoleMapper;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiDocumentRoleService;
import com.shiwensoft.frame.aigc.service.impl.AiDatasetServiceImpl;
import com.shiwensoft.frame.aigc.service.impl.AiDocumentRoleServiceImpl;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RagDocumentVisibilityResolverTests {

	@Mock
	private AiDocumentRoleService aiDocumentRoleService;

	@Mock
	private AiDatasetService datasets;

	private VisibilitySubjectResolver subjects;

	private RagDocumentVisibilityResolver resolver;

	@BeforeEach
	void setUp() {
		subjects = new VisibilitySubjectResolver(mock(RemoteUserService.class));
		resolver = new RagDocumentVisibilityResolver(aiDocumentRoleService, datasets, subjects);
	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void anonymousRequestUsesEmptyRoles() {
		when(datasets.canAccess(10L, subjects.current())).thenReturn(true);
		DocumentVisibilityScope expected = DocumentVisibilityScope.denyAll();
		when(aiDocumentRoleService.resolveForSubject(10L, subjects.current())).thenReturn(expected);

		DocumentVisibilityScope result = resolver.resolve(10L);

		assertThat(result).isSameAs(expected);
		verify(aiDocumentRoleService).resolveForSubject(10L, subjects.current());
	}

	@Test
	void authenticatedRequestUsesCurrentSecuritySubject() {
		authenticate(List.of(20L, 30L));
		var user = (FrameUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		when(user.getId()).thenReturn(7L);
		when(user.getDeptId()).thenReturn(8L);
		when(user.getDeptIds()).thenReturn(List.of(8L, 9L));
		when(user.getPostIds()).thenReturn(List.of(10L));
		assertThat(subjects.current())
			.isEqualTo(new VisibilitySubject(7L, List.of(8L, 9L), List.of(10L), List.of(20L, 30L)));
		when(datasets.canAccess(10L, subjects.current())).thenReturn(true);
		DocumentVisibilityScope expected = DocumentVisibilityScope.restrictedIds(List.of(100L));
		when(aiDocumentRoleService.resolveForSubject(10L, subjects.current())).thenReturn(expected);

		DocumentVisibilityScope result = resolver.resolve(10L);

		assertThat(result).isSameAs(expected);
		verify(aiDocumentRoleService).resolveForSubject(10L, subjects.current());
	}

	@Test
	void authenticatedRequestWithoutRolesUsesEmptyRoles() {
		authenticate(List.of());
		when(datasets.canAccess(10L, subjects.current())).thenReturn(true);
		DocumentVisibilityScope expected = DocumentVisibilityScope.restrictedIds(List.of(100L));
		when(aiDocumentRoleService.resolveForSubject(10L, subjects.current())).thenReturn(expected);

		DocumentVisibilityScope result = resolver.resolve(10L);

		assertThat(result).isSameAs(expected);
		verify(aiDocumentRoleService).resolveForSubject(10L, subjects.current());
	}

	@Test
	void explicitRoleSnapshotDoesNotDependOnSecurityContext() {
		var snapshot = new VisibilitySubject(null, List.of(), List.of(), List.of(20L, 30L));
		when(datasets.canAccess(10L, snapshot)).thenReturn(true);
		DocumentVisibilityScope expected = DocumentVisibilityScope.restrictedIds(List.of(100L));
		when(aiDocumentRoleService.resolveForSubject(10L, snapshot)).thenReturn(expected);

		DocumentVisibilityScope result = resolver.resolve(10L, java.util.Arrays.asList(20L, null, 20L, 30L));

		assertThat(result).isSameAs(expected);
		verify(aiDocumentRoleService).resolveForSubject(10L, snapshot);
	}

	@Test
	void fourDimensionsRequireLibraryAndDocumentMatchesWithoutIdCollisions() {
		var datasetMapper = mock(AiDatasetMapper.class);
		var relationMapper = mock(AiDatasetUserMapper.class);
		var documentMapper = mock(AiDocumentRoleMapper.class);
		var datasetService = new AiDatasetServiceImpl(mock(RemoteUserService.class), relationMapper, subjects, null,
				null);
		var documentService = new AiDocumentRoleServiceImpl(mock(RemoteRoleService.class));
		ReflectionTestUtils.setField(datasetService, "baseMapper", datasetMapper);
		ReflectionTestUtils.setField(documentService, "baseMapper", documentMapper);
		var dataset = new AiDatasetEntity();
		dataset.setId(10L);
		when(datasetMapper.selectById(10L)).thenReturn(dataset);
		var realResolver = new RagDocumentVisibilityResolver(documentService, datasetService, subjects);
		for (String type : List.of("user", "dept", "post", "role")) {
			var libraryRule = new AiDatasetUserEntity();
			libraryRule.setSubjectType(type);
			libraryRule.setUserId(7L);
			when(relationMapper.selectList(any())).thenReturn(List.of(libraryRule));
			var matched = new AiDocumentRoleEntity();
			matched.setDocumentId(100L);
			matched.setSubjectType(type);
			matched.setRoleId(7L);
			var other = new AiDocumentRoleEntity();
			other.setDocumentId(101L);
			other.setSubjectType(type.equals("role") ? "dept" : "role");
			other.setRoleId(7L);
			when(documentMapper.selectDocumentRoleRows(10L)).thenReturn(List.of(matched, other));
			var subject = new VisibilitySubject(type.equals("user") ? 7L : 99L,
					type.equals("dept") ? List.of(7L) : List.of(), type.equals("post") ? List.of(7L) : List.of(),
					type.equals("role") ? List.of(7L) : List.of());
			assertThat(realResolver.resolveForSubject(10L, subject).documentIds()).containsExactly(100L);
		}
	}

	@Test
	void libraryVisibilitySavesReadsBackAndClearsAllFourDimensions() {
		var datasetMapper = mock(AiDatasetMapper.class);
		var relationMapper = mock(AiDatasetUserMapper.class);
		var datasetService = new AiDatasetServiceImpl(mock(RemoteUserService.class), relationMapper, subjects,
				mock(AiDatasetParseModelResolver.class), null);
		ReflectionTestUtils.setField(datasetService, "baseMapper", datasetMapper);
		List<AiDatasetUserEntity> stored = new ArrayList<>();
		when(relationMapper.delete(any())).thenAnswer(invocation -> {
			int count = stored.size();
			stored.clear();
			return count;
		});
		doAnswer(invocation -> {
			stored.addAll(invocation.<Collection<AiDatasetUserEntity>>getArgument(0));
			return List.of();
		}).when(relationMapper).insert(anyCollection());
		when(relationMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(stored));
		var dataset = new AiDatasetEntity();
		dataset.setId(10L);
		when(datasetMapper.selectOne(any(), org.mockito.ArgumentMatchers.eq(false))).thenReturn(dataset);
		var update = new AiDatasetEntityDTO();
		update.setId(10L);
		List<AiDatasetEntityDTO.VisibleUser> items = new ArrayList<>();
		for (String type : List.of("user", "dept", "post", "role")) {
			var item = new AiDatasetEntityDTO.VisibleUser();
			item.setType(type);
			item.setId(7L);
			item.setName(type + "名称");
			items.add(item);
		}
		items.add(items.get(0));
		update.setVisibleUsers(items);
		assertThat(datasetService.updateDataset(update).isOk()).isTrue();
		assertThat(stored).hasSize(4);
		assertThat(stored).extracting(AiDatasetUserEntity::getDatasetId).containsOnly(10L);
		assertThat(stored).extracting(AiDatasetUserEntity::getUserId).containsOnly(7L);
		var read = (AiDatasetEntityDTO) datasetService.getAiDataset(dataset).getData();
		assertThat(read.getVisibleUsers()).extracting(AiDatasetEntityDTO.VisibleUser::getType)
			.containsExactly("user", "dept", "post", "role");
		assertThat(read.getVisibleUsers()).extracting(AiDatasetEntityDTO.VisibleUser::getName)
			.containsExactly("user名称", "dept名称", "post名称", "role名称");

		update.setVisibleUsers(List.of());
		assertThat(datasetService.updateDataset(update).isOk()).isTrue();
		assertThat(stored).isEmpty();
		var cleared = (AiDatasetEntityDTO) datasetService.getAiDataset(dataset).getData();
		assertThat(cleared.getVisibleUsers()).isEmpty();
		verify(relationMapper, org.mockito.Mockito.times(1)).insert(anyCollection());
	}

	@Test
	void anonymousRecallRejectsEveryRestrictedPublicLibrary() {
		var datasetMapper = mock(AiDatasetMapper.class);
		var relationMapper = mock(AiDatasetUserMapper.class);
		var datasetService = new AiDatasetServiceImpl(mock(RemoteUserService.class), relationMapper, subjects, null,
				null);
		ReflectionTestUtils.setField(datasetService, "baseMapper", datasetMapper);
		var dataset = new AiDatasetEntity();
		dataset.setId(10L);
		dataset.setPublicFlag("1");
		when(datasetMapper.selectById(10L)).thenReturn(dataset);
		var guarded = new RagDocumentVisibilityResolver(aiDocumentRoleService, datasetService, subjects);
		for (String type : List.of("user", "dept", "post", "role")) {
			var rule = new AiDatasetUserEntity();
			rule.setSubjectType(type);
			rule.setUserId(7L);
			when(relationMapper.selectList(any())).thenReturn(List.of(rule));
			assertThatThrownBy(() -> guarded.resolve(10L)).isInstanceOf(AccessDeniedException.class);
			verifyNoInteractions(aiDocumentRoleService);
		}
		when(relationMapper.selectList(any())).thenReturn(List.of());
		when(aiDocumentRoleService.resolveForSubject(10L, subjects.current()))
			.thenReturn(DocumentVisibilityScope.unrestricted());
		assertThat(guarded.resolve(10L).mode()).isEqualTo(DocumentVisibilityScope.Mode.UNRESTRICTED);
		dataset.setPublicFlag("0");
		assertThatThrownBy(() -> guarded.resolve(10L)).isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void invalidVisibilityFailsBeforeDatasetWritesAndInitializationEvents() {
		var datasetMapper = mock(AiDatasetMapper.class);
		var relationMapper = mock(AiDatasetUserMapper.class);
		var parser = mock(AiDatasetParseModelResolver.class);
		var datasetService = new AiDatasetServiceImpl(mock(RemoteUserService.class), relationMapper, subjects, parser,
				null);
		ReflectionTestUtils.setField(datasetService, "baseMapper", datasetMapper);
		var context = mock(org.springframework.context.ApplicationContext.class);
		var previous = com.shiwensoft.frame.common.core.util.SpringContextHolder.getApplicationContext();
		try {
			new com.shiwensoft.frame.common.core.util.SpringContextHolder().setApplicationContext(context);
			for (String invalidCase : List.of("type", "id", "name", "null")) {
				var item = new AiDatasetEntityDTO.VisibleUser();
				item.setType(invalidCase.equals("type") ? "invalid" : "user");
				item.setId(invalidCase.equals("id") ? 0L : 7L);
				item.setName(invalidCase.equals("name") ? "x".repeat(256) : "测试主体");
				var update = new AiDatasetEntityDTO();
				update.setId(10L);
				update.setVisibleUsers(java.util.Collections.singletonList(invalidCase.equals("null") ? null : item));
				assertThat(datasetService.saveDataset(update).isOk()).isFalse();
				assertThat(datasetService.updateDataset(update).isOk()).isFalse();
			}
			verifyNoInteractions(datasetMapper, relationMapper, parser, context);
		}
		finally {
			new com.shiwensoft.frame.common.core.util.SpringContextHolder().setApplicationContext(previous);
		}
	}

	@Test
	void deniedLibraryNeverStartsDocumentRecall() {
		var subject = new VisibilitySubject(7L, List.of(8L), List.of(), List.of(7L));
		var datasetMapper = mock(AiDatasetMapper.class);
		var relationMapper = mock(AiDatasetUserMapper.class);
		var datasetService = new AiDatasetServiceImpl(mock(RemoteUserService.class), relationMapper, subjects, null,
				null);
		ReflectionTestUtils.setField(datasetService, "baseMapper", datasetMapper);
		var dataset = new AiDatasetEntity();
		dataset.setId(10L);
		when(datasetMapper.selectById(10L)).thenReturn(dataset);
		var rule = new AiDatasetUserEntity();
		rule.setSubjectType("dept");
		rule.setUserId(7L);
		when(relationMapper.selectList(any())).thenReturn(List.of(rule));
		var guarded = new RagDocumentVisibilityResolver(aiDocumentRoleService, datasetService, subjects);
		assertThatThrownBy(() -> guarded.resolveForSubject(10L, subject)).isInstanceOf(AccessDeniedException.class);
		verifyNoInteractions(aiDocumentRoleService);
	}

	private static void authenticate(List<Long> roleIds) {
		List<SimpleGrantedAuthority> authorities = roleIds.stream()
			.map(roleId -> new SimpleGrantedAuthority(SecurityConstants.ROLE + roleId))
			.toList();
		SecurityContextHolder.getContext()
			.setAuthentication(
					UsernamePasswordAuthenticationToken.authenticated(mock(FrameUser.class), "N/A", authorities));
	}

}
