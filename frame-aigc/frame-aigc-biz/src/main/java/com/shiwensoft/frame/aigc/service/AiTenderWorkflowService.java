package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiTenderOutlineSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderReferenceDatasetsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRequirementsSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderRunStartDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSectionSaveDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderSettingsDTO;
import com.shiwensoft.frame.aigc.dto.AiTenderVisualStatusDTO;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderProjectTypeEnum;
import com.shiwensoft.frame.aigc.support.aitender.AiTenderDocumentContent;
import com.shiwensoft.frame.aigc.vo.AiTenderProjectVO;
import com.shiwensoft.frame.aigc.vo.AiTenderRunVO;
import com.shiwensoft.frame.aigc.vo.AiTenderSectionVO;
import com.shiwensoft.frame.aigc.vo.AiTenderSourceVO;
import com.shiwensoft.frame.aigc.vo.AiTenderWorkspaceVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * AI 投标持久化工作流。
 */
public interface AiTenderWorkflowService {

	/**
	 * 分页查询当前数据权限范围内的项目摘要。
	 * @param page 分页参数
	 * @param projectName 项目名称
	 * @param projectType 项目类型
	 * @param status 项目状态
	 * @return 项目分页
	 */
	IPage<AiTenderProjectVO> page(Page<AiTenderProjectEntity> page, String projectName,
			AiTenderProjectTypeEnum projectType, AiTenderProjectStatusEnum status);

	/**
	 * 查询项目工作区。
	 * @param projectId 项目 ID
	 * @return 工作区数据
	 */
	AiTenderWorkspaceVO getWorkspace(Long projectId);

	/**
	 * 按需查询招标源文件解析正文。
	 * @param projectId 项目 ID
	 * @return 包含解析正文的源文件
	 */
	AiTenderSourceVO getSource(Long projectId);

	/**
	 * 按需查询单个章节正文。
	 * @param projectId 项目 ID
	 * @param sectionId 章节 ID
	 * @return 包含正文的章节
	 */
	AiTenderSectionVO getSection(Long projectId, Long sectionId);

	/**
	 * 上传招标文件并创建项目。
	 * @param file 招标文件
	 * @param projectName 项目名称
	 * @param projectType 项目类型
	 * @param modelName 模型名称
	 * @param autoIllustration 是否自动生成信息图
	 * @param datasetIds 知识库 ID 列表
	 * @param referenceFiles 项目引用文件
	 * @return 新建项目工作区
	 */
	AiTenderWorkspaceVO create(MultipartFile file, String projectName, AiTenderProjectTypeEnum projectType,
			String modelName, Boolean autoIllustration, List<Long> datasetIds, List<MultipartFile> referenceFiles);

	/**
	 * 覆盖项目选择的知识库引用。
	 * @param projectId 项目 ID
	 * @param dto 知识库选择
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO saveReferenceDatasets(Long projectId, AiTenderReferenceDatasetsDTO dto);

	/**
	 * 上传项目引用资料。
	 * @param projectId 项目 ID
	 * @param files 引用文件
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO uploadReferenceFiles(Long projectId, List<MultipartFile> files);

	/**
	 * 删除项目引用资料。
	 * @param projectId 项目 ID
	 * @param referenceId 引用资料 ID
	 */
	void removeReference(Long projectId, Long referenceId);

	/**
	 * 保存项目生成设置。
	 * @param projectId 项目 ID
	 * @param dto 生成设置
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO saveSettings(Long projectId, AiTenderSettingsDTO dto);

	/**
	 * 保存浏览器渲染的信息图 PNG。
	 * @param projectId 项目 ID
	 * @param visualId 信息图 ID
	 * @param file PNG 文件
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO saveRenderedVisual(Long projectId, Long visualId, MultipartFile file);

	/**
	 * 静默标记浏览器信息图渲染失败。
	 * @param projectId 项目 ID
	 * @param visualId 信息图 ID
	 */
	void failRenderedVisual(Long projectId, Long visualId);

	/**
	 * 启用或停用信息图。
	 * @param projectId 项目 ID
	 * @param visualId 信息图 ID
	 * @param dto 启用状态
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO setVisualEnabled(Long projectId, Long visualId, AiTenderVisualStatusDTO dto);

	/**
	 * 删除信息图。
	 * @param projectId 项目 ID
	 * @param visualId 信息图 ID
	 */
	void removeVisual(Long projectId, Long visualId);

	/**
	 * 保存招标要求。
	 * @param projectId 项目 ID
	 * @param dto 招标要求
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO updateRequirements(Long projectId, AiTenderRequirementsSaveDTO dto);

	/**
	 * 保存标书大纲。
	 * @param projectId 项目 ID
	 * @param dto 大纲数据
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO saveOutline(Long projectId, AiTenderOutlineSaveDTO dto);

	/**
	 * 保存叶子章节正文。
	 * @param projectId 项目 ID
	 * @param sectionId 章节 ID
	 * @param dto 章节正文
	 * @return 更新后的工作区
	 */
	AiTenderWorkspaceVO saveSection(Long projectId, Long sectionId, AiTenderSectionSaveDTO dto);

	/**
	 * 创建并异步启动工作流任务。
	 * @param projectId 项目 ID
	 * @param dto 运行参数
	 * @return 运行状态
	 */
	AiTenderRunVO startRun(Long projectId, AiTenderRunStartDTO dto);

	/**
	 * 查询运行状态并触发遗留任务恢复。
	 * @param runId 运行 ID
	 * @return 运行状态
	 */
	AiTenderRunVO getRun(Long runId);

	/**
	 * 逻辑删除项目及其工作区数据。
	 * @param projectId 项目 ID
	 */
	void remove(Long projectId);

	/**
	 * 导出项目正文为 DOCX。
	 * @param projectId 项目 ID
	 * @return DOCX 文件内容
	 */
	AiTenderDocumentContent exportDocx(Long projectId);

}
