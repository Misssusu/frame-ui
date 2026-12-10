package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.common.core.util.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.List;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 超级模式启动前的运行环境检查。 */
@RestController
@RequestMapping("/chat/agent")
@RequiredArgsConstructor
public class AiAgentController {

	private final AgentExecutionFacade agentExecutionFacade;

	@GetMapping("/docker/available")
	public R<Boolean> dockerAvailable() {
		return R.ok(agentExecutionFacade.isDockerAvailable());
	}

	@PostMapping("/questions/{id}/reply")
	public R<Boolean> replyQuestion(@PathVariable String id, @RequestBody QuestionReply reply) throws Exception {
		agentExecutionFacade.replyQuestion(id, reply.answers());
		return R.ok(true);
	}

	public record QuestionReply(List<List<String>> answers) {}

}
