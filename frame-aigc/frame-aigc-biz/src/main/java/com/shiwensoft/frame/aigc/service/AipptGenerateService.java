package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AipptOutlineGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptSlidesGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.vo.AipptSseEvent;
import com.shiwensoft.frame.aigc.vo.AipptVisualRegenerationDoneVO;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * AI 演示文稿流式生成服务。
 */
public interface AipptGenerateService {

	Flux<ServerSentEvent<AipptSseEvent<?>>> generateOutline(AipptOutlineGenerateDTO dto);

	Flux<ServerSentEvent<AipptSseEvent<?>>> generateSlides(AipptSlidesGenerateDTO dto);

	Mono<AipptVisualRegenerationDoneVO> regenerateVisual(AipptVisualRegenerateDTO dto);

}
