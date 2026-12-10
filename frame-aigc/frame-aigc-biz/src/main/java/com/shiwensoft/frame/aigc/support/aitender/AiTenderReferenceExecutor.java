package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.entity.AiTenderReferenceChunkEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderReferenceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderReferenceStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceChunkMapper;
import com.shiwensoft.frame.aigc.mapper.AiTenderReferenceMapper;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 项目引用文件异步解析器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiTenderReferenceExecutor {

	private static final int CHUNK_SIZE = 1_800;

	private static final int CHUNK_OVERLAP = 200;

	private final AiTenderReferenceMapper referenceMapper;

	private final AiTenderReferenceChunkMapper chunkMapper;

	private final AiTenderSourceDocumentParser documentParser;

	private final RemoteFileService remoteFileService;

	private final TransactionTemplate transactionTemplate;

	@Async
	public void execute(Long referenceId, Long tenantId, String username) {
		try {
			TenantBroker.runAs(tenantId, ignored -> parse(referenceId, tenantId, username));
		}
		catch (Exception exception) {
			log.warn("AI 标书引用资料{}解析失败", referenceId, exception);
			try {
				TenantBroker.runAs(tenantId, ignored -> referenceMapper.updateStatus(referenceId, tenantId,
						AiTenderReferenceStatusEnum.FAILED, safeError(exception), username));
			}
			catch (Exception closeException) {
				log.error("AI 标书引用资料{}失败状态保存失败", referenceId, closeException);
			}
		}
	}

	private void parse(Long referenceId, Long tenantId, String username) {
		AiTenderReferenceEntity reference = referenceMapper.selectById(referenceId);
		if (reference == null || !tenantId.equals(reference.getTenantId())
				|| reference.getStatus() != AiTenderReferenceStatusEnum.PARSING) {
			return;
		}
		byte[] bytes = readFile(reference);
		ByteArrayMultipartFile file = new ByteArrayMultipartFile(reference.getStorageName(), reference.getFileName(),
				reference.getContentType(), bytes);
		AiTenderSourceDocumentParser.ParsedDocument parsed = documentParser.parse(file);
		List<String> chunks = split(parsed.content());
		if (chunks.isEmpty()) {
			throw new AiTenderDataException("引用资料没有可索引正文");
		}
		transactionTemplate.executeWithoutResult(status -> {
			chunkMapper.logicalDeleteByReference(referenceId, tenantId);
			for (int index = 0; index < chunks.size(); index++) {
				AiTenderReferenceChunkEntity chunk = new AiTenderReferenceChunkEntity();
				chunk.setId(IdUtil.getSnowflakeNextId());
				chunk.setProjectId(reference.getProjectId());
				chunk.setReferenceId(referenceId);
				chunk.setChunkIndex(index);
				chunk.setContent(chunks.get(index));
				chunk.setCharCount(chunks.get(index).length());
				chunk.setTenantId(tenantId);
				chunk.setCreateBy(username);
				chunk.setUpdateBy(username);
				chunk.setDelFlag(CommonConstants.STATUS_NORMAL);
				if (chunkMapper.insert(chunk) != 1) {
					throw new AiTenderDataException("引用资料切片保存失败");
				}
			}
			if (referenceMapper.updateStatus(referenceId, tenantId, AiTenderReferenceStatusEnum.READY, null,
					username) != 1) {
				throw new AiTenderDataException("引用资料状态保存失败");
			}
		});
	}

	private byte[] readFile(AiTenderReferenceEntity reference) {
		try (Response response = remoteFileService.getFile(reference.getFileUrl())) {
			if (response == null || response.status() < 200 || response.status() >= 300 || response.body() == null) {
				throw new AiTenderDataException("引用资料读取失败");
			}
			try (InputStream inputStream = response.body().asInputStream()) {
				return inputStream.readAllBytes();
			}
		}
		catch (IOException exception) {
			throw new AiTenderDataException("引用资料读取失败", exception);
		}
	}

	private List<String> split(String content) {
		String normalized = StrUtil.trim(content);
		List<String> chunks = new ArrayList<>();
		int start = 0;
		while (start < normalized.length()) {
			int end = Math.min(normalized.length(), start + CHUNK_SIZE);
			if (end < normalized.length()) {
				int paragraph = normalized.lastIndexOf('\n', end);
				if (paragraph > start + CHUNK_SIZE / 2) {
					end = paragraph;
				}
			}
			String chunk = StrUtil.trim(normalized.substring(start, end));
			if (StrUtil.isNotBlank(chunk)) {
				chunks.add(chunk);
			}
			if (end >= normalized.length()) {
				break;
			}
			start = Math.max(start + 1, end - CHUNK_OVERLAP);
		}
		return chunks;
	}

	private String safeError(Exception exception) {
		return StrUtil.subWithLength(StrUtil.blankToDefault(exception.getMessage(), "解析失败"), 0, 500);
	}

}
