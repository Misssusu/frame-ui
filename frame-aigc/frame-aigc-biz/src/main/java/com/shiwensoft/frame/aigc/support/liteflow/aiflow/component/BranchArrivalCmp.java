package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.core.NodeComponent;

/**
 * 空分支到达占位组件。
 * <p>
 * 当来源分支直接连接变量聚合节点时，为 LiteFlow 分支表达式提供一个无副作用执行单元。
 *
 * @author frame
 * @date 2026/08/18
 */
@LiteflowComponent(AiFlowNodeConstants.BRANCH_ARRIVAL)
public class BranchArrivalCmp extends NodeComponent {

    @Override
    public void process() {
        // 仅用于表达分支已经完成，不产生业务输出。
    }

}
