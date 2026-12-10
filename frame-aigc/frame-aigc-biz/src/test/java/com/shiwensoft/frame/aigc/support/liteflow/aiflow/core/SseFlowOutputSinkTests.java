package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowEvent;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SseFlowOutputSinkTests {

    @Test
    void concurrentNodeCompletionsAreDeliveredBeforeFlowCompletion() throws Exception {
        SseFlowOutputSink sink = new SseFlowOutputSink(1L);
        List<AiFlowEvent> events = new CopyOnWriteArrayList<>();
        CountDownLatch firstDelivering = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        var subscription = sink.asFlux().subscribe(event -> {
            events.add(event);
            if ("alpha".equals(event.getNodeId())) {
                firstDelivering.countDown();
                try {
                    assertTrue(releaseFirst.await(5, TimeUnit.SECONDS));
                }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
        }, error -> { throw new AssertionError(error); }, completed::countDown);
        var executor = Executors.newFixedThreadPool(2);
        try {
            AiNodeDefinition alpha = node("alpha");
            AiNodeDefinition beta = node("beta");
            var first = executor.submit(() -> sink.nodeDone(alpha, null, 1L));
            assertTrue(firstDelivering.await(5, TimeUnit.SECONDS));
            var second = executor.submit(() -> {
                secondStarted.countDown();
                sink.nodeDone(beta, null, 1L);
            });
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
            try {
                // 保持第一条事件正在投递，重现并行分支发送第二条事件的竞争窗口。
                second.get(200, TimeUnit.MILLISECONDS);
            }
            catch (TimeoutException expected) {
                // 串行发送会等待第一条投递结束，而不是丢弃第二条事件。
            }
            finally {
                releaseFirst.countDown();
            }
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            sink.complete(Dict.create());
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(AiFlowEvent.Type.NODE_DONE, AiFlowEvent.Type.NODE_DONE, AiFlowEvent.Type.FLOW_DONE),
                    events.stream().map(AiFlowEvent::getType).toList());
            assertEquals(List.of("alpha", "beta"), events.stream()
                    .filter(event -> event.getType() == AiFlowEvent.Type.NODE_DONE)
                    .map(AiFlowEvent::getNodeId).toList());
        }
        finally {
            releaseFirst.countDown();
            subscription.dispose();
            executor.shutdownNow();
        }
    }

    private AiNodeDefinition node(String id) {
        AiNodeDefinition node = new AiNodeDefinition();
        node.setId(id);
        node.setType("text");
        return node;
    }
}
