package com.shiwensoft.frame.aigc.support.proofread;

import cn.hutool.core.util.StrUtil;
import com.github.houbb.sensitive.word.bs.SensitiveWordBs;
import com.shiwensoft.frame.common.sensitive.util.SensitiveWordsProperties;
import com.shiwensoft.frame.common.sensitive.word.SensitiveWordCustomizer;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 文档审校专用的租户敏感词匹配器。
 *
 * <p>仅加载当前租户的自定义黑白名单，不合并 sensitive-word 内置黑名单。</p>
 */
@Component
@Lazy
@RequiredArgsConstructor
public class ProofreadSensitiveWordMatcher {

	private final SensitiveWordCustomizer sensitiveWordCustomizer;

	private final SensitiveWordsProperties sensitiveWordsProperties;

	/**
	 * 返回文本中命中的审校敏感词。
	 * @param text 待检测文本
	 * @return 命中词列表
	 */
	public List<String> findAll(String text) {
		if (StrUtil.isBlank(text)) {
			return Collections.emptyList();
		}
		return SensitiveWordBs.newInstance()
				.wordAllow(sensitiveWordCustomizer)
				.wordDeny(sensitiveWordCustomizer)
				.ignoreCase(sensitiveWordsProperties.isIgnoreCase())
				.ignoreWidth(sensitiveWordsProperties.isIgnoreWidth())
				.ignoreNumStyle(sensitiveWordsProperties.isIgnoreNumStyle())
				.ignoreChineseStyle(sensitiveWordsProperties.isIgnoreChineseStyle())
				.ignoreEnglishStyle(sensitiveWordsProperties.isIgnoreEnglishStyle())
				.ignoreRepeat(sensitiveWordsProperties.isIgnoreRepeat())
				.enableNumCheck(sensitiveWordsProperties.isEnableNumCheck())
				.enableEmailCheck(sensitiveWordsProperties.isEnableEmailCheck())
				.enableUrlCheck(sensitiveWordsProperties.isEnableUrlCheck())
				.numCheckLen(sensitiveWordsProperties.getNumCheckLen())
				.init()
				.findAll(text);
	}

}
