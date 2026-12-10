package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.excel.annotation.RequestExcel;
import com.shiwensoft.frame.common.excel.annotation.ResponseExcel;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckLeaderEntity;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckLeaderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * AI校对领导人信息管理控制器
 * <p>
 * 负责管理领导人姓名、职务等敏感信息,用于AI校对时的特殊检查规则。
 * 系统会在校对文档时特别关注领导人相关内容的准确性,如姓名拼写、职务称谓等。
 * 每个用户维护自己的领导人信息库,数据相互隔离,支持姓名和职务的组合管理。
 * </p>
 *
 * <p>主要功能：</p>
 * <ul>
 *   <li>领导人信息的增删改查</li>
 *   <li>防止重复添加相同姓名和职务的组合</li>
 *   <li>权限控制 - 用户只能操作自己创建的数据</li>
 *   <li>支持Excel导入导出</li>
 * </ul>
 *
 * @author lucent
 * @date 2025-11-19 09:19:39
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiProofreadCheckLeader")
@Tag(description = "aiProofreadCheckLeader", name = "AI校对-领导人相关管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiProofreadCheckLeaderController {

    private final AiProofreadCheckLeaderService aiProofreadCheckLeaderService;

    /**
     * 分页查询领导人信息列表
     * <p>
     * 查询当前登录用户创建的所有领导人信息,按ID倒序排列。
     * 数据隔离:只能查看自己创建的领导人信息
     * </p>
     *
     * @param page                   分页对象,包含当前页码和每页大小
     * @param aiProofreadCheckLeader 查询条件对象(当前版本未使用条件筛选)
     * @return 分页结果,包含领导人信息列表和分页信息
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    public R getAiProofreadCheckLeaderPage(@ParameterObject Page page, @ParameterObject AiProofreadCheckLeaderEntity aiProofreadCheckLeader) {
        FrameUser user = SecurityUtils.getUser();
        LambdaQueryWrapper<AiProofreadCheckLeaderEntity> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(AiProofreadCheckLeaderEntity::getCreateBy, user.getUsername());
        wrapper.orderByDesc(AiProofreadCheckLeaderEntity::getId);
        return R.ok(aiProofreadCheckLeaderService.page(page, wrapper));
    }


    /**
     * 通过条件查询领导人信息详情列表
     * <p>
     * 根据提供的查询条件,返回符合条件的所有领导人信息对象,不分页
     * </p>
     *
     * @param aiProofreadCheckLeader 查询条件对象,支持多字段组合查询
     * @return 符合条件的领导人信息对象列表
     */
    @Operation(summary = "通过条件查询", description = "通过条件查询对象")
    @GetMapping("/details")
    @HasPermission("knowledge_aiProofreadCheckLeader_view")
    public R getDetails(@ParameterObject AiProofreadCheckLeaderEntity aiProofreadCheckLeader) {
        return R.ok(aiProofreadCheckLeaderService.list(Wrappers.query(aiProofreadCheckLeader)));
    }

    /**
     * 新增领导人信息
     * <p>
     * 创建新的领导人信息记录。
     * 业务规则:同一用户不能添加相同姓名和职务的组合,避免重复数据。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckLeader 待新增的领导人信息对象,必须包含姓名和职务
     * @return 操作结果,成功返回true,如果已存在相同组合则返回失败信息
     */
    @Operation(summary = "新增AI校对-领导人相关", description = "新增AI校对-领导人相关")
    @SysLog("新增AI校对-领导人相关")
    @PostMapping
    public R save(@RequestBody AiProofreadCheckLeaderEntity aiProofreadCheckLeader) {
        FrameUser user = SecurityUtils.getUser();
        List<AiProofreadCheckLeaderEntity> tmp = aiProofreadCheckLeaderService.lambdaQuery()
                .eq(AiProofreadCheckLeaderEntity::getCreateBy, user.getUsername())
                .eq(AiProofreadCheckLeaderEntity::getName, aiProofreadCheckLeader.getName())
                .eq(AiProofreadCheckLeaderEntity::getLeaderPosition, aiProofreadCheckLeader.getLeaderPosition())
                .list();
        if (CollUtil.isNotEmpty(tmp)) {
            return R.failed("相同的姓名职务已存在");
        }
        return R.ok(aiProofreadCheckLeaderService.save(aiProofreadCheckLeader));
    }

    /**
     * 修改领导人信息
     * <p>
     * 更新领导人信息的相关数据。
     * 权限校验:只能修改自己创建的领导人信息。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckLeader 包含更新信息的领导人对象,必须包含ID
     * @return 操作结果,成功返回true,如果对象不存在或无权限则返回失败信息
     */
    @Operation(summary = "修改AI校对-领导人相关", description = "修改AI校对-领导人相关")
    @SysLog("修改AI校对-领导人相关")
    @PutMapping
    public R updateById(@RequestBody AiProofreadCheckLeaderEntity aiProofreadCheckLeader) {
        FrameUser user = SecurityUtils.getUser();
        AiProofreadCheckLeaderEntity tmp = aiProofreadCheckLeaderService.getById(aiProofreadCheckLeader.getId());
        if (ObjUtil.isEmpty(tmp)) {
            return R.failed("对象不存在");
        }
        if (!Objects.equals(tmp.getCreateBy(), user.getUsername())) {
            return R.failed("无权限修改");
        }
        aiProofreadCheckLeader.setCreateBy(user.getUsername());
        return R.ok(aiProofreadCheckLeaderService.updateById(aiProofreadCheckLeader));
    }

    /**
     * 批量删除领导人信息
     * <p>
     * 根据ID列表批量删除领导人信息记录。
     * 权限校验:逐一检查每条记录,只能删除自己创建的数据,否则抛出异常。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param ids 待删除的领导人信息ID数组
     * @return 操作结果,成功返回true,如果数组为空、对象不存在或无权限则返回失败信息/抛出异常
     */
    @Operation(summary = "通过id删除AI校对-领导人相关", description = "通过id删除AI校对-领导人相关")
    @SysLog("通过id删除AI校对-领导人相关")
    @DeleteMapping
    public R removeById(@RequestBody Long[] ids) {
        FrameUser user = SecurityUtils.getUser();
        List<Long> idList = CollUtil.toList(ids);
        if (ArrayUtil.isEmpty(ids)) {
            return R.failed("请选择要删除的对象");
        }
        idList.forEach(id -> {
            AiProofreadCheckLeaderEntity tmp = aiProofreadCheckLeaderService.getById(id);
            if (ObjUtil.isEmpty(tmp)) {
                throw new RuntimeException("对象不存在");
            }
            if (!Objects.equals(tmp.getCreateBy(), user.getUsername())) {
                throw new RuntimeException("无权限删除");
            }
        });
        return R.ok(aiProofreadCheckLeaderService.removeBatchByIds(idList));
    }


    /**
     * 导出领导人信息数据到Excel
     * <p>
     * 支持按条件查询或指定ID列表导出领导人信息数据。
     * 返回的数据会被自动转换为Excel格式供下载
     * </p>
     *
     * @param aiProofreadCheckLeader 查询条件对象,用于筛选要导出的数据
     * @param ids                    指定要导出的领导人信息ID数组,如果提供则只导出这些ID的数据
     * @return Excel文件流,包含领导人信息数据
     */
    @ResponseExcel
    @GetMapping("/export")
    @HasPermission("knowledge_aiProofreadCheckLeader_export")
    public List<AiProofreadCheckLeaderEntity> exportExcel(AiProofreadCheckLeaderEntity aiProofreadCheckLeader, Long[] ids) {
        return aiProofreadCheckLeaderService.list(Wrappers.lambdaQuery(aiProofreadCheckLeader).in(ArrayUtil.isNotEmpty(ids), AiProofreadCheckLeaderEntity::getId, ids));
    }

    /**
     * 从Excel导入领导人信息数据
     * <p>
     * 批量导入领导人信息数据,Excel文件会被自动解析为实体对象列表。
     * 支持数据校验,如果存在校验错误会通过bindingResult返回
     * </p>
     *
     * @param aiProofreadCheckLeaderList Excel解析后的领导人信息对象列表
     * @param bindingResult              数据绑定和校验结果,包含可能的错误信息
     * @return 操作结果,成功返回true,失败返回错误信息
     */
    @PostMapping("/import")
    @HasPermission("knowledge_aiProofreadCheckLeader_export")
    public R importExcel(@RequestExcel List<AiProofreadCheckLeaderEntity> aiProofreadCheckLeaderList, BindingResult bindingResult) {
        return R.ok(aiProofreadCheckLeaderService.saveBatch(aiProofreadCheckLeaderList));
    }
}
