package com.shiwensoft.frame.aigc.support.gateway.masking;

import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.IdcardUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.digest.HMac;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** 单次可信租户请求的可逆映射。无静态原值缓存，不序列化映射。 */
@Slf4j
public final class GatewayMaskingSession implements AutoCloseable {

	static final int LIMIT = 1024 * 1024;
	/** 不加括号：实测 {{...}} 等模板式写法会让模型当作未替换变量而拒绝使用。类型固定、hex 定长，无需结束符。 */
	private static final String TOKEN_PREFIX = "PIGX_";
	private static final Pattern TOKEN = Pattern.compile("PIGX_(?:EMAIL|PHONE|ID_CARD|BANK_CARD|CUSTOM|OVERLAP)_[a-f0-9]{16}");
	private static final int TOKEN_MAX_LENGTH = 31;
	/** 进程级 HMAC 密钥：同租户同值得到稳定占位符以复用上游前缀缓存，不落盘、不跨实例共享。 */
	private static final byte[] TOKEN_KEY = RandomUtil.randomBytes(32);
	private static final Pattern CREDENTIAL = Pattern.compile(
			// 前缀类密钥要求左边界，避免 task-/risk- 等普通单词命中；Bearer 值须含数字且足够长。
			"(?i)(?:(?<![a-z0-9_-])(?:sk-(?:proj-)?[a-z0-9_-]{16,}|AKIA[A-Z0-9]{16}|gh[pousr]_[a-z0-9]{20,})"
			+ "|-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"
			+ "|Bearer\\s+(?=[a-z0-9._~+/=-]*[0-9])[a-z0-9._~+/=-]{16,}"
			+ "|(?<![a-z0-9_-])eyJ[a-z0-9_-]++\\.eyJ[a-z0-9_-]++\\.[a-z0-9_-]++"
			// 赋值值须是不少于 8 位的完整口令形态，排除自然语言提问和 form.getPassword() 这类代码。
			+ "|(?:password|passwd|api[_ -]?key|(?:access[_ -]?)?token|secret|密码|口令|令牌)"
			+ "[\\s\\\"']{0,8}[:=：][\\s\\\"']{0,8}[a-z0-9!@#$%^&*_~+/=-]{8,}(?![^\\s\\\"',;}]))");
	/** 结构化参数中的凭证字段名；值非空即阻断，不依赖值形态。 */
	private static final Pattern CREDENTIAL_KEY = Pattern.compile(
			"(?i)password|passwd|api[_-]?key|(?:access[_-]?)?token|secret|密码|口令|令牌");
	private static final Pattern EMAIL = Pattern.compile("(?i)[a-z0-9.!#$%&'*+/=?^_`{|}~-]{1,64}@[a-z0-9](?:[a-z0-9.-]{0,253}[a-z0-9])?\\.[a-z]{2,63}");
	/** 支持 3-4-4 分段的横线或空格写法，例如 138-0013-8000。 */
	private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[- ]?)?1[3-9][0-9](?:[- ]?[0-9]{4}){2}(?![0-9])");
	private static final Pattern ID = Pattern.compile("(?<![0-9])[1-9][0-9]{16}[0-9Xx](?![0-9])");
	private static final Pattern ID15 = Pattern.compile("(?<![0-9])[1-9][0-9]{14}(?![0-9])");
	/** 15～19 位连续数字或 4 位一组的横线、空格分隔写法；剔除分隔符后做 Luhn 校验。下限 15 位避开毫秒时间戳与 yyyyMMddHHmmss。 */
	private static final Pattern CARD = Pattern.compile(
			"(?<![0-9])(?:[0-9]{15,19}|[0-9]{4}(?:[- ][0-9]{4}){2,3}(?:[- ][0-9]{1,3})?)(?![0-9])");
	private static final Set<String> REQUEST_FIELDS = Set.of("model", "messages", "stream", "stream_options",
			"temperature", "top_p", "n", "max_tokens", "max_completion_tokens", "stop", "presence_penalty",
			"frequency_penalty", "logit_bias", "logprobs", "top_logprobs", "seed", "tools", "tool_choice",
			"parallel_tool_calls", "response_format", "reasoning_effort", "service_tier", "user", "store", "metadata");

	private final ObjectMapper mapper;
	private final GatewayMaskingPolicy policy;
	private final String requestId;
	private final HMac hmac = SecureUtil.hmacSha256(TOKEN_KEY);
	private final List<String> normalizedWords;
	private final Map<String, String> values = new LinkedHashMap<>();
	private final Map<String, String> tokensByValue = new LinkedHashMap<>();
	private final Map<String, Integer> hits = new LinkedHashMap<>();
	private final long started = System.nanoTime();
	private final AtomicBoolean closed = new AtomicBoolean();
	private String outcome = "failed";

	private boolean structuredContent;

	/**
	 * 创建当前可信租户请求的独立映射；调用方须在成功、失败或取消后关闭。
	 * @param mapper 非 null 的应用 JSON 映射器
	 * @param policy 非 null 的可信租户策略快照，词表已通过配置校验
	 * @param requestId 非 null 的服务端请求标识，仅用于元数据审计
	 */
	public GatewayMaskingSession(ObjectMapper mapper, GatewayMaskingPolicy policy, String requestId) {
		this.mapper = mapper;
		this.policy = policy;
		this.requestId = requestId;
		this.normalizedWords = policy.words().stream().map(GatewayMaskingSession::normalize).toList();
	}

	/**
	 * 校验并脱敏 OpenAI 聊天请求，返回副本，原始树不被修改。
	 * 同一会话仅处理一次请求；映射保留至 close，失败时不得发送原文。
	 * @param original 非 null 的请求 JSON 树
	 * @return 含当前请求占位符的独立请求树
	 * @throws MaskingException 输入、敏感协议字段、凭证或资源预算不满足策略时抛出
	 */
	public synchronized JsonNode mask(JsonNode original) {
		checkSize(original.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
		if (!original.isObject()) throw failure("masking_unsupported_input");
		checkFields(original, REQUEST_FIELDS);
		// 在替换前扫描全部字段，凭证不能被自定义词或个人信息规则先覆盖。
		checkCredentials(original);
		ObjectNode request = original.deepCopy();
		if (!request.path("messages").isArray() || request.path("messages").isEmpty())
			throw failure("masking_unsupported_input");
		if (request.path("store").asBoolean()) throw failure("masking_unsupported_input");
		for (JsonNode message : request.path("messages")) maskMessage(message);
		if (request.has("tools")) {
			if (!request.get("tools").isArray()) throw failure("masking_unsupported_input");
			for (JsonNode tool : request.get("tools")) {
				checkFields(tool, Set.of("type", "function"));
				if (!"function".equals(tool.path("type").asText())) throw failure("masking_unsupported_input");
				JsonNode function = tool.path("function");
				checkFields(function, Set.of("name", "description", "parameters", "strict"));
				maskField((ObjectNode) function, "description");
				maskSchema(function.path("parameters"));
			}
		}
		if (request.has("stop")) request.set("stop", maskBusiness(request.get("stop")));
		if ("json_schema".equals(request.path("response_format").path("type").asText())) {
			JsonNode schema = request.path("response_format").path("json_schema");
			if (!schema.isObject()) throw failure("masking_unsupported_input");
			maskField((ObjectNode) schema, "description");
			maskSchema(schema.path("schema"));
		}
		// 协议字段、schema 枚举和非字符串业务数值不能安全改写时拒绝，不能原样外发。
		// OpenAI SDK 常把用户标识（如邮箱）放在 user，按业务文本替换，不能原样外发。
		maskField(request, "user");
		checkUnmasked(request);
		String format = request.path("response_format").path("type").asText();
		structuredContent = "json_object".equals(format) || "json_schema".equals(format);
		return request;
	}

	private void maskMessage(JsonNode message) {
		checkFields(message, Set.of("role", "content", "name", "tool_call_id", "tool_calls", "refusal", "reasoning_content"));
		ObjectNode object = (ObjectNode) message;
		JsonNode content = message.get("content");
		if (Objects.nonNull(content) && !content.isNull()) {
			if (content.isTextual()) maskField(object, "content");
			else if (content.isArray()) {
				for (JsonNode part : content) {
					checkFields(part, Set.of("type", "text"));
					if (!"text".equals(part.path("type").asText()) || !part.path("text").isTextual())
						throw failure("masking_unsupported_input");
					maskField((ObjectNode) part, "text");
				}
			}
			else throw failure("masking_unsupported_input");
		}
		maskField(object, "refusal");
		// DeepSeek 等思考模型要求工具调用轮次回传思考内容，按正文脱敏。
		maskField(object, "reasoning_content");
		if (message.has("tool_calls")) {
			if (!message.get("tool_calls").isArray()) throw failure("masking_unsupported_input");
			for (JsonNode tool : message.get("tool_calls")) {
				// index 来自上游响应，客户端常原样回传。
				checkFields(tool, Set.of("index", "id", "type", "function"));
				if (!"function".equals(tool.path("type").asText())) throw failure("masking_unsupported_input");
				JsonNode function = tool.path("function");
				checkFields(function, Set.of("name", "arguments"));
				if (!function.path("arguments").isTextual()) throw failure("masking_unsupported_input");
				JsonNode arguments = parse(function.get("arguments").asText());
				checkCredentials(arguments);
				((ObjectNode) function).put("arguments", maskBusiness(arguments).toString());
			}
		}
	}

	private void maskSchema(JsonNode schema) {
		if (schema.isMissingNode() || schema.isBoolean()) return;
		if (!schema.isObject()) throw failure("masking_unsupported_input");
		maskField((ObjectNode) schema, "description");
		// 只递归 schema 位置，不能改写 enum/const/default，也不能把名为 description 的属性当作说明。
		for (String key : List.of("properties", "patternProperties", "$defs", "definitions", "dependentSchemas")) {
			JsonNode map = schema.get(key);
			if (Objects.isNull(map)) continue;
			if (!map.isObject()) throw failure("masking_unsupported_input");
			map.elements().forEachRemaining(this::maskSchema);
		}
		for (String key : List.of("items", "additionalProperties", "additionalItems", "not", "if", "then", "else",
				"contains", "propertyNames", "unevaluatedProperties", "unevaluatedItems")) {
			JsonNode child = schema.get(key);
			if (Objects.isNull(child)) continue;
			if (child.isArray()) child.forEach(this::maskSchema);
			else maskSchema(child);
		}
		for (String key : List.of("allOf", "anyOf", "oneOf", "prefixItems")) {
			JsonNode children = schema.get(key);
			if (Objects.isNull(children)) continue;
			if (!children.isArray()) throw failure("masking_unsupported_input");
			children.forEach(this::maskSchema);
		}
	}

	private JsonNode maskBusiness(JsonNode node) {
		if (node.isTextual()) return TextNode.valueOf(maskText(node.asText()));
		// 历史工具参数里的数值（字节数、手机号等）命中时替换为占位符，不能拒绝：历史每轮重放，拒绝会让会话一直失败。
		if (node.isNumber()) {
			String masked = maskText(node.asText());
			return masked.equals(node.asText()) ? node : TextNode.valueOf(masked);
		}
		if (node.isObject()) {
			ObjectNode object = (ObjectNode) node;
			var names = new ArrayList<String>();
			object.fieldNames().forEachRemaining(names::add);
			for (String name : names) {
				// 协议键不能替换，必须在 JSON 转义前拒绝敏感键。
				checkRemaining(name);
				object.set(name, maskBusiness(object.get(name)));
			}
		}
		else if (node.isArray()) {
			var array = (com.fasterxml.jackson.databind.node.ArrayNode) node;
			for (int i = 0; i < array.size(); i++) array.set(i, maskBusiness(array.get(i)));
		}
		return node;
	}

	private void maskField(ObjectNode object, String key) {
		JsonNode value = object.get(key);
		if (Objects.isNull(value) || value.isNull()) return;
		if (!value.isTextual()) throw failure("masking_unsupported_input");
		object.put(key, maskText(value.asText()));
	}

	private String maskText(String text) {
		if (TOKEN.matcher(text).find()) throw failure("masking_reserved_placeholder");
		List<Match> matches = find(text);
		StringBuilder result = new StringBuilder();
		int end = 0;
		for (Match match : matches) {
			if (match.start() < end) continue;
			String value = text.substring(match.start(), match.end());
			String token = tokensByValue.get(value);
			if (Objects.isNull(token)) {
				if (values.size() >= 10000) throw failure("masking_limit_exceeded");
				token = TOKEN_PREFIX + match.kind() + StrUtil.UNDERLINE + hmac.digestHex(policy.tenantId() + StrUtil.COLON
						+ match.kind() + StrUtil.COLON + value).substring(0, 16);
				if (values.containsKey(token)) throw failure("masking_token_collision");
				values.put(token, value);
				tokensByValue.put(value, token);
			}
			hits.merge(match.kind(), 1, Integer::sum);
			result.append(text, end, match.start()).append(token);
			end = match.end();
		}
		return result.append(text, end, text.length()).toString();
	}

	private List<Match> find(String text) {
		checkBudget();
		List<Match> matches = new ArrayList<>();
		String normalized = normalize(text);
		add(matches, normalized, EMAIL, "EMAIL");
		add(matches, normalized, PHONE, "PHONE");
		add(matches, normalized, ID, "ID_CARD");
		add(matches, normalized, ID15, "ID_CARD");
		add(matches, normalized, CARD, "BANK_CARD");
		for (String word : normalizedWords) {
			checkBudget();
			int offset = 0;
			boolean ascii = word.chars().allMatch(c -> c < 128);
			while ((offset = normalized.indexOf(word, offset)) >= 0) {
				int end = offset + word.length();
				// 纯 ASCII 词按整词匹配，避免 pd 命中 update_file 这类标识符内部。
				if (!ascii || !asciiWordChar(normalized, offset - 1) && !asciiWordChar(normalized, end))
					addMatch(matches, new Match(offset, end, "CUSTOM"));
				offset = end;
			}
		}
		matches.sort(Comparator.comparingInt(Match::start).thenComparing(Comparator.comparingInt(Match::end).reversed()));
		List<Match> merged = new ArrayList<>();
		for (Match match : matches) {
			if (CollUtil.isEmpty(merged) || match.start() >= merged.get(merged.size() - 1).end()) merged.add(match);
			else {
				Match previous = merged.get(merged.size() - 1);
				if (match.end() > previous.end())
					merged.set(merged.size() - 1, new Match(previous.start(), match.end(), "OVERLAP"));
			}
		}
		return merged;
	}

	/** 全角转半角并逐字符转小写；逐字符映射保证长度不变，位置可直接用于原文（String.toLowerCase 个别字符会变长）。 */
	private static String normalize(String text) {
		char[] chars = Convert.toDBC(text).toCharArray();
		for (int i = 0; i < chars.length; i++) chars[i] = Character.toLowerCase(chars[i]);
		return new String(chars);
	}

	private static boolean asciiWordChar(String text, int index) {
		if (index < 0 || index >= text.length()) return false;
		char c = text.charAt(index);
		return CharUtil.isLetterOrNumber(c) || c == CharUtil.UNDERLINE;
	}

	private void add(List<Match> matches, String text, Pattern pattern, String kind) {
		var matcher = pattern.matcher(text);
		while (matcher.find()) {
			if (pattern == ID && !IdcardUtil.isValidCard18(matcher.group())) continue;
			if (pattern == ID15 && !IdcardUtil.isValidCard15(matcher.group())) continue;
			if (pattern == CARD && !luhn(StrUtil.removeAll(matcher.group(), StrUtil.C_SPACE, '-'))) continue;
			addMatch(matches, new Match(matcher.start(), matcher.end(), kind));
		}
	}

	private void checkBudget() {
		if (System.nanoTime() - started > 2_000_000_000L) throw failure("masking_timeout");
	}

	private void addMatch(List<Match> matches, Match match) {
		checkBudget();
		if (matches.size() >= 10000) throw failure("masking_limit_exceeded");
		matches.add(match);
	}

	private static boolean luhn(String value) {
		if (value.length() < 15 || value.length() > 19) return false;
		if (value.chars().distinct().count() == 1) return false;
		int sum = 0;
		for (int i = value.length() - 1, n = 0; i >= 0; i--, n++) {
			int digit = value.charAt(i) - '0';
			if (n % 2 == 1) { digit *= 2; if (digit > 9) digit -= 9; }
			sum += digit;
		}
		return sum % 10 == 0;
	}

	private void checkCredentials(JsonNode node) {
		if (node.isObject()) {
			var fields = node.fields();
			while (fields.hasNext()) {
				var entry = fields.next();
				checkCredentialText(entry.getKey());
				if (entry.getValue().isValueNode() && StrUtil.isNotBlank(entry.getValue().asText())) {
					if (CREDENTIAL_KEY.matcher(entry.getKey()).matches()) checkCredentialText(null);
					checkCredentialText(entry.getKey() + StrUtil.COLON + entry.getValue().asText());
				}
				checkCredentials(entry.getValue());
			}
		}
		else if (node.isArray()) node.forEach(this::checkCredentials);
		else if (node.isTextual()) checkCredentialText(node.asText());
	}

	/** text 为 null 表示调用方已判定为凭证字段。 */
	private void checkCredentialText(String text) {
		if (Objects.isNull(text) || CREDENTIAL.matcher(text).find()) {
			hits.merge("CREDENTIAL", 1, Integer::sum);
			throw failure("masking_credential_blocked");
		}
	}

	private void checkUnmasked(JsonNode node) {
		if (node.isObject()) {
			var fields = node.fields();
			while (fields.hasNext()) {
				var entry = fields.next();
				checkRemaining(entry.getKey());
				checkUnmasked(entry.getValue());
			}
		}
		else if (node.isArray()) node.forEach(this::checkUnmasked);
		else if (node.isValueNode()) checkRemaining(node.asText());
	}

	private void checkRemaining(String text) {
		// 先去掉已生成占位符，避免随机数字和自定义词误匹配占位符。
		String remaining = TOKEN.matcher(text).replaceAll(match ->
				values.containsKey(match.group()) ? StrUtil.EMPTY : java.util.regex.Matcher.quoteReplacement(match.group()));
		if (CollUtil.isNotEmpty(find(remaining)) || TOKEN.matcher(remaining).find())
			throw failure("masking_sensitive_protocol_field");
	}

	static void checkFields(JsonNode node, Set<String> names) {
		if (!node.isObject()) throw failure("masking_unsupported_input");
		node.fieldNames().forEachRemaining(name -> {
			if (!names.contains(name)) throw failure("masking_unsupported_input");
		});
	}

	JsonNode parse(String text) {
		try {
			JsonNode node = mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(text);
			if (Objects.isNull(node)) throw failure("masking_invalid_json");
			return node;
		}
		catch (Exception exception) { throw failure("masking_invalid_json"); }
	}

	/** 还原本请求的占位符；未知占位符不含原值，原样保留，避免模型复述或省略写法导致整段响应失败。 */
	synchronized String restore(String text) {
		return TOKEN.matcher(text).replaceAll(match ->
				java.util.regex.Matcher.quoteReplacement(values.getOrDefault(match.group(), match.group())));
	}

	/** 返回文本末尾可能是未完成占位符的起点，流式输出时从该位置起暂缓；没有则返回文本长度。 */
	static int pendingTokenStart(String text) {
		for (int i = Math.max(0, text.length() - TOKEN_MAX_LENGTH + 1); i < text.length(); i++) {
			if (text.charAt(i) != TOKEN_PREFIX.charAt(0)) continue;
			var matcher = TOKEN.matcher(text.substring(i));
			if (!matcher.matches() && matcher.hitEnd()) return i;
		}
		return text.length();
	}

	/** 文本是否包含占位符形态；协议标识中出现时视为异常。 */
	static boolean containsToken(String text) {
		return TOKEN.matcher(text).find();
	}

	JsonNode restoreBusiness(JsonNode node) {
		if (node.isTextual()) return TextNode.valueOf(restore(node.asText()));
		if (node.isObject()) {
			var names = new ArrayList<String>();
			node.fieldNames().forEachRemaining(names::add);
			for (String name : names) {
				if (containsToken(name)) throw failure("masking_restore_failed");
				((ObjectNode) node).set(name, restoreBusiness(node.get(name)));
			}
		}
		else if (node.isArray()) {
			var array = (com.fasterxml.jackson.databind.node.ArrayNode) node;
			for (int i = 0; i < array.size(); i++) array.set(i, restoreBusiness(array.get(i)));
		}
		return node;
	}

	static void checkSize(int size) {
		if (size > LIMIT) throw failure("masking_limit_exceeded");
	}

	/**
	 * 更新仅用于审计的固定处理结果码，不接收用户原文。
	 * @param value 非 null 的服务端结果码
	 */
	public synchronized void outcome(String value) { outcome = value; }

	/** 当前请求是否要求 JSON 结构化正文；仅供响应还原器读取。 */
	boolean structuredContent() { return structuredContent; }

	/** 清空当前请求的原值映射并记录无原文的审计元数据；重复关闭无副作用。 */
	@Override
	public synchronized void close() {
		if (!closed.compareAndSet(false, true)) return;
		values.clear();
		tokensByValue.clear();
		log.info("gateway_masking tenant_id={} request_id={} tenant_account_id={} hits={} outcome={} duration_ms={}",
				policy.tenantId(), requestId, policy.accountId(), hits, outcome, (System.nanoTime() - started) / 1_000_000);
		hits.clear();
	}

	/**
	 * 创建只携带固定错误码的拒绝异常，避免解析异常包含原文。
	 * @param code 非 null 的服务端固定错误码
	 * @return 不包含原文的脱敏异常
	 */
	public static MaskingException failure(String code) { return new MaskingException(code); }

	/** 脱敏流程的固定错误码异常，不保留可能包含原文的底层解析异常。 */
	public static final class MaskingException extends RuntimeException {
		/**
		 * @param code 非 null 的服务端固定错误码，不得包含请求正文
		 */
		public MaskingException(String code) { super(code); }
	}

	private record Match(int start, int end, String kind) { }
}
