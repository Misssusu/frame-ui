package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;

import java.util.List;

/**
 * AI文档切片服务接口 提供文档切片管理、向量嵌入和语义检索功能
 *
 * @author frame
 */
public interface AiSliceService extends IService<AiSliceEntity> {

	/**
	 * 删除切片及其对应的向量嵌入 同时删除数据库中的切片记录和向量数据库中的嵌入向量
	 * @param sliceIdList 待删除的切片ID列表
	 * @return 删除操作是否成功
	 */
	Boolean removeSliceAndEmbeddingById(List<Long> sliceIdList);

	/**
	 * 异步更新切片和文档的命中次数 用于统计切片的使用频率，优化检索排序
	 * @param collect 被命中的切片ID列表
	 * @param tenantId 租户ID
	 */
	void updateHitCount(List<String> collect, Long tenantId);

	/**
	 * 对文档进行切片并生成向量嵌入 将文档内容分割成合适大小的片段，并生成对应的向量表示
	 * @param documentEntity 待处理的文档实体
	 * @param sliceStatusEnums 切片处理状态枚举
	 */
	void embedSlice(AiDocumentEntity documentEntity, SliceStatusEnums sliceStatusEnums);

	/**
	 * 更新切片信息 修改切片内容后需要重新生成向量嵌入
	 * @param aiSlice 待更新的切片实体
	 * @return 更新操作是否成功
	 */
	Boolean updateSlice(AiSliceEntity aiSlice);

	/**
	 * 语义召回检索 基于向量相似度进行文档切片的语义检索
	 * @param requestDTO 召回请求参数，包含查询文本、数量限制等
	 * @return 返回相关性最高的切片列表
	 */
	List<AiSliceReCallDTO> recall(AiSliceReCallRequestDTO requestDTO);

	/**
	 * 根据文档ID删除所有相关切片和向量 当删除文档时，同步删除该文档的所有切片数据
	 * @param id 文档ID
	 */
	void removeSliceAndEmbeddingByDocumentId(Long id);

	/**
	 * 手动录入问答对（客服模式专用）
	 * <p>
	 * 支持主问题、相似问法、答案附图等特性
	 * @param dto 手动问答数据
	 * @return 是否成功
	 */
	Boolean saveManualQa(ManualQaDTO dto);

	/**
	 * AI生成相似问法
	 * <p>
	 * 根据原问题和答案，使用AI生成相似的问法
	 * @param datasetId 知识库ID
	 * @param question 原问题
	 * @param answer 原答案（可选）
	 * @param count 生成数量
	 * @return 生成的相似问法列表
	 */
	List<String> generateSimilarQuestions(Long datasetId, String question, String answer, Integer count);

	/**
	 * 获取手动问答详情
	 * <p>
	 * 根据文档ID查询问答详情，用于编辑回显
	 * @param documentId 文档ID
	 * @return 问答详情
	 */
	ManualQaDetailDTO getManualQaDetail(Long documentId);

	/**
	 * 更新手动问答
	 * <p>
	 * 删除原有切片和向量，重新创建并向量化
	 * @param dto 更新参数
	 * @return 是否成功
	 */
	Boolean updateManualQa(ManualQaUpdateDTO dto);

}
