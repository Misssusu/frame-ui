package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.admin.api.utils.ByteArrayMultipartFile;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderVisualEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderVisualStatusEnum;
import com.shiwensoft.frame.aigc.mapper.AiTenderVisualMapper;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderStateConflictException;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.util.R;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * AI 标书信息图资产服务。
 */
@Component
@RequiredArgsConstructor
public class AiTenderVisualService {

	private static final long MAX_PNG_BYTES = 10L * 1024 * 1024;

	private static final byte[] PNG_SIGNATURE = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A,
			0x0A };

	private final AiTenderVisualMapper visualMapper;

	private final RemoteFileService remoteFileService;

	private final AiTenderVisualExecutor visualExecutor;

	/**
	 * 查询工作台可见的信息图。失败与已丢弃记录不会返回前端。
	 */
	public List<AiTenderVisualEntity> listVisible(Long projectId, Long tenantId) {
		return visualMapper.selectVisibleByProject(projectId, tenantId);
	}

	/**
	 * 查询 Word 导出的当前启用信息图。
	 */
	public List<AiTenderVisualEntity> listEnabled(Long projectId, Long tenantId) {
		return visualMapper.selectEnabledByProject(projectId, tenantId);
	}

	/**
	 * 正文生成成功后丢弃旧图，并创建独立信息图任务。
	 */
	public void schedule(AiTenderProjectEntity project, AiTenderSectionEntity section, Long tenantId,
			String username) {
		visualMapper.logicalDiscardBySection(project.getId(), section.getId(), tenantId);
		if (!Boolean.TRUE.equals(project.getAutoIllustration())) {
			return;
		}
		AiTenderVisualEntity visual = new AiTenderVisualEntity();
		visual.setId(IdUtil.getSnowflakeNextId());
		visual.setProjectId(project.getId());
		visual.setSectionId(section.getId());
		visual.setSectionContentVersion(section.getContentVersion());
		visual.setStatus(AiTenderVisualStatusEnum.GENERATING);
		visual.setTenantId(tenantId);
		visual.setCreateBy(username);
		visual.setUpdateBy(username);
		visual.setDelFlag(CommonConstants.STATUS_NORMAL);
		if (visualMapper.insert(visual) != 1) {
			throw new AiTenderDataException("标书信息图任务保存失败");
		}
		dispatchAfterCommit(project.getId(), tenantId);
	}

	/**
	 * 浏览器渲染 AntV 语法后上传 PNG。
	 */
	public AiTenderVisualEntity saveRendered(Long projectId, Long visualId, MultipartFile file, Long tenantId,
			String username) {
		AiTenderVisualEntity visual = requireVisual(projectId, visualId, tenantId);
		if (visual.getStatus() != AiTenderVisualStatusEnum.WAIT_RENDER) {
			throw new AiTenderStateConflictException("当前信息图不处于待渲染状态");
		}
		byte[] bytes = pngBytes(file);
		String storageName = StrUtil.format("ai-tender-visual-{}-{}.png", projectId, visualId);
		R<?> response = remoteFileService.innerUpload(
				new ByteArrayMultipartFile(storageName, storageName, "image/png", bytes), storageName);
		visual.setImageUrl(uploadedUrl(response));
		visual.setImageHash(sha256(bytes));
		visual.setStatus(AiTenderVisualStatusEnum.ENABLED);
		visual.setErrorMessage(null);
		visual.setUpdateBy(username);
		if (visualMapper.updateById(visual) != 1) {
			throw new AiTenderDataException("信息图渲染结果保存失败");
		}
		return visual;
	}

	/**
	 * 浏览器渲染失败时静默终止，不重试。
	 */
	public void failRender(Long projectId, Long visualId, Long tenantId, String username) {
		AiTenderVisualEntity visual = requireVisual(projectId, visualId, tenantId);
		if (visual.getStatus() == AiTenderVisualStatusEnum.WAIT_RENDER) {
			visualMapper.updateStatus(visualId, projectId, tenantId, AiTenderVisualStatusEnum.FAILED,
					"浏览器渲染失败", username);
		}
	}

	/**
	 * 启用或停用已有 PNG。
	 */
	public AiTenderVisualEntity setEnabled(Long projectId, Long visualId, boolean enabled, Long tenantId,
			String username) {
		AiTenderVisualEntity visual = requireVisual(projectId, visualId, tenantId);
		if (StrUtil.isBlank(visual.getImageUrl())
				|| (visual.getStatus() != AiTenderVisualStatusEnum.ENABLED
						&& visual.getStatus() != AiTenderVisualStatusEnum.DISABLED)) {
			throw new AiTenderStateConflictException("当前信息图还没有可用 PNG");
		}
		visual.setStatus(enabled ? AiTenderVisualStatusEnum.ENABLED : AiTenderVisualStatusEnum.DISABLED);
		visual.setUpdateBy(username);
		if (visualMapper.updateById(visual) != 1) {
			throw new AiTenderDataException("信息图状态保存失败");
		}
		return visual;
	}

	/**
	 * 逻辑删除信息图，不物理删除对象存储文件。
	 */
	public void remove(Long projectId, Long visualId, Long tenantId) {
		requireVisual(projectId, visualId, tenantId);
		if (visualMapper.logicalDiscardById(visualId, projectId, tenantId) == 0) {
			throw new AiTenderNotFoundException("信息图不存在或已删除");
		}
	}

	private AiTenderVisualEntity requireVisual(Long projectId, Long visualId, Long tenantId) {
		AiTenderVisualEntity visual = visualMapper.selectByIdInProject(visualId, projectId, tenantId);
		if (visual == null) {
			throw new AiTenderNotFoundException("信息图不存在或不属于当前项目");
		}
		return visual;
	}

	private byte[] pngBytes(MultipartFile file) {
		if (file == null || file.isEmpty() || file.getSize() > MAX_PNG_BYTES) {
			throw new AiTenderBadRequestException("信息图 PNG 不能为空且不能超过 10 MB");
		}
		try {
			byte[] bytes = file.getBytes();
			if (bytes.length < PNG_SIGNATURE.length) {
				throw new AiTenderBadRequestException("信息图渲染结果不是有效 PNG");
			}
			for (int index = 0; index < PNG_SIGNATURE.length; index++) {
				if (bytes[index] != PNG_SIGNATURE[index]) {
					throw new AiTenderBadRequestException("信息图渲染结果不是有效 PNG");
				}
			}
			return bytes;
		}
		catch (IOException exception) {
			throw new AiTenderBadRequestException("信息图 PNG 读取失败", exception);
		}
	}

	private String uploadedUrl(R<?> response) {
		if (response == null || !response.isOk() || !(response.getData() instanceof Map<?, ?> data)
				|| !(data.get("url") instanceof String url) || StrUtil.isBlank(url) || url.length() > 1000) {
			throw new AiTenderDataException("信息图 PNG 上传失败");
		}
		return url;
	}

	private String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("当前运行环境不支持 SHA-256", exception);
		}
	}

	private void dispatchAfterCommit(Long projectId, Long tenantId) {
		Runnable dispatch = () -> visualExecutor.execute(projectId, tenantId);
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			dispatch.run();
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				dispatch.run();
			}
		});
	}

}
