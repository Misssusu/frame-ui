package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.constant.ProofreadHandleStatusEnum;
import com.shiwensoft.frame.aigc.dto.AiProofreadDimensionRequest;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobResultEntity;
import com.shiwensoft.frame.aigc.support.proofread.PreparedProofreadContent;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadAnchorService;
import com.shiwensoft.frame.aigc.support.proofread.ProofreadSearchSegment;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiProofreadCheckJobServiceImplAnchoringTests {

	private final ProofreadAnchorService anchorService = new ProofreadAnchorService();

	private final AiProofreadCheckJobServiceImpl jobService = new AiProofreadCheckJobServiceImpl(null, null, null,
			null, null, null, null, anchorService, null, null, null);

	@Test
	@SuppressWarnings("unchecked")
	void shouldKeepSameTextAsIndependentHitsWhenContextsLocateDifferentOccurrences() {
		PreparedProofreadContent prepared = anchorService
				.prepare("<p data-proofread-block-id=\"block-1\">甲乙中甲乙</p>");
		String response = """
				[
				  {
				    "text": "甲乙",
				    "category": "语言规范",
				    "type": "重复命中",
				    "description": "第一处",
				    "suggestion": "修改",
				    "changeTo": "甲丙",
				    "blockId": "block-1",
				    "contextBefore": "",
				    "contextAfter": "中"
				  },
				  {
				    "text": "甲乙",
				    "category": "语言规范",
				    "type": "重复命中",
				    "description": "第二处",
				    "suggestion": "修改",
				    "changeTo": "甲丁",
				    "blockId": "block-1",
				    "contextBefore": "中",
				    "contextAfter": ""
				  }
				]
				""";

		List<AiProofreadCheckJobResultEntity> results = ReflectionTestUtils.invokeMethod(jobService, "parseResult",
				response, 99L, prepared);

		assertThat(results).hasSize(2);
		assertThat(results).extracting(AiProofreadCheckJobResultEntity::getStartOffset).containsExactly(0, 3);
		assertThat(results).extracting(AiProofreadCheckJobResultEntity::getEndOffset).containsExactly(2, 5);
		assertThat(results).extracting(AiProofreadCheckJobResultEntity::getAnchorStatus)
				.containsOnly("LOCATED");
		assertThat(results).extracting(AiProofreadCheckJobResultEntity::getHandleStatus)
				.containsOnly("PENDING");
	}

	@Test
	void shouldTranslateSegmentLocalOffsetsToOwningBlockOffsets() {
		ProofreadSearchSegment segment = new ProofreadSearchSegment("parent", 0, 4, "后段敏感词");

		AiProofreadCheckJobResultEntity result = ReflectionTestUtils.invokeMethod(jobService,
				"createSensitiveResult", 88L, "敏感", segment, 2, 4);

		assertThat(result).isNotNull();
		assertThat(result.getBlockId()).isEqualTo("parent");
		assertThat(result.getStartOffset()).isEqualTo(6);
		assertThat(result.getEndOffset()).isEqualTo(8);
		assertThat(result.getContextBefore()).isEqualTo("后段");
		assertThat(result.getContextAfter()).isEqualTo("词");
		assertThat(result.getAnchorStatus()).isEqualTo("LOCATED");
	}

	@Test
	void shouldKeepEmptyAnchoredBlocksWhenCleaningModelInput() {
		String cleaned = ReflectionTestUtils.invokeMethod(jobService, "cleanHtmlForProofread", """
				<p data-proofread-block-id="empty" class="mso" style="color:red"><img src="data:image/png;base64,AAAA"></p>
				<p data-proofread-block-id="content">正文</p>
				""");

		PreparedProofreadContent prepared = anchorService.prepare(cleaned);

		assertThat(cleaned).doesNotContain("class=", "style=", "data:image");
		assertThat(prepared.blocks()).extracting(block -> block.blockId())
				.containsExactly("empty", "content");
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldDeduplicateOnlyTheSameLocatedHit() {
		AiProofreadCheckJobResultEntity first = locatedResult(0, 2);
		AiProofreadCheckJobResultEntity duplicate = locatedResult(0, 2);
		AiProofreadCheckJobResultEntity secondOccurrence = locatedResult(3, 5);

		List<AiProofreadCheckJobResultEntity> results = ReflectionTestUtils.invokeMethod(jobService,
				"filterAndDeduplicateResults", List.of(first, duplicate, secondOccurrence));

		assertThat(results).containsExactly(first, secondOccurrence);
	}

	@Test
	void shouldAcceptAffectedWorkingStateFromFrontend() {
		assertThat(ProofreadHandleStatusEnum.supports("AFFECTED")).isTrue();
	}

	@Test
	void shouldTreatMalformedModelOutputAsRoundFailure() {
		PreparedProofreadContent prepared = anchorService.prepare("<p>正文</p>");

		assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(jobService, "parseResult", "not-json", 99L,
				prepared)).hasMessageContaining("解析 AI 校对结果失败");
	}

	@Test
	@SuppressWarnings("unchecked")
	void shouldRepairUnterminatedDescriptionFromModelResult() {
		PreparedProofreadContent prepared = anchorService
				.prepare("<p data-proofread-block-id=\"block-1\">验收标准和方法</p>");
		String response = """
				[
				  {
				    "category": "一般性差错",
				    "type": "错别字",
				    "text": "验收标准和方法",
				    "description": "上下文为：'验收标准和方法'',
				    "suggestion": "确认原文",
				    "changeTo": "验收标准和方法",
				    "blockId": "block-1"
				  }
				]
				""";

		List<AiProofreadCheckJobResultEntity> results = ReflectionTestUtils.invokeMethod(jobService, "parseResult",
				response, 99L, prepared);

		assertThat(results).hasSize(1);
		AiProofreadCheckJobResultEntity result = results.get(0);
		assertThat(result.getDescription()).contains("验收标准和方法");
		assertThat(result.getBlockId()).isEqualTo("block-1");
		assertThat(result.getAnchorStatus()).isEqualTo("LOCATED");
	}

	@Test
	void shouldRejectMalformedDimensionsBeforeCreatingRound() {
		List<AiProofreadDimensionRequest> malformed = Collections.singletonList(null);

		assertThatThrownBy(() -> jobService.startProofreadRound(3L, 1, "示例.docx", "<p>正文</p>", malformed))
				.hasMessage("校对维度配置无效");
	}

	@Test
	void shouldKeepEmptyDimensionsCompatibleForLegacyStartEndpoint() {
		assertThatCode(() -> ReflectionTestUtils.invokeMethod(jobService, "validateDimensions", null, false))
				.doesNotThrowAnyException();
	}

	private AiProofreadCheckJobResultEntity locatedResult(int startOffset, int endOffset) {
		AiProofreadCheckJobResultEntity result = new AiProofreadCheckJobResultEntity();
		result.setCategory("语言规范");
		result.setIssueType("错别字");
		result.setIssueText("甲乙");
		result.setBlockId("block-1");
		result.setStartOffset(startOffset);
		result.setEndOffset(endOffset);
		result.setAnchorStatus("LOCATED");
		return result;
	}

}
