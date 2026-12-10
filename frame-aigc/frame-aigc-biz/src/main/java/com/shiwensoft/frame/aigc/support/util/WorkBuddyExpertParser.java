package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.AiExpertKindEnums;
import com.shiwensoft.frame.aigc.dto.SkillMetadataDTO;
import lombok.RequiredArgsConstructor;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipInputStream;

/**
 * 读取 WorkBuddy 专家原包，只解析声明的配置，不执行包内代码或解压到磁盘。
 *
 * @author frame
 * @date 2026-09-11
 */
@Component
@RequiredArgsConstructor
public class WorkBuddyExpertParser {

	private static final int MAX_FILE = 10 * 1024 * 1024;

	private static final int MAX_TOTAL = 40 * 1024 * 1024;

	private static final String ZIP_SUFFIX = StrUtil.DOT + "zip";

	private static final String TAR_GZ_SUFFIX = StrUtil.DOT + "tar" + StrUtil.DOT + "gz";

	private static final String TGZ_SUFFIX = StrUtil.DOT + "tgz";

	private static final String MANIFEST = StrUtil.DOT + "codebuddy-plugin" + StrUtil.SLASH + "plugin" + StrUtil.DOT
			+ "json";

	private static final String MACOSX_PREFIX = "__MACOSX" + StrUtil.SLASH;

	private static final String DS_STORE = StrUtil.DOT + "DS_Store";

	private static final String APPLEDOUBLE_IN_PATH = StrUtil.SLASH + StrUtil.DOT + StrUtil.UNDERLINE;

	private static final String APPLEDOUBLE_PREFIX = StrUtil.DOT + StrUtil.UNDERLINE;

	private static final String RELATIVE_PREFIX = StrUtil.DOT + StrUtil.SLASH;

	private static final String LICENSE_DIR = "license" + StrUtil.SLASH;

	private static final String LICENSE_TARGET = "licenses" + StrUtil.SLASH + "workbuddy" + StrUtil.SLASH;

	private static final String AGENTS_DIR = "agents" + StrUtil.SLASH;

	private static final String MD_SUFFIX = StrUtil.DOT + "md";

	private static final String SKILL_MD = "SKILL" + MD_SUFFIX;

	private static final String RULES_DIR = "rules" + StrUtil.SLASH;

	private static final String SETTINGS_JSON = "settings" + StrUtil.DOT + "json";

	private static final String DATA_URL_PREFIX = "data" + StrUtil.COLON;

	private static final String BASE64_MARK = ";base64" + StrUtil.COMMA;

	private final SkillMdParser markdown;

	/**
	 * 包内单个专家角色。
	 *
	 * @param key 包内 agent 标识
	 * @param name 显示名称
	 * @param description 简介
	 * @param prompt 角色提示词（含 rules）
	 * @param avatar 头像 data URL，无头像时为空串
	 */
	public record Agent(String key, String name, String description, String prompt, String avatar) {
	}

	/**
	 * 包内一个 Skill 目录。
	 *
	 * @param content SKILL.md 全文
	 * @param files 支持文件相对路径到原始字节，不含 SKILL.md
	 */
	public record Skill(String content, Map<String, byte[]> files) {
	}

	/**
	 * 解析后的专家或专家团原包。
	 *
	 * @param kind {@link AiExpertKindEnums} 存储值
	 * @param name 显示名称
	 * @param description 简介
	 * @param prompt 主专家提示词或专家团协作要求（含 rules）
	 * @param avatar 头像 data URL，无头像时为空串
	 * @param lead 主专家在包内的 agent 标识
	 * @param agents 专家团成员（含主专家）；专家包为空列表
	 * @param skills 声明的 Skill 列表，可能为空
	 */
	public record Package(String kind, String name, String description, String prompt, String avatar, String lead,
			List<Agent> agents, List<Skill> skills) {
	}

	/**
	 * 解析上传的 WorkBuddy 压缩包。
	 * @param upload ZIP、tar.gz 或 tgz，不可为空且不超过 10MB
	 * @return 解析结果，不会返回 null
	 * @throws IOException 读取压缩流失败时
	 * @throws IllegalArgumentException 格式、路径、清单或角色配置非法时
	 */
	public Package parse(MultipartFile upload) throws IOException {
		if (upload.isEmpty() || upload.getSize() > MAX_FILE) {
			throw new IllegalArgumentException("请上传 10MB 以内的专家压缩包");
		}
		String filename = StrUtil.blankToDefault(upload.getOriginalFilename(), StrUtil.EMPTY).toLowerCase(Locale.ROOT);
		Map<String, byte[]> files = new LinkedHashMap<>();
		try (InputStream input = upload.getInputStream()) {
			if (filename.endsWith(ZIP_SUFFIX)) {
				try (var zip = new ZipInputStream(input)) {
					for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
						if (!entry.isDirectory()) {
							readEntry(files, entry.getName(), zip);
						}
					}
				}
			}
			else if (filename.endsWith(TAR_GZ_SUFFIX) || filename.endsWith(TGZ_SUFFIX)) {
				try (var tar = new TarArchiveInputStream(new GZIPInputStream(input))) {
					for (var entry = tar.getNextEntry(); entry != null; entry = tar.getNextEntry()) {
						if (entry.isDirectory()) {
							continue;
						}
						if (!entry.isFile() || entry.isSymbolicLink() || entry.isLink()) {
							throw new IllegalArgumentException("压缩包不支持链接或特殊文件");
						}
						readEntry(files, entry.getName(), tar);
					}
				}
			}
			else {
				throw new IllegalArgumentException("只支持 ZIP、tar.gz 或 tgz 格式");
			}
		}
		files.keySet()
			.removeIf(path -> path.startsWith(MACOSX_PREFIX) || path.endsWith(DS_STORE)
					|| path.contains(APPLEDOUBLE_IN_PATH) || path.startsWith(APPLEDOUBLE_PREFIX));
		List<String> manifests = files.keySet()
			.stream()
			.filter(path -> path.equals(MANIFEST) || path.endsWith(StrUtil.SLASH + MANIFEST))
			.toList();
		if (manifests.size() != 1) {
			throw new IllegalArgumentException("压缩包必须包含一个 .codebuddy-plugin/plugin.json");
		}
		String prefix = manifests.get(0).substring(0, manifests.get(0).length() - MANIFEST.length());
		Map<String, byte[]> rooted = new LinkedHashMap<>();
		files.forEach((path, bytes) -> {
			if (path.startsWith(prefix)) {
				rooted.put(path.substring(prefix.length()), bytes);
			}
		});
		JSONObject manifest = JSONUtil.parseObj(text(required(rooted, MANIFEST)));
		String kind = manifest.getStr("expertType");
		if (!AiExpertKindEnums.AGENT.getType().equals(kind) && !AiExpertKindEnums.TEAM.getType().equals(kind)) {
			throw new IllegalArgumentException("expertType 必须为 agent 或 team");
		}
		String lead = key(manifest.getStr("agentName"));
		String rules = rules(rooted);
		SkillMetadataDTO main = readAgent(rooted, lead);
		String name = localized(manifest.get("profession"),
				localized(manifest.get("displayName"), manifest.getStr("name")));
		String description = localized(manifest.get("displayDescription"),
				StrUtil.blankToDefault(manifest.getStr("description"), main.getDescription()));
		List<Agent> agents = new ArrayList<>();
		if (AiExpertKindEnums.TEAM.getType().equals(kind)) {
			JSONObject info = manifest.getJSONObject("teamInfo");
			if (info == null || !lead.equals(info.getStr("leadAgent"))) {
				throw new IllegalArgumentException("专家团主专家配置不一致");
			}
			List<String> members = info.getBeanList("memberAgents", String.class);
			if (CollUtil.isEmpty(members) || members.size() > 30) {
				throw new IllegalArgumentException("专家团需包含 1 至 30 位参与成员");
			}
			List<String> ids = new ArrayList<>();
			ids.add(lead);
			ids.addAll(members);
			if (ids.stream().distinct().count() != ids.size()) {
				throw new IllegalArgumentException("专家团成员不能重复");
			}
			if (rooted.containsKey(SETTINGS_JSON)
					&& !lead.equals(JSONUtil.parseObj(text(rooted.get(SETTINGS_JSON))).getStr("agent"))) {
				throw new IllegalArgumentException("settings.json 的 agent 与主专家不一致");
			}
			List<JSONObject> metadata = manifest.getBeanList("members", JSONObject.class);
			for (String id : ids) {
				SkillMetadataDTO role = readAgent(rooted, key(id));
				JSONObject member = metadata == null ? new JSONObject()
						: metadata.stream()
							.filter(item -> id.equals(item.getStr("id")))
							.findFirst()
							.orElse(new JSONObject());
				String expectedRole = id.equals(lead) ? "lead" : "member";
				if (member.containsKey("role") && !expectedRole.equals(member.getStr("role"))) {
					throw new IllegalArgumentException("成员角色与 teamInfo 不一致：" + id);
				}
				agents.add(new Agent(id, localized(member.get("name"), id),
						localized(member.get("profession"), role.getDescription()), role.getMarkdownContent() + rules,
						avatar(rooted, member.getStr("avatar"))));
			}
		}
		List<Skill> skills = new ArrayList<>();
		List<String> paths = manifest.getBeanList("skills", String.class);
		if (paths != null) {
			if (paths.size() > 50 || paths.stream().distinct().count() != paths.size()) {
				throw new IllegalArgumentException("Skill 数量超限或路径重复");
			}
			for (String path : paths) {
				String directory = safePath(path) + StrUtil.SLASH;
				String content = text(required(rooted, directory + SKILL_MD));
				Map<String, byte[]> support = new LinkedHashMap<>();
				for (var entry : rooted.entrySet()) {
					if (entry.getKey().startsWith(directory) && !entry.getKey().equals(directory + SKILL_MD)) {
						support.put(entry.getKey().substring(directory.length()), entry.getValue());
					}
					else if (entry.getKey().startsWith(LICENSE_DIR)) {
						support.put(LICENSE_TARGET + entry.getKey().substring(LICENSE_DIR.length()), entry.getValue());
					}
				}
				skills.add(new Skill(content, support));
			}
		}
		return new Package(kind, name, description, main.getMarkdownContent() + rules,
				avatar(rooted, manifest.getStr("avatar")), lead, agents, skills);
	}

	private SkillMetadataDTO readAgent(Map<String, byte[]> files, String id) {
		SkillMetadataDTO result = markdown.parse(text(required(files, AGENTS_DIR + id + MD_SUFFIX)));
		if (!id.equals(result.getName()) || StrUtil.isBlank(result.getMarkdownContent())) {
			throw new IllegalArgumentException("Agent 名称或正文无效：" + id);
		}
		return result;
	}

	private static String rules(Map<String, byte[]> files) {
		StringBuilder value = new StringBuilder();
		files.keySet()
			.stream()
			.filter(path -> path.startsWith(RULES_DIR) && path.endsWith(MD_SUFFIX))
			.sorted()
			.forEach(path -> value.append(StrUtil.LF)
				.append(StrUtil.LF)
				.append("##")
				.append(StrUtil.SPACE)
				.append(path)
				.append(StrUtil.LF)
				.append(StrUtil.LF)
				.append(text(files.get(path))));
		return value.toString();
	}

	private static String avatar(Map<String, byte[]> files, String path) {
		if (StrUtil.isBlank(path)) {
			return StrUtil.EMPTY;
		}
		byte[] bytes = files.get(safePath(path));
		if (bytes == null) {
			return StrUtil.EMPTY; // 部分官方包只声明头像，没有附带文件。
		}
		String extension = path.substring(path.lastIndexOf(CharUtil.DOT) + 1).toLowerCase(Locale.ROOT);
		String mime = switch (extension) {
			case "png" -> "image" + StrUtil.SLASH + "png";
			case "jpg", "jpeg" -> "image" + StrUtil.SLASH + "jpeg";
			case "gif" -> "image" + StrUtil.SLASH + "gif";
			case "webp" -> "image" + StrUtil.SLASH + "webp";
			default -> throw new IllegalArgumentException("头像仅支持 PNG/JPEG/GIF/WebP");
		};
		String result = DATA_URL_PREFIX + mime + BASE64_MARK + Base64.getEncoder().encodeToString(bytes);
		if (result.length() > 500000) {
			throw new IllegalArgumentException("头像过大，请压缩后重新导入");
		}
		return result;
	}

	private static String localized(Object value, String fallback) {
		if (value instanceof Map<?, ?> map) {
			Object localized = map.get("zh");
			if (!(localized instanceof String text) || StrUtil.isBlank(text)) {
				localized = map.get("en");
			}
			return localized instanceof String text && StrUtil.isNotBlank(text) ? text : fallback;
		}
		return value instanceof String text && StrUtil.isNotBlank(text) ? text : fallback;
	}

	private static String key(String value) {
		if (value == null || !value.matches("[a-zA-Z0-9_-]{1,64}")) {
			throw new IllegalArgumentException("Agent 标识无效");
		}
		return value;
	}

	private static byte[] required(Map<String, byte[]> files, String path) {
		byte[] value = files.get(path);
		if (value == null) {
			throw new IllegalArgumentException("压缩包缺少文件：" + path);
		}
		return value;
	}

	private static void readEntry(Map<String, byte[]> files, String name, InputStream input) throws IOException {
		String path = safePath(name);
		byte[] bytes = input.readNBytes(MAX_FILE + 1);
		if (bytes.length > MAX_FILE || files.size() >= 1000
				|| files.values().stream().mapToLong(item -> item.length).sum() + bytes.length > MAX_TOTAL) {
			throw new IllegalArgumentException("压缩包展开后过大或文件数量超过 1000");
		}
		if (files.putIfAbsent(path, bytes) != null) {
			throw new IllegalArgumentException("压缩包存在重复路径：" + path);
		}
	}

	private static String safePath(String value) {
		if (value == null) {
			throw new IllegalArgumentException("压缩包路径不能为空");
		}
		String path = value.replace(CharUtil.BACKSLASH, CharUtil.SLASH);
		while (path.startsWith(RELATIVE_PREFIX)) {
			path = path.substring(RELATIVE_PREFIX.length());
		}
		while (path.endsWith(StrUtil.SLASH)) {
			path = path.substring(0, path.length() - 1);
		}
		if (StrUtil.isBlank(path) || path.startsWith(StrUtil.SLASH) || path
			.contains(StrUtil.COLON) || path.indexOf('\0') >= 0 || List.of(path.split(StrUtil.SLASH, -1))
				.stream()
				.anyMatch(
						part -> StrUtil.isEmpty(part) || StrUtil.DOT.equals(part) || StrUtil.DOUBLE_DOT.equals(part))) {
			throw new IllegalArgumentException("压缩包路径无效：" + value);
		}
		return path;
	}

	private static String text(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder()
				.decode(ByteBuffer.wrap(bytes))
				.toString()
				.replace(StrUtil.CRLF, StrUtil.LF);
		}
		catch (CharacterCodingException ex) {
			throw new IllegalArgumentException("插件配置和 Markdown 必须为 UTF-8 文本", ex);
		}
	}

}
