package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.property.LiteflowConfig;
import com.yomahub.liteflow.property.LiteflowConfigGetter;

import java.util.concurrent.TimeUnit;

/**
 * Switch 并行分支生命周期组件。
 * <p>
 * 在分支开始时建立线程作用域，在成功时等待全部配置分支到达，在失败时释放屏障并重新抛出首个异常。
 * 配合 LiteFlow {@code WHEN(...)} 实现“首错立即中断兄弟分支、全部线程安全退出后继续”的语义。
 *
 * @author frame
 * @date 2026/08/18
 */
@LiteflowComponent(AiFlowNodeConstants.PARALLEL_BRANCH_LIFECYCLE)
public class ParallelBranchLifecycleCmp extends NodeComponent {

    private static final String START = "start";

    private static final String AWAIT = "await";

    private static final String FAIL = "fail";

    @Override
    public void process() throws Exception {
        BranchTag branchTag = BranchTag.parse(this.getTag());
        AiFlowContext context = this.getContextBean(AiFlowContext.class);
        switch (branchTag.action()) {
            case START -> context.enterParallelBranch(branchTag.sourceNodeId(), branchTag.branchIndex(),
                    branchTag.branchCount(), branchTag.interruptible());
            case AWAIT -> awaitBranches(context, branchTag);
            case FAIL -> failBranches(context, branchTag);
            default -> throw new IllegalArgumentException("并行分支生命周期动作无效: " + branchTag.action());
        }
    }

    private void awaitBranches(AiFlowContext context, BranchTag branchTag) throws Exception {
        WaitTimeout waitTimeout = resolveWaitTimeout();
        try {
            context.awaitParallelBranches(branchTag.sourceNodeId(), branchTag.branchIndex(),
                    branchTag.branchCount(), waitTimeout.value(), waitTimeout.timeUnit());
        }
        finally {
            context.exitParallelBranch(branchTag.sourceNodeId());
        }
    }

    private void failBranches(AiFlowContext context, BranchTag branchTag) throws Exception {
        Exception failure = context.getParallelBranchFailure(branchTag.sourceNodeId(), branchTag.branchCount());
        if (failure == null) {
            failure = this.getSlot().getException();
        }
        if (failure == null) {
            failure = FlowException.nodeError(branchTag.sourceNodeId(), "并行分支执行失败");
        }
        context.failParallelBranches(branchTag.sourceNodeId(), branchTag.branchCount(), failure);
        context.exitParallelBranch(branchTag.sourceNodeId());
        throw failure;
    }

    @SuppressWarnings("deprecation")
    private WaitTimeout resolveWaitTimeout() {
        LiteflowConfig config = LiteflowConfigGetter.get();
        Integer maxWaitSeconds = config.getWhenMaxWaitSeconds();
        if (maxWaitSeconds != null) {
            return new WaitTimeout(maxWaitSeconds, TimeUnit.SECONDS);
        }
        return new WaitTimeout(config.getWhenMaxWaitTime(), config.getWhenMaxWaitTimeUnit());
    }

    private record WaitTimeout(long value, TimeUnit timeUnit) {
    }

    private record BranchTag(String action, String sourceNodeId, int branchIndex, int branchCount,
                             boolean interruptible) {

        private static BranchTag parse(String tag) {
            String[] parts = tag == null ? new String[0] : tag.split(":", 5);
            if (parts.length != 5 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalArgumentException("并行分支生命周期 tag 格式无效: " + tag);
            }
            try {
                return new BranchTag(parts[0], parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                        Boolean.parseBoolean(parts[4]));
            }
            catch (NumberFormatException exception) {
                throw new IllegalArgumentException("并行分支生命周期 tag 格式无效: " + tag, exception);
            }
        }

    }

}
