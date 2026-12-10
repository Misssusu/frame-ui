package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.dto.AiFlowDTO;
import com.shiwensoft.frame.aigc.dto.AiFlowVerifyDTO;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.service.AiFlowService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowEvent;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.nio.charset.Charset;
import java.util.List;
import java.util.Objects;

/**
 * AI流程控制器 提供AI流程的管理功能，包括流程的创建、修改、删除、执行、导入导出等操作
 *
 * @author frame
 * @date 2026-04-24
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiFlow")
@Tag(description = "aiFlow", name = "大模型流程表管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiFlowController {

    private final AiFlowService aiFlowService;

    /**
     * 分页查询AI流程列表 支持按流程名称模糊查询，按创建时间倒序排列
     *
     * @param page   分页对象
     * @param aiFlow 查询条件
     * @return 分页结果
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_aiFlow_view")
    public R getAiFlowPage(@ParameterObject Page page, @ParameterObject AiFlowEntity aiFlow) {
        return R.ok(aiFlowService.getAiFlowPage(page, aiFlow));
    }

    /**
     * 通过ID查询AI流程详情
     *
     * @param id 流程ID
     * @return 流程详情信息
     */
    @Inner(value = false)
    @GetMapping("/details")
    @Operation(summary = "通过id查询", description = "通过id查询")
    public R getById(@RequestParam Long id) {
        AiFlowEntity aiFlow = new AiFlowEntity();
        aiFlow.setId(id);
        return aiFlowService.getAiFlow(aiFlow);
    }

    /**
     * 新增AI流程 创建新的AI处理流程配置
     *
     * @param aiFlow 流程实体对象
     * @return 操作结果
     */
    @Operation(summary = "新增大模型流程表", description = "新增大模型流程表")
    @SysLog("新增大模型流程表")
    @PostMapping
    @HasPermission("knowledge_aiFlow_add")
    public R save(@RequestBody AiFlowDTO aiFlow) {
        return aiFlowService.saveFlow(aiFlow);
    }

    /**
     * 修改AI流程 更新已有的AI流程配置信息
     *
     * @param aiFlow 流程实体对象
     * @return 操作结果
     */
    @Operation(summary = "修改大模型流程表", description = "修改大模型流程表")
    @SysLog("修改大模型流程表")
    @PutMapping
    @HasPermission("knowledge_aiFlow_edit")
    public R updateById(@RequestBody AiFlowDTO aiFlow) {
        return aiFlowService.updateFlow(aiFlow);
    }

    /**
     * 批量删除AI流程 支持同时删除多个流程配置
     *
     * @param ids 流程ID数组
     * @return 操作结果
     */
    @Operation(summary = "通过id删除大模型流程表", description = "通过id删除大模型流程表")
    @SysLog("通过id删除大模型流程表")
    @DeleteMapping
    @HasPermission("knowledge_aiFlow_del")
    public R removeById(@RequestBody Long[] ids) {
        if (Objects.isNull(ids) || ids.length == 0) {
            return R.ok();
        }
        List<Long> idList = CollUtil.toList(ids);
        return R.ok(aiFlowService.removeFlows(idList));
    }

    /**
     * 执行AI流程 根据流程配置执行AI处理任务
     *
     * @param executeDTO 流程执行参数，包含流程ID和输入参数
     * @return 流程执行结果
     */
    @Inner(value = false)
    @Operation(summary = "执行流程", description = "执行流程")
    @PostMapping("/execute")
    public R execute(@RequestBody AiFlowExecuteDTO executeDTO) {
        return aiFlowService.executeFlow(executeDTO);
    }

    /**
     * 流式执行AI流程。
     *
     * @param executeDTO 流程执行参数，包含流程ID和输入参数
     * @return 流程 SSE 事件流
     */
    @Inner(value = false)
    @Operation(summary = "流式执行流程", description = "流式执行流程")
    @PostMapping(value = "/execute/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<AiFlowEvent>> executeStream(@RequestBody AiFlowExecuteDTO executeDTO) {
        return aiFlowService.streamFlow(executeDTO)
                .map(event -> ServerSentEvent.builder(event)
                        .event(event.getType().name())
                        .build());
    }

    /**
     * 查询流程公开信息。
     *
     * @param flowId 流程ID
     * @return 流程公开信息
     */
    @Inner(value = false)
    @GetMapping("/info")
    public R info(@RequestParam(required = false) Long flowId) {
        return aiFlowService.getFlowById(flowId);
    }

    /**
     * 验证流程访问密码。
     *
     * @param aiFlowVerifyDTO 验证参数
     * @return 验证结果
     */
    @Inner(value = false)
    @PostMapping("/verify")
    public R verify(@RequestBody AiFlowVerifyDTO aiFlowVerifyDTO) {
        if (aiFlowVerifyDTO.getFlowId() == null) {
            return R.failed();
        }
        AiFlowEntity flow = aiFlowService.getById(aiFlowVerifyDTO.getFlowId());
        if (Objects.isNull(flow)) {
            return R.failed();
        }
        if (StrUtil.isBlank(flow.getPublicPassword()) || StrUtil.equals(aiFlowVerifyDTO.getToken(), flow.getPublicPassword())) {
            return R.ok(true);
        }
        return R.failed();
    }


    /**
     * 导出AI流程配置 将流程配置导出为JSON格式文件
     *
     * @param id       流程ID
     * @param response HTTP响应对象，用于文件下载
     */
    @NoEncrypt
    @Operation(summary = "导出流程", description = "导出流程")
    @GetMapping("/export/{id}")
    @HasPermission("knowledge_aiFlow_del")
    public void exportFlow(@PathVariable Long id, HttpServletResponse response) {
        aiFlowService.exportFlow(id, response);
    }

    /**
     * 复制AI流程 创建指定流程的副本，便于快速创建相似流程
     *
     * @param id 源流程ID
     * @return 新流程信息
     */
    @Operation(summary = "导出流程", description = "导出流程")
    @PostMapping("/copy/{id}")
    @HasPermission("knowledge_aiFlow_del")
    public R copyFlow(@PathVariable Long id) {
        return aiFlowService.copyFlow(id);
    }

    /**
     * 导入AI流程配置 从上传的JSON文件中导入流程配置
     *
     * @param file 包含流程配置的JSON文件
     * @return 导入结果
     */
    @NoEncrypt
    @SneakyThrows
    @PostMapping("/import")
    @HasPermission("knowledge_aiFlow_del")
    public R importFlow(@RequestPart("file") MultipartFile file) {
        String inputDsl = IoUtil.read(file.getInputStream(), Charset.defaultCharset());

        if (!JSONUtil.isJson(inputDsl)) {
            return R.failed("导入文件格式错误");
        }

        AiFlowEntity flowEntity = JSONUtil.toBean(inputDsl, AiFlowEntity.class);
        flowEntity.setPublicPassword(null);
        aiFlowService.save(flowEntity);
        return R.ok();
    }

}
