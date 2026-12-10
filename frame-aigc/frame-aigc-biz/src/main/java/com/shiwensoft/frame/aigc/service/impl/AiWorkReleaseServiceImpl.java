package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.comparator.VersionComparator;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.LimitedInputStream;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.entity.AiWorkReleaseEntity;
import com.shiwensoft.frame.aigc.enums.AiWorkArchitectureEnum;
import com.shiwensoft.frame.aigc.enums.AiWorkPackageFormatEnum;
import com.shiwensoft.frame.aigc.enums.AiWorkPlatformEnum;
import com.shiwensoft.frame.aigc.enums.AiWorkPackageTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiWorkReleaseStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiWorkReleaseMapper;
import com.shiwensoft.frame.aigc.service.AiWorkReleaseService;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.core.FileTemplate;
import com.shiwensoft.frame.common.file.oss.service.OssTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.input.CountingInputStream;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * PigWork 桌面版本：文件按 {@code ai-work-release/<版本>/<平台>/<文件名>} 存放，文件清单以 update_info
 * 为准，不另建文件表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiWorkReleaseServiceImpl extends ServiceImpl<AiWorkReleaseMapper, AiWorkReleaseEntity>
		implements AiWorkReleaseService {

	private static final String STORAGE_DIR = "ai-work-release";

	private static final String BLOCKMAP = ".blockmap";

	/** 发布版本只接受三段非负整数。 */
	private static final String VERSION_REGEX = "\\d+\\.\\d+\\.\\d+";

	private static final Pattern VERSION = Pattern.compile("^" + VERSION_REGEX + "$");

	private static final Pattern BUNDLE = Pattern.compile("^pigwork-update-("
			+ Arrays.stream(AiWorkPlatformEnum.values())
				.map(AiWorkPlatformEnum::getCode)
				.map(Pattern::quote)
				.collect(Collectors.joining("|"))
			+ ")-" + VERSION_REGEX + "\\." + AiWorkPackageFormatEnum.ZIP.getExtension() + "$");

	/** CI 安装包与其 blockmap 的命名规则，也是更新源的文件名白名单。 */
	private static final Pattern INSTALLER = Pattern.compile("^pigwork-("
			+ Arrays.stream(AiWorkPlatformEnum.values())
				.map(AiWorkPlatformEnum::getFilePrefix)
				.map(Pattern::quote)
				.collect(Collectors.joining("|"))
			+ ")-("
			+ Arrays.stream(AiWorkArchitectureEnum.values())
				.flatMap(arch -> arch.getFileAliases().stream())
				.map(Pattern::quote)
				.collect(Collectors.joining("|"))
			+ ")-(" + VERSION_REGEX + ")\\.("
			+ Arrays.stream(AiWorkPackageFormatEnum.values())
				.map(AiWorkPackageFormatEnum::getExtension)
				.map(Pattern::quote)
				.collect(Collectors.joining("|"))
			+ ")(" + Pattern.quote(BLOCKMAP) + ")?$");

	private static final Map<String, String> CHANNEL_PLATFORM = Arrays.stream(AiWorkPlatformEnum.values())
		.collect(Collectors.toUnmodifiableMap(AiWorkPlatformEnum::getChannelFile, AiWorkPlatformEnum::getCode));

	private static final Map<String, String> OS_PLATFORM = Arrays.stream(AiWorkPlatformEnum.values())
		.collect(Collectors.toUnmodifiableMap(AiWorkPlatformEnum::getFilePrefix, AiWorkPlatformEnum::getCode));

	private static final int MAX_ENTRIES = 20;

	private static final long MAX_TOTAL_SIZE = 3L * 1024 * 1024 * 1024;

	private static final int MAX_NOTES_LENGTH = 2000;

	private static final long MAX_UPLOAD_SIZE = 2L * 1024 * 1024 * 1024;

	private static final int MAX_MANIFEST_SIZE = 64 * 1024;

	private final FileTemplate fileTemplate;

	private final FileProperties fileProperties;

	private final RedissonClient redissonClient;

	/**
	 * {@inheritDoc}
	 */
	@Override
	public AiWorkReleaseEntity upload(String fileName, InputStream body) {
		String name = StrUtil.nullToEmpty(fileName);
		if (BUNDLE.matcher(name).matches()) {
			return uploadBundle(body);
		}
		Matcher installer = INSTALLER.matcher(name);
		if (installer.matches() && Objects.isNull(installer.group(5))) {
			return uploadInstaller(installer, body);
		}
		throw new CheckedException("文件名不符合 CI 产出的命名规则：" + name);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void updateNotes(Long id, String releaseNotes) {
		if (Objects.nonNull(releaseNotes) && releaseNotes.length() > MAX_NOTES_LENGTH) {
			throw new CheckedException("版本说明不能超过 " + MAX_NOTES_LENGTH + " 字");
		}
		withReleaseLock(id,
				release -> update(new AiWorkReleaseEntity(),
						Wrappers.<AiWorkReleaseEntity>lambdaUpdate()
							.set(AiWorkReleaseEntity::getReleaseNotes, releaseNotes)
							.eq(AiWorkReleaseEntity::getId, id)));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void publish(Long id) {
		withReleaseLock(id, release -> {
			if (!AiWorkReleaseStatusEnum.DRAFT.getCode().equals(release.getStatus())) {
				throw new CheckedException("只有草稿可以发布");
			}
			// macOS 可只发布单一架构：客户端在清单里找不到本机架构的安装包时按"已是最新"处理
			release.setStatus(AiWorkReleaseStatusEnum.PUBLISHED.getCode());
			release.setPublishTime(LocalDateTime.now());
			updateById(release);
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void revoke(Long id) {
		withReleaseLock(id, release -> {
			if (!AiWorkReleaseStatusEnum.PUBLISHED.getCode().equals(release.getStatus())) {
				throw new CheckedException("只有已发布的版本可以撤回");
			}
			release.setStatus(AiWorkReleaseStatusEnum.REVOKED.getCode());
			updateById(release);
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void delete(Long id) {
		withReleaseLock(id, release -> {
			if (AiWorkReleaseStatusEnum.PUBLISHED.getCode().equals(release.getStatus())) {
				throw new CheckedException("已发布的版本需要先撤回再删除");
			}
			List<String> objects = new ArrayList<>();
			for (String url : filesByUrl(parse(release.getUpdateInfo())).keySet()) {
				objects.add(objectName(release, url));
				objects.add(objectName(release, url + BLOCKMAP));
			}
			removeObjects(objects);
			removeById(id);
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ResponseEntity<?> feed(String fileName) {
		String platform = CHANNEL_PLATFORM.get(fileName);
		if (Objects.nonNull(platform)) {
			return updateInfo(platform);
		}
		Matcher matcher = INSTALLER.matcher(StrUtil.nullToEmpty(fileName));
		if (!matcher.matches()) {
			return ResponseEntity.notFound().build();
		}
		AiWorkReleaseEntity release = findRelease(matcher.group(3), OS_PLATFORM.get(matcher.group(1)));
		if (Objects.isNull(release) || AiWorkReleaseStatusEnum.DRAFT.getCode().equals(release.getStatus())) {
			return ResponseEntity.notFound().build();
		}
		String objectName = objectName(release, fileName);
		if (fileTemplate instanceof OssTemplate ossTemplate) {
			// 预签名有效期单位是天；对象存储原生支持 Range，差分下载可用
			String url = ossTemplate.getObjectURL(fileProperties.getBucketName(), objectName, 1);
			return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
		}
		File file = FileUtil.file(FileUtil.file(fileProperties.getLocal().getBasePath()),
				fileProperties.getBucketName(), objectName);
		if (!file.isFile()) {
			return ResponseEntity.notFound().build();
		}
		// Resource 响应由 Spring MVC 处理 Range 并返回 206
		return ResponseEntity.ok()
			.contentType(MediaType.APPLICATION_OCTET_STREAM)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(fileName).build().toString())
			.body(new FileSystemResource(file));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Installer latestInstaller(String platform, String arch) {
		AiWorkPlatformEnum targetPlatform = Arrays.stream(AiWorkPlatformEnum.values())
			.filter(value -> value.getCode().equals(platform))
			.findFirst()
			.orElse(null);
		AiWorkArchitectureEnum targetArchitecture = Arrays.stream(AiWorkArchitectureEnum.values())
			.filter(value -> value.getCode().equals(arch))
			.findFirst()
			.orElse(null);
		if (Objects.isNull(targetPlatform) || Objects.isNull(targetArchitecture)) {
			return null;
		}
		List<String> extensions = targetPlatform.getInstallerFormats()
			.stream()
			.map(AiWorkPackageFormatEnum::getExtension)
			.toList();
		List<String> architectures = targetArchitecture.getFileAliases();
		List<String> filePatterns = new ArrayList<>();
		// YAML 标量的合法结束符；不把 .dmg.blockmap 等文件当作完整安装器候选。
		List<String> endings = List.of(StrUtil.LF, StrUtil.CR, StrUtil.SPACE, StrUtil.TAB, "'", "\"", StrUtil.COMMA,
				StrUtil.DELIM_END, StrUtil.BRACKET_END, StrUtil.EMPTY);
		for (String architecture : architectures) {
			for (String extension : extensions) {
				String filePattern = StrUtil.format("%pigwork-{}-{}-%.{}", targetPlatform.getFilePrefix(), architecture,
						extension);
				for (String ending : endings) {
					filePatterns.add(filePattern + ending + (StrUtil.isEmpty(ending) ? StrUtil.EMPTY : "%"));
				}
			}
		}
		// 每个版本只解析一次。Hutool VersionComparator 使用 int，不能覆盖 varchar(32) 的完整数字范围。
		record VersionedId(Long id, BigInteger major, BigInteger minor, BigInteger patch) {
		}
		List<Long> candidateIds = baseMapper
			.selectInstallerCandidates(platform, filePatterns, AiWorkReleaseStatusEnum.PUBLISHED.getCode(),
					AiWorkPackageTypeEnum.INSTALLER.getCode())
			.stream()
			.map(release -> {
				List<String> parts = StrUtil.split(release.getVersion(), StrUtil.DOT);
				return new VersionedId(release.getId(), new BigInteger(parts.get(0)), new BigInteger(parts.get(1)),
						new BigInteger(parts.get(2)));
			})
			.sorted(Comparator.comparing(VersionedId::major)
				.thenComparing(VersionedId::minor)
				.thenComparing(VersionedId::patch)
				.thenComparing(VersionedId::id)
				.reversed())
			.map(VersionedId::id)
			.toList();
		for (List<Long> ids : ListUtil.partition(candidateIds, 16)) {
			Map<Long, AiWorkReleaseEntity> manifests = new LinkedHashMap<>();
			baseMapper
				.selectInstallerManifests(ids, AiWorkReleaseStatusEnum.PUBLISHED.getCode(),
						AiWorkPackageTypeEnum.INSTALLER.getCode())
				.forEach(release -> manifests.put(release.getId(), release));
			// IN 查询没有顺序保证；恢复轻量候选的版本顺序，并忽略期间撤回或删除的记录。
			List<AiWorkReleaseEntity> candidates = ids.stream().map(manifests::get).filter(Objects::nonNull).toList();
			Installer installer = candidates.stream()
				.flatMap(r -> filesByUrl(parse(r.getUpdateInfo())).keySet().stream().sorted().filter(fileName -> {
					Matcher m = INSTALLER.matcher(fileName);
					if (!m.matches() || Objects.nonNull(m.group(5)) || !r.getVersion().equals(m.group(3))
							|| !platform.equals(OS_PLATFORM.get(m.group(1)))) {
						return false;
					}
					String extension = FileUtil.extName(fileName);
					return targetArchitecture.getFileAliases().contains(m.group(2)) && extensions.contains(extension);
				}).map(fileName -> new Installer(r.getVersion(), fileName)))
				.findFirst()
				.orElse(null);
			if (Objects.nonNull(installer)) {
				return installer;
			}
		}
		return null;
	}

	private ResponseEntity<?> updateInfo(String platform) {
		AiWorkReleaseEntity latest = list(Wrappers.<AiWorkReleaseEntity>lambdaQuery()
			.eq(AiWorkReleaseEntity::getPlatform, platform)
			.eq(AiWorkReleaseEntity::getStatus, AiWorkReleaseStatusEnum.PUBLISHED.getCode())).stream()
			.max((a, b) -> VersionComparator.INSTANCE.compare(a.getVersion(), b.getVersion()))
			.orElse(null);
		if (Objects.isNull(latest)) {
			return ResponseEntity.notFound().build();
		}
		Map<String, Object> info = parse(latest.getUpdateInfo());
		if (StrUtil.isNotBlank(latest.getReleaseNotes())) {
			info.put("releaseNotes", latest.getReleaseNotes());
		}
		// 上传包或历史清单中的灰度配置不再参与客户端更新判断。
		info.remove("stagingPercentage");
		return ResponseEntity.ok()
			.cacheControl(CacheControl.noCache())
			.contentType(new MediaType("text", "yaml", StandardCharsets.UTF_8))
			.body(dump(info));
	}

	private AiWorkReleaseEntity uploadBundle(InputStream body) {
		Path temp = receive(body);
		List<String> written = new ArrayList<>();
		try (ZipFile zip = new ZipFile(temp.toFile())) {
			List<? extends ZipEntry> entries = Collections.list(zip.entries());
			if (entries.size() > MAX_ENTRIES) {
				throw new CheckedException("更新包文件数超过 " + MAX_ENTRIES);
			}
			long totalSize = 0;
			Set<String> names = new HashSet<>();
			ZipEntry channelEntry = null;
			for (ZipEntry entry : entries) {
				if (entry.isDirectory() || entry.getSize() < 0 || !INSTALLER.matcher(entry.getName()).matches()
						&& !CHANNEL_PLATFORM.containsKey(entry.getName())) {
					throw new CheckedException("更新包只能在根目录包含 CI 产出的文件：" + entry.getName());
				}
				if (CHANNEL_PLATFORM.containsKey(entry.getName())) {
					if (Objects.nonNull(channelEntry)) {
						throw new CheckedException("更新包只能包含一个 latest*.yml");
					}
					channelEntry = entry;
				}
				totalSize += entry.getSize();
				names.add(entry.getName());
			}
			if (Objects.isNull(channelEntry)) {
				throw new CheckedException("更新包缺少 latest*.yml");
			}
			if (totalSize > MAX_TOTAL_SIZE) {
				throw new CheckedException("更新包解压后超过 3 GB");
			}

			String platform = CHANNEL_PLATFORM.get(channelEntry.getName());
			String updateInfo;
			if (channelEntry.getSize() > MAX_MANIFEST_SIZE) {
				throw new CheckedException("更新清单不能超过 64 KB");
			}
			try (InputStream in = zip.getInputStream(channelEntry)) {
				byte[] manifest = in.readNBytes(MAX_MANIFEST_SIZE + 1);
				if (manifest.length > MAX_MANIFEST_SIZE) {
					throw new CheckedException("更新清单不能超过 64 KB");
				}
				updateInfo = new String(manifest, StandardCharsets.UTF_8);
			}
			Map<String, Object> info = parse(updateInfo);
			String version = checkVersion(info.get("version"));
			Map<String, Map<String, Object>> files = filesByUrl(info);
			Set<String> expected = new HashSet<>(Set.of(channelEntry.getName()));
			for (String url : files.keySet()) {
				Matcher matcher = INSTALLER.matcher(url);
				if (!matcher.matches() || Objects.nonNull(matcher.group(5)) || !version.equals(matcher.group(3))
						|| !platform.equals(OS_PLATFORM.get(matcher.group(1)))) {
					throw new CheckedException("yml 中的文件与版本或平台不符：" + url);
				}
				expected.add(url);
				expected.add(url + BLOCKMAP);
			}
			if (!expected.equals(names)) {
				throw new CheckedException("更新包文件与 yml 不一致，应包含：" + String.join(StrUtil.COMMA, expected));
			}
			long packageSize = totalSize - channelEntry.getSize();
			return withReleaseLock(version, platform, () -> {
				try {
					AiWorkReleaseEntity release = newRelease(version, platform, AiWorkPackageTypeEnum.BUNDLE.getCode());
					for (ZipEntry entry : entries) {
						if (CHANNEL_PLATFORM.containsKey(entry.getName())) {
							continue;
						}
						String objectName = objectName(release, entry.getName());
						written.add(objectName);
						// 按声明大小截断读取，防止压缩条目谎报大小
						Map<String, Object> file = files.get(entry.getName());
						if (Objects.nonNull(file) && new BigDecimal(file.get("size").toString())
							.compareTo(BigDecimal.valueOf(entry.getSize())) != 0) {
							throw new CheckedException("安装包与 yml 中的 size 不一致：" + entry.getName());
						}
						String sha512 = store(zip.getInputStream(entry), objectName, entry.getSize());
						if (Objects.nonNull(file) && !Objects.equals(file.get("sha512"), sha512)) {
							throw new CheckedException("安装包与 yml 中的 sha512 不一致：" + entry.getName());
						}
					}
					release.setUpdateInfo(updateInfo);
					release.setFileCount(entries.size() - 1);
					release.setTotalSize(packageSize);
					if (!save(release)) {
						throw new CheckedException("版本保存失败");
					}
					return release;
				}
				catch (IOException | RuntimeException e) {
					try {
						removeObjects(written);
					}
					catch (RuntimeException cleanupError) {
						e.addSuppressed(cleanupError);
					}
					throw new CheckedException("更新包写入失败：" + e.getMessage(), e);
				}
			});
		}
		catch (IOException e) {
			throw new CheckedException("更新包不是有效的 zip 文件：" + e.getMessage(), e);
		}
		finally {
			FileUtil.del(temp);
		}
	}

	private AiWorkReleaseEntity uploadInstaller(Matcher installer, InputStream body) {
		String fileName = installer.group(0);
		String version = installer.group(3);
		String platform = OS_PLATFORM.get(installer.group(1));
		Path temp = receive(body);
		try {
			return withReleaseLock(version, platform, () -> {
				AiWorkReleaseEntity release = findRelease(version, platform);
				if (Objects.nonNull(release)
						&& (!AiWorkPackageTypeEnum.INSTALLER.getCode().equals(release.getPackageType())
								|| AiWorkReleaseStatusEnum.REVOKED.getCode().equals(release.getStatus()))) {
					throw new CheckedException("该版本是增量更新包或已撤回，不能追加安装包");
				}
				if (Objects.isNull(release)) {
					release = newRelease(version, platform, AiWorkPackageTypeEnum.INSTALLER.getCode());
				}
				Map<String, Map<String, Object>> files = Objects.isNull(release.getUpdateInfo()) ? new LinkedHashMap<>()
						: filesByUrl(parse(release.getUpdateInfo()));
				boolean replacing = files.containsKey(fileName);
				if (AiWorkReleaseStatusEnum.PUBLISHED.getCode().equals(release.getStatus()) && replacing) {
					throw new CheckedException("已发布版本中已有 " + fileName + "，不能覆盖");
				}
				String objectName = objectName(release, fileName);
				Path backup = null;
				boolean writing = false;
				boolean keepBackup = false;
				try {
					// 草稿允许重传；只有成功保存备份后才覆盖旧对象，以便提交失败时恢复。
					if (replacing) {
						backup = Files.createTempFile("ai-work-release-backup-", ".tmp");
						try (var existing = fileTemplate.getObject(fileProperties.getBucketName(), objectName)) {
							Files.copy(existing.getObjectContent(), backup, StandardCopyOption.REPLACE_EXISTING);
						}
					}
					writing = true;
					long size = Files.size(temp);
					String sha512 = store(Files.newInputStream(temp), objectName, size);
					Map<String, Object> file = new LinkedHashMap<>();
					file.put("url", fileName);
					file.put("sha512", sha512);
					file.put("size", size);
					files.put(fileName, file);
					Map<String, Object> first = files.values().iterator().next();
					Map<String, Object> info = new LinkedHashMap<>();
					info.put("version", version);
					info.put("files", new ArrayList<>(files.values()));
					info.put("path", first.get("url"));
					info.put("sha512", first.get("sha512"));
					info.put("releaseDate", Instant.now().toString());
					release.setUpdateInfo(dump(info));
					release.setFileCount(files.size());
					release.setTotalSize(
							files.values().stream().mapToLong(f -> ((Number) f.get("size")).longValue()).sum());
					if (!(Objects.isNull(release.getId()) ? save(release) : updateById(release))) {
						throw new CheckedException("版本保存失败");
					}
					return release;
				}
				catch (Exception e) {
					if (writing) {
						try {
							if (Objects.nonNull(backup)) {
								store(Files.newInputStream(backup), objectName, Files.size(backup));
							}
							else {
								fileTemplate.removeObject(fileProperties.getBucketName(), objectName);
							}
						}
						catch (Exception rollbackError) {
							keepBackup = Objects.nonNull(backup);
							e.addSuppressed(rollbackError);
							log.error("恢复 PigWork 安装包失败：{}，保留备份 {}", objectName, backup, rollbackError);
						}
					}
					throw new CheckedException("安装包写入失败：" + e.getMessage(), e);
				}
				finally {
					if (Objects.nonNull(backup) && !keepBackup) {
						FileUtil.del(backup);
					}
				}
			});
		}
		finally {
			FileUtil.del(temp);
		}
	}

	private AiWorkReleaseEntity newRelease(String version, String platform, String packageType) {
		if (Objects.nonNull(findRelease(version, platform))) {
			throw new CheckedException("该平台已存在版本 " + version);
		}
		AiWorkReleaseEntity release = new AiWorkReleaseEntity();
		release.setVersion(version);
		release.setPlatform(platform);
		release.setPackageType(packageType);
		release.setStatus(AiWorkReleaseStatusEnum.DRAFT.getCode());
		return release;
	}

	private AiWorkReleaseEntity findRelease(String version, String platform) {
		return getOne(Wrappers.<AiWorkReleaseEntity>lambdaQuery()
			.eq(AiWorkReleaseEntity::getVersion, version)
			.eq(AiWorkReleaseEntity::getPlatform, platform), false);
	}

	private AiWorkReleaseEntity require(Long id) {
		AiWorkReleaseEntity release = getById(id);
		if (Objects.isNull(release)) {
			throw new CheckedException("版本不存在");
		}
		return release;
	}

	/** 把请求体落到临时文件，供 ZipFile 随机读取，或得到安装包大小。 */
	private Path receive(InputStream body) {
		Path temp = null;
		try {
			temp = Files.createTempFile("ai-work-release-", ".tmp");
			long size = Files.copy(new LimitedInputStream(body, MAX_UPLOAD_SIZE + 1), temp,
					StandardCopyOption.REPLACE_EXISTING);
			if (size > MAX_UPLOAD_SIZE) {
				throw new CheckedException("上传文件不能超过 2 GB");
			}
			return temp;
		}
		catch (IOException | RuntimeException e) {
			if (Objects.nonNull(temp)) {
				FileUtil.del(temp);
			}
			throw new CheckedException("接收上传文件失败：" + e.getMessage(), e);
		}
	}

	/** 边写入存储边计算 sha512，Base64 编码，与 electron-builder 的 yml 格式一致。 */
	private String store(InputStream in, String objectName, long expectedSize) throws IOException {
		MessageDigest digest = SecureUtil.createMessageDigest("SHA-512");
		try (CountingInputStream counted = new CountingInputStream(new LimitedInputStream(in, expectedSize + 1));
				InputStream digesting = new DigestInputStream(counted, digest)) {
			fileTemplate.putObject(fileProperties.getBucketName(), objectName, digesting,
					MediaType.APPLICATION_OCTET_STREAM_VALUE);
			if (counted.getByteCount() != expectedSize) {
				throw new IOException("文件实际大小与声明大小不一致");
			}
		}
		catch (IOException e) {
			throw e;
		}
		catch (Exception e) {
			throw new IOException(e);
		}
		return Base64.getEncoder().encodeToString(digest.digest());
	}

	private void removeObjects(List<String> objectNames) {
		CheckedException failure = null;
		for (String objectName : objectNames) {
			try {
				fileTemplate.removeObject(fileProperties.getBucketName(), objectName);
			}
			catch (Exception e) {
				if (Objects.isNull(failure)) {
					failure = new CheckedException("删除 PigWork 版本文件失败：" + objectName, e);
				}
				else {
					failure.addSuppressed(e);
				}
			}
		}
		if (Objects.nonNull(failure)) {
			throw failure;
		}
	}

	private static String objectName(AiWorkReleaseEntity release, String fileName) {
		return String.join(StrUtil.SLASH, STORAGE_DIR, release.getVersion(), release.getPlatform(), fileName);
	}

	private static String checkVersion(Object value) {
		String version = String.valueOf(value);
		if (!VERSION.matcher(version).matches()) {
			throw new CheckedException("yml 中的版本号不是 x.y.z 格式：" + version);
		}
		return version;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Map<String, Object>> filesByUrl(Map<String, Object> info) {
		if (!(info.get("files") instanceof List<?> list) || CollUtil.isEmpty(list)) {
			throw new CheckedException("yml 缺少 files");
		}
		Map<String, Map<String, Object>> files = new LinkedHashMap<>();
		for (Object item : list) {
			if (!(item instanceof Map<?, ?> file) || !(file.get("url") instanceof String url)
					|| !(file.get("sha512") instanceof String) || !(file.get("size") instanceof Number)) {
				throw new CheckedException("yml 的 files 需要包含 url、sha512 和 size");
			}
			files.put(url, (Map<String, Object>) file);
		}
		return files;
	}

	private static Map<String, Object> parse(String yml) {
		try {
			Object value = new Yaml(new SafeConstructor(new LoaderOptions())).load(yml);
			if (value instanceof Map<?, ?> map) {
				Map<String, Object> info = new LinkedHashMap<>();
				map.forEach((k, v) -> info.put(String.valueOf(k), v));
				return info;
			}
		}
		catch (RuntimeException e) {
			log.debug("解析 PigWork 更新清单失败", e);
		}
		throw new CheckedException("latest*.yml 格式不正确");
	}

	private static String dump(Map<String, Object> info) {
		DumperOptions options = new DumperOptions();
		options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		return new Yaml(options).dump(info);
	}

	/** 同版本的文件写入与状态变化跨实例互斥；立即拒绝竞争，不等待上传完成，不持有数据库事务。 */
	private <T> T withReleaseLock(String version, String platform, Supplier<T> action) {
		RLock lock = redissonClient.getLock("frame:ai-work-release:" + platform + StrUtil.COLON + version);
		if (!lock.tryLock()) {
			throw new CheckedException("该版本正在处理，请稍后重试");
		}
		try {
			return action.get();
		}
		finally {
			lock.unlock();
		}
	}

	/** 先定位不可变的版本键，再在锁内重读状态，避免旧快照覆盖并发上传或发布。 */
	private void withReleaseLock(Long id, Consumer<AiWorkReleaseEntity> action) {
		AiWorkReleaseEntity release = require(id);
		withReleaseLock(release.getVersion(), release.getPlatform(), () -> {
			action.accept(require(id));
			return null;
		});
	}

}
