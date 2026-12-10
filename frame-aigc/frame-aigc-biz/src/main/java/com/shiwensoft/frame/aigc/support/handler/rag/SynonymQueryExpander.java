package com.shiwensoft.frame.aigc.support.handler.rag;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.entity.AiTerminologyEntity;
import com.shiwensoft.frame.aigc.mapper.AiTerminologyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.BiConsumer;

/**
 * 同义词查询扩展器
 * <p>
 * 基于 ai_terminology 词典（标准词 + pid 挂载的同义词，互为等价组），
 * 只加载知识库勾选的术语组，将用户查询中命中的词替换为组内其他词，生成低权重同义变体查询，用于向量检索补召回。
 * 知识库未勾选术语组、词典为空或未命中时仅返回原查询，链路行为不变。
 * </p>
 *
 * @author frame
 * @date 2026/7/2
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SynonymQueryExpander {

    /**
     * 同义变体权重：补召回不喧宾夺主，仅参与合并排序，不参与 minScore 过滤
     */
    public static final double SYNONYM_WEIGHT = 0.2;

    /**
     * 单次查询最多生成的变体数，防止多词命中导致组合爆炸
     */
    private static final int MAX_VARIANTS = 3;

    private final AiTerminologyMapper terminologyMapper;

    /**
     * 加权查询
     *
     * @param text   查询文本
     * @param weight 权重，原查询 1.0，同义变体 0.2
     */
    public record ExpandedQuery(String text, double weight) {
    }

    /**
     * 将查询扩展为加权查询列表
     *
     * @param query          用户原始查询
     * @param terminologyIds 知识库选中的术语组ID（标准词 termId），为空表示该知识库未启用同义词扩展
     * @return 首项恒为原查询(weight=1.0)，其后为同义变体(weight=0.2)，最多 MAX_VARIANTS 个
     */
    public List<ExpandedQuery> expand(String query, Long[] terminologyIds) {
        return expand(query, terminologyIds, SynonymQueryExpander::ignoreDegradation);
    }

    /**
     * 将查询扩展为加权查询列表，并报告不阻断主检索的降级信息。
     * <p>
     * 术语词典查询异常时仍只返回原查询，同时通过回调输出稳定错误码和脱敏文案；
     * 回调本身异常也不会影响查询扩展结果。
     * </p>
     *
     * @param query               用户原始查询
     * @param terminologyIds      知识库选中的术语组 ID；为空表示不启用同义词扩展
     * @param degradationConsumer 降级回调，依次接收错误码和脱敏文案，不可为 {@code null}
     * @return 首项恒为原查询，其后为最多 {@value #MAX_VARIANTS} 个低权重同义变体
     */
    public List<ExpandedQuery> expand(String query, Long[] terminologyIds,
                                      BiConsumer<String, String> degradationConsumer) {
        List<ExpandedQuery> result = new ArrayList<>();
        result.add(new ExpandedQuery(query, 1.0D));
        // 未勾选术语组 = 该知识库不启用同义词扩展
        if (StrUtil.isBlank(query) || ArrayUtil.isEmpty(terminologyIds)) {
            return result;
        }

        try {
            List<Long> ids = List.of(terminologyIds);
            List<AiTerminologyEntity> terminologyList = terminologyMapper
                    .selectList(Wrappers.<AiTerminologyEntity>lambdaQuery()
                            .in(AiTerminologyEntity::getTermId, ids)
                            .or()
                            .in(AiTerminologyEntity::getPid, ids));
            if (CollUtil.isEmpty(terminologyList)) {
                return result;
            }

            for (String variant : generateVariants(query, buildSynonymGroups(terminologyList))) {
                result.add(new ExpandedQuery(variant, SYNONYM_WEIGHT));
            }
        } catch (Exception e) {
            // 同义词扩展是补召回增强，任何失败都不阻断主检索链路
            log.warn("同义词扩展失败，仅使用原查询检索: {}", e.getMessage(), e);
            notifyDegradation(degradationConsumer,
                    "SYNONYM_DICTIONARY_UNAVAILABLE",
                    "同义词词典不可用，已仅使用原问题检索");
        }
        return result;
    }

    private static void notifyDegradation(BiConsumer<String, String> degradationConsumer,
                                          String code, String safeMessage) {
        try {
            degradationConsumer.accept(code, safeMessage);
        }
        catch (RuntimeException exception) {
            log.debug("报告同义词扩展降级信息失败，已忽略: {}", exception.getMessage(), exception);
        }
    }

    private static void ignoreDegradation(String code, String safeMessage) {
        // 未开启执行溯源时保持原有降级行为，不额外处理。
    }

    /**
     * 按等价组组织词典：标准词(termId)与其子词(pid=termId)互为同义
     */
    private Map<Long, List<String>> buildSynonymGroups(List<AiTerminologyEntity> terminologyList) {
        Map<Long, List<String>> groups = new LinkedHashMap<>();
        for (AiTerminologyEntity term : terminologyList) {
            if (StrUtil.isBlank(term.getWord())) {
                continue;
            }
            boolean isStandard = Objects.isNull(term.getPid()) || term.getPid() == 0L;
            Long groupId = isStandard ? term.getTermId() : term.getPid();
            groups.computeIfAbsent(groupId, k -> new ArrayList<>()).add(term.getWord());
        }
        return groups;
    }

    /**
     * 遍历等价组生成替换变体，去重、剔除与原查询相同者，总数上限 MAX_VARIANTS
     */
    private List<String> generateVariants(String query, Map<Long, List<String>> groups) {
        Set<String> variants = new LinkedHashSet<>();
        for (List<String> words : groups.values()) {
            for (String word : words) {
                if (!query.contains(word)) {
                    continue;
                }
                for (String synonym : words) {
                    if (synonym.equals(word)) {
                        continue;
                    }
                    String variant = query.replace(word, synonym);
                    if (!variant.equals(query)) {
                        variants.add(variant);
                    }
                    if (variants.size() >= MAX_VARIANTS) {
                        return new ArrayList<>(variants);
                    }
                }
            }
        }
        return new ArrayList<>(variants);
    }

}
