package com.shiwensoft.frame;

import com.shiwensoft.frame.common.job.annotation.FrameJobHandler;
import com.shiwensoft.frame.common.job.handler.JobContext;
import com.shiwensoft.frame.common.core.util.R;
import org.springframework.stereotype.Component;
import java.util.Map;

/** 仅由本地 E2E 构建临时复制到 boot，禁止随生产源码发布。 */
@Component
public class JobAnnotationE2eHandlers {
    @FrameJobHandler(value = "e2e-annotation-ok", description = "E2E注解成功")
    public R<?> success(JobContext context) {
        context.log("E2E_ANNOTATION_LOG " + context.parameters());
        return R.ok(Map.of("marker", "E2E_RESULT_OK", "parameters", context.parameters()), "E2E_SUCCESS_MESSAGE");
    }
    @FrameJobHandler(value = "e2e-annotation-failed", description = "E2E注解失败")
    public R<?> failed() {
        return R.failed(Map.of("marker", "E2E_RESULT_FAILED"), "E2E_BUSINESS_FAILED");
    }
    @FrameJobHandler(value = "e2e-annotation-null", description = "E2E注解空返回")
    public R<?> missing() { return null; }
    @FrameJobHandler(value = "e2e-annotation-throw", description = "E2E注解异常")
    public R<?> throwing() { throw new IllegalStateException("E2E_THROWN_EXCEPTION"); }
}
