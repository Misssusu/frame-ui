package com.shiwensoft.frame.aigc.dto;

import lombok.Builder;
import lombok.Data;

/**
 * RAG 溯源候选切片。
 * <p>
 * 仅描述检索链路已经返回的切片，不包含完整向量。
 * </p>
 */
@Data
@Builder
public class RagTraceCandidateDTO {

    /** 稳定候选标识，优先使用切片 ID。 */
    private String candidateId;

    /** 向量记录 ID。 */
    private String embeddingId;

    /** 文档 ID。 */
    private String documentId;

    /** 切片 ID。 */
    private String sliceId;

    /** 完整切片正文。 */
    private String content;

    /** 向量检索相似度得分，值越大越相关。 */
    private Double score;

    /** 召回阶段排名，从 1 开始。 */
    private Integer recallRank;

    /** 重排后排名，从 1 开始；未执行重排时为空。 */
    private Integer rerankRank;

    /** 排名变化，正数表示前移。 */
    private Integer rankDelta;

}
