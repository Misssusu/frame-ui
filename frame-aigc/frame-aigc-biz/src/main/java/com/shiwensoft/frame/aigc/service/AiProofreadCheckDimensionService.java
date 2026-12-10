package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.entity.AiProofreadCheckDimensionEntity;
import cn.hutool.core.lang.tree.Tree;
import com.baomidou.mybatisplus.spring.service.IService;

import java.util.List;

/**
 * AI校对检查维度服务接口
 * <p>
 * 提供校对检查维度的业务逻辑处理,包括维度的增删改查和树形结构构建。
 * 检查维度定义了AI校对时需要关注的各个方面,如格式规范、内容准确性、语言表述等。
 * 支持多层级的维度组织,形成树形结构以便于分类管理和选择。
 * </p>
 *
 * @author lucent
 * @date 2025-11-16 22:48:19
 */
public interface AiProofreadCheckDimensionService extends IService<AiProofreadCheckDimensionEntity> {

    /**
     * 构建检查维度的树形结构
     * <p>
     * 将所有检查维度数据组织成树形结构,用于前端树形控件展示和维度选择。
     * 树形结构支持多层级展示,根节点为 ROOT,各维度按照父子关系组织。
     * 树节点包含维度的所有核心信息,如编码、名称、分类、描述、启用状态等。
     * </p>
     *
     * <p>排序规则：</p>
     * <ul>
     *   <li>首先按维度层级(level)升序排列</li>
     *   <li>同层级按排序字段(sortOrder)升序排列</li>
     *   <li>最后按ID升序排列</li>
     * </ul>
     *
     * @return 树形结构的维度节点列表,每个节点包含维度信息和子节点
     */
    List<Tree<String>> listDimensionTree();
}
