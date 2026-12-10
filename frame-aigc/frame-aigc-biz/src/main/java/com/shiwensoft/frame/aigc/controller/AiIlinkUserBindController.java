package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.aigc.support.ilink.ILinkStatusConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * iLink 用户绑定管理。
 *
 * @author frame
 * @date 2026/06/16
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ilink/user-bind")
@Tag(description = "ilinkUserBind", name = "iLink 用户绑定")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiIlinkUserBindController {

    private final AiIlinkUserBindService aiIlinkUserBindService;

    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_aiDataset_view")
    public R getAiIlinkUserBindPage(@ParameterObject Page page, @ParameterObject AiIlinkUserBindEntity query) {
        return R.ok(aiIlinkUserBindService.page(page, Wrappers.lambdaQuery(query)
                .orderByDesc(AiIlinkUserBindEntity::getCreateTime)));
    }

    @Operation(summary = "新增绑定", description = "新增绑定")
    @SysLog("新增 iLink 用户绑定")
    @PostMapping
    @HasPermission("knowledge_aiDataset_add")
    public R save(@Valid @RequestBody AiIlinkUserBindEntity entity) {
        return R.ok(aiIlinkUserBindService.save(entity));
    }

    @Operation(summary = "修改绑定", description = "修改绑定")
    @SysLog("修改 iLink 用户绑定")
    @PutMapping
    @HasPermission("knowledge_aiDataset_edit")
    public R updateById(@Valid @RequestBody AiIlinkUserBindEntity entity) {
        return R.ok(aiIlinkUserBindService.updateById(entity));
    }

    @Operation(summary = "删除绑定", description = "删除绑定")
    @SysLog("删除 iLink 用户绑定")
    @DeleteMapping
    @HasPermission("knowledge_aiDataset_del")
    public R removeById(@RequestBody Long[] ids) {
        List<AiIlinkUserBindEntity> entities = CollUtil.toList(ids).stream().map(id -> {
            AiIlinkUserBindEntity entity = new AiIlinkUserBindEntity();
            entity.setId(id);
            entity.setEnabled(YesNoEnum.NO.getCode());
            entity.setBindStatus(ILinkStatusConstants.BIND_DISABLED);
            return entity;
        }).toList();
        return R.ok(aiIlinkUserBindService.updateBatchById(entities));
    }

}
