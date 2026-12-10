# pigx-common-typesafe

为当前 LangChain4j `1.23.0 / 1.23.0-beta33` 保留 [PR #6754](https://github.com/langchain4j/langchain4j/pull/6754) 的图片输入和 Box 问答能力。

使用独立包名 `com.pig4cloud.pigx.common.typesafe`，不会覆盖官方类。模块已加入 `pigx-common-aitools` 聚合与 BOM；需要使用图片决策的业务模块须显式添加依赖并使用本模块的 `TypeSafeDecisionModel`。`pigx-aigc-biz` 已切换到本模块，现有决策参数与业务逻辑保持原状。

## 接入

```xml
<dependency>
    <groupId>com.pig4cloud</groupId>
    <artifactId>pigx-common-typesafe</artifactId>
</dependency>
```

```java
import com.pig4cloud.pigx.common.typesafe.TypeSafeBoxAnswer;
import com.pig4cloud.pigx.common.typesafe.TypeSafeBoxQuestion;
import com.pig4cloud.pigx.common.typesafe.TypeSafeDecisionModel;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.model.decision.request.DecisionRequest;
import dev.langchain4j.model.decision.request.YesNoQuestion;
import java.util.Map;

var model = TypeSafeDecisionModel.builder()
        .apiKey(System.getenv("TYPESAFE_API_KEY"))
        .modelName("jev-1.14.0")
        .build();

var request = DecisionRequest.builder()
        .inputFields(Map.of("photo", ImageContent.from(base64Image, "image/jpeg")))
        .question("visible", YesNoQuestion.from("Is there a coffee mug in `photo`?"))
        .question("mug", TypeSafeBoxQuestion.of("the coffee mug in `photo`"))
        .build();

var response = model.decide(request);
TypeSafeBoxAnswer box = response.answer("mug", TypeSafeBoxAnswer.class);
// 左上角像素坐标：box.left() * imageWidth、box.top() * imageHeight。
// 异步调用：model.decideAsync(request)，返回 CompletableFuture<DecisionResponse>。
```

`base64Image` 是图片原始字节的 Base64 编码，不是 URL 或完整的 data URI。也可使用 `.inputContents(List.of(TextContent.from("..."), ImageContent.from(...)))`；命名字段的值支持单个图片或内容列表。使用 1.23.0 的类型化输入 API：文本用 `input`，命名字段用 `inputFields`，内容列表用 `inputContents`。本地适配器不支持 `inputMessages` 会话输入，遇到该类型会明确拒绝。

## 行为与限制

- 图片通过 `assets` 发送，在 `state` 中使用 `{{langchain4j-image-N}}` 引用；支持 PNG、JPEG（含 `image/jpg`），URL 图片及其他格式会抛出 `UnsupportedFeatureException`。
- 图片或 Box 问题会自动携带 `TypeSafe-Danger-Zone-Images: true`。图片大小限制由服务端执行。
- Box 使用 Jev 1.14 或更高版本，返回归一化的 `top`、`bottom`、`left`、`right`，以及可空的 `confidence`。缺失、越界和倒置坐标抛出 `InvalidDecisionResponseException`；保留上游 `1e-6` 的浮点误差容差。
- 目标不存在时服务仍可能返回 Box，因此应同时询问 `YesNoQuestion`，由业务按存在概率决定是否使用坐标。
- 无图片、无 Box 的请求不发送 `assets` 或实验性请求头。普通 Yes/No、Choice、Scale、超时、重试、日志、监听器、异步取消沿用当前版本实现。

## 维护与验证

官方模型的 client 字段及映射方法不能覆写，因此回移必要的模型、客户端、映射和 DTO，并复用官方 `DecisionModel`、`DecisionRequest`、标准回答、HTTP 与 JSON 机制。标准 YesNo/Choice/Scale 问题与回答批量委托官方 mapper；本地仅处理图片和 Box，按请求顺序合并回答。不要将这些类放入官方 `dev.langchain4j` 包中。

基线为 `langchain4j-typesafe:1.22.0-beta32`，图片和 Box 逻辑来自 PR #6754 的提交 `0501981`。现已适配 `1.23.0 / 1.23.0-beta33` 的 `DecisionInput`，图片及 Box 协议保持不变。授权与来源见 `src/main/resources/META-INF/LICENSE` 和 `NOTICE`，随模块资源分发。后续升级 LangChain4j 时需要核对这些内部 API；上游发布相应能力后可迁移到官方模型并删除本模块。

在 `pigx` 目录执行：

```shell
mvn -pl pigx-common/pigx-common-aitools/pigx-common-typesafe -am test \
  -Dtest=TypeSafeDecisionModelTests \
  -Dsurefire.failIfNoSpecifiedTests=false -DskipTests=false
```

当前测试使用模拟 HTTP 客户端，覆盖同步列表图片、异步命名图片、请求头、Box 与标准回答混合解析，纯标准/混合/纯 Box 请求的委托与回答顺序，以及倒置坐标和公开 builder 的 NaN confidence 拒绝。未调用真实 TypeSafe API，也未验证真实图片识别精度。
