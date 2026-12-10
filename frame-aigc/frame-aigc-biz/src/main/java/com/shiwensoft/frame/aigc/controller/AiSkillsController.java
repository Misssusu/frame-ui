package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.exception.SkillRiskException;
import com.shiwensoft.frame.aigc.vo.AiSkillsDesktopInstallVO;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.annotation.Inner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;

/**
 * AI Skills 技能配置管理控制器
 * <p>
 * 提供技能的完整生命周期管理接口，包括：
 * <ul>
 *   <li>技能包上传与解析：支持 ZIP 格式的 Claude Code Skills 包</li>
 *   <li>技能配置的增删改查：分页查询、详情查看、配置修改、批量删除</li>
 *   <li>技能支持文件管理：查询技能关联的附属文件列表</li>
 * </ul>
 *
 * @author frame
 * @date 2026-02-09
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiSkills")
@Tag(description = "aiSkills", name = "AI Skills配置管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiSkillsController {

    private final AiSkillsService aiSkillsService;

    /**
     * 分页查询技能列表
     * @param page 分页参数（页码、每页数量）
     * @param aiSkills 查询条件（支持按名称模糊查询、启用状态筛选）
     * @return 分页结果，按创建时间倒序排列
     */
    @Operation(summary = "分页查询")
    @GetMapping("/page")
    @HasPermission("knowledge_aiSkills_view")
    public R getAiSkillsPage(Page page, AiSkillsEntity aiSkills) {
        var queryWrapper = Wrappers.<AiSkillsEntity>lambdaQuery()
                .like(Objects.nonNull(aiSkills.getName()), AiSkillsEntity::getName, aiSkills.getName())
                .eq(Objects.nonNull(aiSkills.getSkillEnabled()), AiSkillsEntity::getSkillEnabled, aiSkills.getSkillEnabled())
                .orderByDesc(AiSkillsEntity::getCreateTime);
        return R.ok(aiSkillsService.page(page, queryWrapper));
    }

    /**
     * 根据条件查询技能详情
     *
     * @param query 查询条件，支持按 skillId、name 等字段查询
     * @return 技能配置详情
     */
    @Operation(summary = "获取详细信息")
    @GetMapping("/details")
    @HasPermission("knowledge_aiSkills_view")
    public R getDetails(@ParameterObject AiSkillsEntity query) {
        return R.ok(aiSkillsService.getOne(Wrappers.query(query), false));
    }

    /**
     * 获取技能关联的支持文件列表
     * @param skillId 技能主键ID
     * @return 支持文件列表（包含文件路径、名称、类型、内容等）
     */
    @Operation(summary = "获取技能支持文件列表")
    @GetMapping("/{skillId}/files")
    @HasPermission("knowledge_aiSkills_view")
    public R getSkillFiles(@PathVariable Long skillId) {
        return R.ok(aiSkillsService.getSkillFiles(skillId));
    }

    /**
     * 上传并解析 Skill ZIP 包
     * <p>
     * 解压 ZIP 文件，解析 SKILL.md 提取元信息，将技能配置和支持文件持久化到数据库
     * @param file ZIP 格式的技能包（需包含 SKILL.md 文件，大小限制 10MB）
     * @return 解析后的技能实体；命中风控时返回 R.failed，data 为 SkillRiskDTO
     */
    @Operation(summary = "上传 Skill ZIP 包")
    @SysLog("上传 Skill ZIP 包")
    @PostMapping("/upload")
    @HasPermission("knowledge_aiSkills_add")
    public R uploadSkill(@RequestParam("file") MultipartFile file) {
        try {
            return R.ok(aiSkillsService.uploadAndParseSkill(file));
        }
        catch (SkillRiskException ex) {
            return R.failed(ex.getRisk(), ex.getMessage());
        }
    }

    /**
     * 手工新增技能配置
     *
     * @param aiSkills 技能实体
     * @return 新增结果；命中风控时返回 R.failed，data 为 SkillRiskDTO
     */
    @Operation(summary = "新增技能配置")
    @SysLog("新增AI Skills配置")
    @PostMapping
    @HasPermission("knowledge_aiSkills_add")
    public R save(@RequestBody AiSkillsEntity aiSkills) {
        try {
            return R.ok(aiSkillsService.saveSkill(aiSkills));
        }
        catch (SkillRiskException ex) {
            return R.failed(ex.getRisk(), ex.getMessage());
        }
    }

    /**
     * 修改技能配置
     * @param aiSkills 技能实体（需包含 skillId）
     * @return 更新结果；命中风控时返回 R.failed，data 为 SkillRiskDTO
     */
    @Operation(summary = "修改技能配置")
    @SysLog("修改AI Skills配置")
    @PutMapping
    @HasPermission("knowledge_aiSkills_edit")
    public R updateById(@RequestBody AiSkillsEntity aiSkills) {
        try {
            return R.ok(aiSkillsService.updateSkill(aiSkills));
        }
        catch (SkillRiskException ex) {
            return R.failed(ex.getRisk(), ex.getMessage());
        }
    }

    /**
     * 批量删除技能（同时删除关联的支持文件）
     * @param ids 技能ID列表
     * @return 删除结果
     */
    @Operation(summary = "删除技能（含支持文件）")
    @SysLog("删除AI Skills配置")
    @DeleteMapping
    @HasPermission("knowledge_aiSkills_del")
    public R removeByIds(@RequestBody List<Long> ids) {
        return R.ok(aiSkillsService.removeSkillsWithFiles(ids));
    }

    /**
     * 查询所有启用状态的技能列表
     * <p>
     * 内部服务调用接口，无需登录认证
     * @return 启用状态的技能列表
     */
    @Operation(summary = "查询启用的技能列表")
    @GetMapping("/list")
    @Inner(value = false)
    public R listEnabled() {
        var queryWrapper = Wrappers.<AiSkillsEntity>lambdaQuery()
                .eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode());
        return R.ok(aiSkillsService.list(queryWrapper));
    }

    /**
     * 查询 PigWork 桌面端可安装的当前 Skill 列表。
     * @return 当前租户启用的 Skill 列表
     */
    @Operation(summary = "查询 PigWork 可安装的 Skill 列表")
    @GetMapping("/desktop/list")
    @HasPermission("knowledge_aiSkills_view")
    public R<List<AiSkillsEntity>> listForDesktop() {
        var queryWrapper = Wrappers.<AiSkillsEntity>lambdaQuery()
                .eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode());
        return R.ok(aiSkillsService.list(queryWrapper));
    }

    /**
     * 查询 PigWork 安装一个 Skill 所需的当前内容。
     * @param skillId Skill 主键
     * @return 当前 Skill 配置及支持文件
     */
    @Operation(summary = "查询 PigWork Skill 安装内容")
    @GetMapping("/desktop/{skillId}")
    @HasPermission("knowledge_aiSkills_view")
    public R<AiSkillsDesktopInstallVO> getDesktopInstallContent(@PathVariable Long skillId) {
        AiSkillsEntity skill = aiSkillsService.getOne(Wrappers.<AiSkillsEntity>lambdaQuery()
                .eq(AiSkillsEntity::getSkillId, skillId)
                .eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode()));
        if (Objects.isNull(skill)) {
            return R.failed("Skill 不存在或未启用");
        }
        return R.ok(AiSkillsDesktopInstallVO.builder()
                .skill(skill)
                .files(aiSkillsService.getSkillFiles(skillId))
                .build());
    }

}
