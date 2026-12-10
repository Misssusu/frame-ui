package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.shiwensoft.frame.aigc.service.AiWorkReleaseService;
import com.shiwensoft.frame.aigc.controller.AiWorkReleaseController;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.aigc.entity.AiWorkReleaseEntity;
import com.shiwensoft.frame.aigc.mapper.AiWorkReleaseMapper;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.local.LocalFileTemplate;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ResponseEntity;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.util.ReflectionUtils.findField;

class AiWorkReleaseServiceImplTests {

	private static final String EXE = "pigwork-win-x64-0.4.0.exe";

	@TempDir
	Path storage;

	private AiWorkReleaseServiceImpl service;

	private AiWorkReleaseEntity stored;

	private AiWorkReleaseMapper mapper;

	@BeforeEach
	void setUp() throws Exception {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
				AiWorkReleaseEntity.class);
		mapper = mock(AiWorkReleaseMapper.class, invocation -> switch (invocation.getMethod().getName()) {
			case "insert" -> {
				stored = invocation.getArgument(0);
				stored.setId(1L);
				yield 1;
			}
			case "updateById", "update", "deleteById" -> 1;
			case "selectById", "selectOne" -> stored;
			case "selectList" -> stored == null ? List.of() : List.of(stored);
			default -> null;
		});
		FileProperties properties = new FileProperties();
		properties.getLocal().setBasePath(storage.toString());
		RLock lock = mock(RLock.class);
		when(lock.tryLock()).thenReturn(true);
		RedissonClient redisson = mock(RedissonClient.class);
		when(redisson.getLock(anyString())).thenReturn(lock);
		service = new AiWorkReleaseServiceImpl(new LocalFileTemplate(properties), properties, redisson);
		Field baseMapper = findField(service.getClass(), "baseMapper");
		baseMapper.setAccessible(true);
		baseMapper.set(service, mapper);
	}

	@Test
	void resolvesInstallerAcrossBoundedCandidatePages() {
		service.upload(EXE, new ByteArrayInputStream(new byte[] { 1, 2, 3 }));
		service.publish(1L);
		List<AiWorkReleaseEntity> candidates = new ArrayList<>(IntStream.range(0, 16).mapToObj(index -> {
			AiWorkReleaseEntity candidate = new AiWorkReleaseEntity();
			candidate.setId((long) index + 2);
			candidate.setVersion("0.10." + (16 - index));
			candidate.setUpdateInfo(stored.getUpdateInfo().replace("0.4.0", "9.9.9"));
			return candidate;
		}).toList());
		candidates.add(stored);
		AiWorkReleaseEntity older = new AiWorkReleaseEntity();
		older.setId(18L);
		older.setVersion("0.3.0");
		older.setUpdateInfo(stored.getUpdateInfo().replace("0.4.0", "0.3.0"));
		candidates.add(older);
		Collections.reverse(candidates);
		Map<Long, AiWorkReleaseEntity> manifests = candidates.stream()
			.collect(Collectors.toMap(AiWorkReleaseEntity::getId, release -> release));
		when(mapper.selectInstallerCandidates(eq("windows"), anyList(), eq("1"), eq("2"))).thenReturn(candidates);
		when(mapper.selectInstallerManifests(anyList(), eq("1"), eq("2"))).thenAnswer(invocation -> {
			List<Long> ids = invocation.getArgument(0);
			assertThat(ids).hasSizeLessThanOrEqualTo(16);
			List<AiWorkReleaseEntity> unordered = new ArrayList<>(ids.stream().map(manifests::get).toList());
			Collections.reverse(unordered);
			return unordered;
		});
		ResponseEntity<Void> download = new AiWorkReleaseController(service).download("windows", "x64");
		assertThat(download.getStatusCode().value()).isEqualTo(302);
		assertThat(download.getHeaders().getLocation()).hasToString("../../feed/" + EXE);
		assertThat(download.getHeaders().getCacheControl()).isEqualTo("no-store");
		verify(mapper, times(2)).selectInstallerManifests(anyList(), eq("1"), eq("2"));
	}

	@Test
	void skipsManifestsAndReturnsNotFoundWhenCandidatesAreEmpty() {
		when(mapper.selectInstallerCandidates(eq("windows"), anyList(), eq("1"), eq("2"))).thenReturn(List.of());
		assertThat(service.latestInstaller("invalid", "x64")).isNull();
		verify(mapper, never()).selectInstallerCandidates(anyString(), anyList(), anyString(), anyString());
		ResponseEntity<Void> download = new AiWorkReleaseController(service).download("windows", "x64");
		assertThat(download.getStatusCode().value()).isEqualTo(404);
		assertThat(download.getHeaders().getCacheControl()).isEqualTo("no-store");
		verify(mapper).selectInstallerCandidates(eq("windows"), anyList(), eq("1"), eq("2"));
		verify(mapper, never()).selectInstallerManifests(anyList(), anyString(), anyString());
	}

	@Test
	void publishesBundleAndServesUpdateFeed() throws Exception {
		byte[] exe = "installer".getBytes(StandardCharsets.UTF_8);

		service.upload("pigwork-update-windows-0.4.0.zip",
				new ByteArrayInputStream(bundle(sha512(exe), exe, exe.length)));
		assertThat(stored.getReleaseNotes()).isNull();
		service.updateNotes(1L, "修复若干问题");
		// 模拟 Mapper 更新后的数据库回读，上传本身不设置说明。
		stored.setReleaseNotes("修复若干问题");
		service.publish(1L);

		ResponseEntity<?> yml = service.feed("latest.yml");
		assertThat((String) yml.getBody()).contains("version: 0.4.0")
			.contains("releaseNotes: 修复若干问题")
			.doesNotContain("stagingPercentage");
		ResponseEntity<?> installer = service.feed(EXE);
		assertThat(installer.getHeaders().getContentDisposition().getType()).isEqualTo("attachment");
		assertThat(installer.getHeaders().getContentDisposition().getFilename()).isEqualTo(EXE);
		assertThat(((FileSystemResource) installer.getBody()).getContentAsByteArray()).isEqualTo(exe);
		assertThat(service.feed(EXE + ".blockmap").getStatusCode().is2xxSuccessful()).isTrue();
	}

	@Test
	void rejectsTamperedInstallerAndCleansWrittenFiles() throws Exception {
		byte[] exe = "installer".getBytes(StandardCharsets.UTF_8);
		byte[] tampered = bundle(sha512("other".getBytes(StandardCharsets.UTF_8)), exe, exe.length);

		assertThatThrownBy(() -> service.upload("pigwork-update-windows-0.4.0.zip", new ByteArrayInputStream(tampered)))
			.isInstanceOf(CheckedException.class)
			.hasMessageContaining("sha512");
		assertThatThrownBy(() -> service.upload("pigwork-update-windows-0.4.0.zip",
				new ByteArrayInputStream(bundle(sha512(exe), exe, exe.length + 1))))
			.isInstanceOf(CheckedException.class)
			.hasMessageContaining("size");
		assertThat(stored).isNull();
		try (var files = Files.walk(storage)) {
			assertThat(files.filter(Files::isRegularFile)).isEmpty();
		}
	}

	private static byte[] bundle(String sha512, byte[] exe, long declaredSize) throws Exception {
		String yml = """
				version: 0.4.0
				stagingPercentage: 1
				files:
				  - url: %s
				    sha512: %s
				    size: %d
				path: %s
				sha512: %s
				releaseDate: '2026-10-23T00:00:00.000Z'
				""".formatted(EXE, sha512, declaredSize, EXE, sha512);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry("latest.yml"));
			zip.write(yml.getBytes(StandardCharsets.UTF_8));
			zip.putNextEntry(new ZipEntry(EXE));
			zip.write(exe);
			zip.putNextEntry(new ZipEntry(EXE + ".blockmap"));
			zip.write(new byte[] { 1, 2, 3 });
		}
		return out.toByteArray();
	}

	private static String sha512(byte[] data) throws Exception {
		return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-512").digest(data));
	}

}
