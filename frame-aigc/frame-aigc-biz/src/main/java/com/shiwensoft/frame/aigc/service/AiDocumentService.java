package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.aigc.dto.AiCrawleDocumentDTO;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;

import java.io.IOException;
import java.util.List;

/**
 * AI文档服务接口
 * <p>
 * 提供知识库文档的上传、解析、切片、向量化等核心功能， 支持多种文档格式和数据源（文件、网页、数据库等）
 * </p>
 *
 * @author frame
 */
public interface AiDocumentService extends IService<AiDocumentEntity> {

    /**
     * 分页查询文档列表
     * <p>
     * 根据知识库ID、文档状态等条件查询文档列表
     * </p>
     *
     * @param page       分页参数
     * @param aiDocument 查询条件（如知识库ID、文档名称等）
     * @return 文档分页数据
     */
    Page<AiDocumentEntity> getDocumentPage(Page<AiDocumentEntity> page, AiDocumentEntity aiDocument);

    /**
     * 查询文档详情。
     *
     * @param id 文档ID
     * @param includeRoleIds 是否回填可见角色ID
     * @return 文档详情，不存在时返回 {@code null}
     */
    AiDocumentEntity getDocumentById(Long id, boolean includeRoleIds);

    /**
     * 更新文档及其可见角色配置。
     * <p>
     * roleIds 为 {@code null} 时保持原配置，空列表时清空关系，非空列表时完整替换。
     *
     * @param aiDocument 文档更新内容
     * @return 是否更新成功
     */
    boolean updateDocument(AiDocumentEntity aiDocument);

    /**
     * 保存文档
     * <p>
     * 处理不同类型的文档上传，包括文件解析、内容提取、切片处理等
     * </p>
     *
     * @param aiDocument 文档信息和配置参数
     */
    void save(AiDocumentDTO aiDocument);

    /**
     * 批量删除文档及其切片
     * <p>
     * 删除文档记录的同时，清理相关的文档切片和向量数据
     * </p>
     *
     * @param idList 文档ID列表
     * @return 删除是否成功
     */
    Boolean removeDocumentAndSliceBatchByIds(List<Long> idList);

    /**
     * 重新处理文档
     * <p>
     * 当文档处理失败或需要更新切片策略时，重新进行文档解析和切片
     * </p>
     *
     * @param documentId 文档ID
     */
    void retryDocument(Long documentId);

    /**
     * 生成文档摘要
     * <p>
     * 使用AI模型对文档内容生成摘要，便于快速了解文档主要内容
     * </p>
     *
     * @param documentEntity 待生成摘要的文档
     */
    void summaryDocument(AiDocumentEntity documentEntity);

    /**
     * 为文档实体打标签
     *
     * @param documentEntity 需要打标签的文档实体
     * @param tenantId 租户ID
     */
    void tagsDocument(AiDocumentEntity documentEntity, Long tenantId);

    /**
     * 文档向量化处理
     * <p>
     * 将文档切片转换为向量并存储到向量数据库，用于语义检索
     * </p>
     *
     * @param name 文档名称或标识
     * @return 向量化处理结果
     * @throws IOException IO异常
     */
    R embedDocument(String name) throws IOException;

    /**
     * 爬取网页文档
     * <p>
     * 从指定 URL 抓取内容供用户确认，不保存文档
     * </p>
     *
     * @param crawleDocumentDTO URL、抓取服务与 Jina CSS 选择器
     * @return 抓取的正文；配置或抓取失败时抛出异常
     */
    String crawleDocument(AiCrawleDocumentDTO crawleDocumentDTO);

    /**
     * 获取图表数据
     *
     * @param documentId 文档ID
     * @return 图表数据
     */
    R getGraphData(Long documentId);

    /**
     * 根据数据集ID和节点ID获取图节点数据
     *
     * @param datasetId 数据集ID
     * @param nodeId    节点ID
     * @return 图节点数据
     */
    R getGraphNodeData(Long datasetId, Long nodeId);

}
