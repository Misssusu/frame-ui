package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.support.ilink.ILinkBindSessionService;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * iLink Bot 管理接口。
 *
 * @author frame
 * @date 2026/06/16
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ilink")
@Tag(description = "ilink", name = "iLink Bot 管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class ILinkBotController {

    private final ILinkBindSessionService bindSessionService;

    @Operation(summary = "创建 iLink 用户绑定会话", description = "创建 iLink 用户绑定会话")
    @PostMapping("/bind-session")
    @HasPermission("knowledge_aiDataset_edit")
    public R createBindSession(@RequestParam Long datasetId) {
        return R.ok(bindSessionService.create(datasetId, SecurityUtils.getUser()));
    }

    @Operation(summary = "查询当前 iLink 绑定状态", description = "查询当前 iLink 绑定状态")
    @GetMapping("/bind-session/current")
    @HasPermission("knowledge_aiDataset_edit")
    public R getCurrentBindSession(@RequestParam Long datasetId) {
        return R.ok(bindSessionService.getCurrent(datasetId, SecurityUtils.getUser()));
    }

    @Operation(summary = "查询 iLink 用户绑定会话", description = "查询 iLink 用户绑定会话")
    @GetMapping("/bind-session/{code}")
    @HasPermission("knowledge_aiDataset_edit")
    public R getBindSession(@PathVariable String code) {
        return R.ok(bindSessionService.getStatus(code, SecurityUtils.getUser()));
    }

}
