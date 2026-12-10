package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.lang.tree.Tree;
import cn.hutool.core.lang.tree.TreeNode;
import cn.hutool.core.lang.tree.TreeUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckDimensionEntity;
import com.shiwensoft.frame.aigc.mapper.AiProofreadCheckDimensionMapper;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckDimensionService;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI校对检查维度服务实现类
 * <p>
 * 实现检查维度的业务逻辑,主要功能是将平铺的维度数据转换为树形结构。
 * 使用Hutool工具库的TreeUtil实现树形结构的构建,支持多层级展示。
 * </p>
 *
 * <p>树形结构说明：</p>
 * <ul>
 *   <li>根节点ID: ROOT</li>
 *   <li>节点ID: 优先使用维度code,若为空则使用维度id</li>
 *   <li>父节点ID: 优先使用父维度parentCode,若为空则使用ROOT</li>
 *   <li>节点权重: 使用sortOrder字段,若为空则默认为0</li>
 *   <li>节点额外信息: 包含维度的所有核心字段</li>
 * </ul>
 *
 * @author lucent
 * @date 2025-11-16 22:48:19
 */
@Service
public class AiProofreadCheckDimensionServiceImpl extends ServiceImpl<AiProofreadCheckDimensionMapper, AiProofreadCheckDimensionEntity> implements AiProofreadCheckDimensionService {

    /**
     * 根节点ID常量
     * 所有顶级维度的父节点ID都为此值
     */
    private static final String ROOT_NODE_ID = "ROOT";

    /**
     * 构建检查维度的树形结构
     * <p>
     * 实现流程：
     * 1. 查询所有维度数据,按level、sortOrder、id排序
     * 2. 将维度实体转换为TreeNode对象
     * 3. 使用TreeUtil.build构建树形结构
     * </p>
     *
     * <p>节点映射规则：</p>
     * <ul>
     *   <li>节点ID: code字段优先,空则使用id字段</li>
     *   <li>父节点ID: parentCode字段优先,空则使用ROOT_NODE_ID</li>
     *   <li>节点名称: name字段</li>
     *   <li>节点权重: sortOrder字段,用于排序</li>
     *   <li>额外信息: 存储在extra Map中,包含所有维度字段</li>
     * </ul>
     *
     * @return 树形结构的维度节点列表
     */
    @Override
    public List<Tree<String>> listDimensionTree() {
        List<AiProofreadCheckDimensionEntity> dimensionList = this.list(
                Wrappers.<AiProofreadCheckDimensionEntity>lambdaQuery()
                        .orderByAsc(AiProofreadCheckDimensionEntity::getDimensionLevel)
                        .orderByAsc(AiProofreadCheckDimensionEntity::getSortOrder)
                        .orderByAsc(AiProofreadCheckDimensionEntity::getId)
        );

        List<TreeNode<String>> nodeList = dimensionList.stream().map(dimension -> {
            TreeNode<String> node = new TreeNode<>();
            String nodeId = StrUtil.blankToDefault(dimension.getCode(), String.valueOf(dimension.getId()));
            node.setId(nodeId);
            node.setParentId(StrUtil.blankToDefault(dimension.getParentCode(), ROOT_NODE_ID));
            node.setName(dimension.getName());
            node.setWeight(dimension.getSortOrder());

            Map<String, Object> extra = new HashMap<>(8);
            extra.put("dimensionId", dimension.getId());
            extra.put(AiProofreadCheckDimensionEntity.Fields.code, dimension.getCode());
            extra.put(AiProofreadCheckDimensionEntity.Fields.parentCode, dimension.getParentCode());
            extra.put(AiProofreadCheckDimensionEntity.Fields.dimensionLevel, dimension.getDimensionLevel());
            extra.put(AiProofreadCheckDimensionEntity.Fields.category, dimension.getCategory());
            extra.put(AiProofreadCheckDimensionEntity.Fields.description, dimension.getDescription());
            extra.put(AiProofreadCheckDimensionEntity.Fields.defaultEnabled, dimension.getDefaultEnabled());
            extra.put(AiProofreadCheckDimensionEntity.Fields.dimensionStatus, dimension.getDimensionStatus());
            extra.put(AiProofreadCheckDimensionEntity.Fields.sortOrder, dimension.getSortOrder());
            node.setExtra(extra);
            return node;
        }).toList();

        return TreeUtil.build(nodeList, ROOT_NODE_ID);
    }
}
