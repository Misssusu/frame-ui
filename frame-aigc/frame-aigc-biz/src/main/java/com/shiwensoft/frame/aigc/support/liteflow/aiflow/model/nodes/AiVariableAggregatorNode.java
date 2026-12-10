package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * AI 工作流变量聚合节点配置。
 *
 * @author frame
 * @date 2026/08/18
 */
@Data
public class AiVariableAggregatorNode {

    /**
     * 当前聚合节点绑定的分支节点或问题分类节点 ID。
     */
    private String sourceNodeId;

    /**
     * 聚合结果字段映射。
     */
    private List<Mapping> mappings;

    /**
     * 单个结果字段映射。
     */
    @Data
    public static class Mapping {

        /**
         * {@code result} 对象中的字段名。
         */
        private String name;

        /**
         * 各分支的候选来源；按端口顺序返回所有激活来源的数组，无来源激活时为空数组。
         */
        private List<Source> sources;

        /**
         * 旧版单来源字段，仅用于兼容已保存的 DSL。
         */
        private Integer branchIndex;

        /**
         * 旧版单来源变量路径，仅用于兼容已保存的 DSL。
         */
        private String source;

        /**
         * 返回有效来源列表；未配置 {@code sources} 时回退到旧版单来源字段。
         *
         * @return 来源列表；新旧字段均未配置时返回空列表，不返回 null
         */
        public List<Source> resolveSources() {
            if (CollUtil.isNotEmpty(sources)) {
                return sources;
            }
            if (Objects.isNull(branchIndex) && StrUtil.isBlank(source)) {
                return Collections.emptyList();
            }
            Source legacy = new Source();
            legacy.setBranchIndex(branchIndex);
            legacy.setSource(source);
            return Collections.singletonList(legacy);
        }

    }

    /**
     * 单个分支的来源变量。
     */
    @Data
    public static class Source {

        /**
         * 来源分支端口索引。
         */
        private Integer branchIndex;

        /**
         * 上游变量路径，例如 {@code node_1.content}。
         */
        private String source;

    }

}
