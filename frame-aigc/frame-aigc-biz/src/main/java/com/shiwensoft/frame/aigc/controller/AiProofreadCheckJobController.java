package com.shiwensoft.frame.aigc.controller;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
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
import com.shiwensoft.frame.aigc.dto.AiProofreadJobStatusResponse;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobEntity;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobResultEntity;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckJobResultService;
import com.shiwensoft.frame.aigc.service.AiProofreadCheckJobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * AI校对任务管理控制器
 * <p>
 * 负责AI文档校对任务的全生命周期管理,包括任务创建、执行、状态查询、结果获取等核心功能。
 * 支持异步执行校对任务,实时查询任务状态和进度,以及获取详细的校对结果。
 * 每个任务由用户创建,只能查看和操作自己创建的任务,保证数据隔离性。
 * </p>
 *
 * <p>核心功能：</p>
 * <ul>
 *   <li>查询文档审校轮次 - 轮次创建统一由文档工作区接口负责</li>
 *   <li>查询任务状态 - 实时获取任务执行进度</li>
 *   <li>获取校对结果 - 查看详细的校对问题和建议</li>
 *   <li>任务管理 - 支持任务的增删改查、导入导出</li>
 * </ul>
 *
 * @author lucent
 * @date 2025-11-17 11:15:52
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/aiProofreadCheckJob")
@Tag(description = "aiProofreadCheckJob", name = "AI校对任务管理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class AiProofreadCheckJobController {

    private final AiProofreadCheckJobService aiProofreadCheckJobService;
    private final AiProofreadCheckJobResultService aiProofreadCheckJobResultService;

    /**
     * 分页查询校对任务列表
     * <p>
     * 查询当前登录用户创建的所有校对任务,支持按文件名、状态等条件筛选。
     * 结果按创建时间倒序排列,最新任务显示在前
     * </p>
     *
     * @param page                分页对象,包含当前页码和每页大小
     * @param aiProofreadCheckJob 查询条件,支持文件名模糊查询和状态精确查询
     * @return 分页结果,包含任务列表和分页信息
     */
    @Operation(summary = "分页查询", description = "分页查询")
    @GetMapping("/page")
    public R getAiProofreadCheckJobPage(@ParameterObject Page page, @ParameterObject AiProofreadCheckJobEntity aiProofreadCheckJob) {
        FrameUser user = SecurityUtils.getUser();
		if (user == null) {
			return R.failed("用户未登录");
		}
        LambdaQueryWrapper<AiProofreadCheckJobEntity> wrapper = Wrappers.lambdaQuery();
		wrapper.eq(AiProofreadCheckJobEntity::getCreateBy, user.getUsername());
        if (aiProofreadCheckJob != null) {
            wrapper.like(StrUtil.isNotBlank(aiProofreadCheckJob.getFileName()), AiProofreadCheckJobEntity::getFileName, aiProofreadCheckJob.getFileName());
            wrapper.eq(StrUtil.isNotBlank(aiProofreadCheckJob.getJobStatus()), AiProofreadCheckJobEntity::getJobStatus, aiProofreadCheckJob.getJobStatus());
        }
        wrapper.orderByDesc(AiProofreadCheckJobEntity::getCreateTime);
        return R.ok(aiProofreadCheckJobService.page(page, wrapper));
    }


    /**
     * 通过条件查询校对任务详情列表
     * <p>
     * 根据提供的查询条件,返回符合条件的所有校对任务对象,不分页
     * </p>
     *
     * @param aiProofreadCheckJob 查询条件对象,支持多字段组合查询
     * @return 符合条件的校对任务对象列表
     */
    @Operation(summary = "通过条件查询", description = "通过条件查询对象")
    @GetMapping("/details")
    @HasPermission("knowledge_proofreadJob_view")
    public R getDetails(@ParameterObject AiProofreadCheckJobEntity aiProofreadCheckJob) {
		FrameUser user = SecurityUtils.getUser();
		if (user == null) {
			return R.failed("用户未登录");
		}
		LambdaQueryWrapper<AiProofreadCheckJobEntity> wrapper = Wrappers.lambdaQuery(aiProofreadCheckJob);
		wrapper.eq(AiProofreadCheckJobEntity::getCreateBy, user.getUsername());
		return R.ok(aiProofreadCheckJobService.list(wrapper));
    }

    /**
     * 查询任务的所有校对结果
     * <p>
     * 获取指定任务的所有校对结果列表,包括检测到的所有问题和建议。
     * 结果按创建时间升序排列,展示问题发现的先后顺序
     * </p>
     *
     * @param jobId 校对任务ID
     * @return 该任务的所有结果列表
     */
    @Operation(summary = "查询任务结果", description = "根据任务ID查询校对结果")
    @GetMapping("/{jobId}/results")
    public R<List<AiProofreadCheckJobResultEntity>> getJobResults(@PathVariable Long jobId) {
		if (aiProofreadCheckJobService.getOwnedJob(jobId) == null) {
			return R.failed("任务不存在");
		}
		List<AiProofreadCheckJobResultEntity> resultList = aiProofreadCheckJobResultService.lambdaQuery()
				.eq(AiProofreadCheckJobResultEntity::getJobId, jobId)
				.orderByAsc(AiProofreadCheckJobResultEntity::getBlockOrder)
				.orderByAsc(AiProofreadCheckJobResultEntity::getStartOffset)
				.orderByAsc(AiProofreadCheckJobResultEntity::getCreateTime)
				.list();
        return R.ok(resultList);
    }

    /**
     * 查询任务执行状态
     * <p>
     * 获取任务的当前执行状态,包括状态码、完成时间、错误信息、执行进度等。
     * 适用于轮询获取任务执行进度,支持前端实时展示任务状态
     * </p>
     *
     * @param jobId 校对任务ID
     * @return 任务状态响应对象,包含状态、进度、错误信息等
     */
    @Operation(summary = "查询任务状态", description = "根据任务ID获取当前状态")
    @GetMapping("/{jobId}/status")
    public R<AiProofreadJobStatusResponse> getJobStatus(@PathVariable Long jobId) {
		AiProofreadCheckJobEntity jobEntity = aiProofreadCheckJobService.getOwnedJob(jobId);
        if (jobEntity == null) {
            return R.failed("任务不存在");
        }
        AiProofreadJobStatusResponse response = new AiProofreadJobStatusResponse(jobEntity.getId(), jobEntity.getJobStatus(), jobEntity.getFinishTime(), jobEntity.getError(), jobEntity.getProcessInfo());
        return R.ok(response);
    }

    /**
     * 查询任务详细信息(包含HTML格式的文件内容)
     * <p>
     * 获取任务的完整信息,其中文件内容字段已转换为HTML格式,方便前端直接展示。
     * 包含任务基本信息、文件信息、执行状态等完整数据
     * </p>
     *
     * @param jobId 校对任务ID
     * @return 任务详情对象,文件内容字段为HTML格式
     */
    @Operation(summary = "查询任务详情", description = "返回任务实体，文件内容字段为HTML")
    @GetMapping("/{jobId}")
    public R<AiProofreadCheckJobEntity> getJobDetail(@PathVariable Long jobId) {
        AiProofreadCheckJobEntity jobEntity = aiProofreadCheckJobService.getJobDetailWithHtml(jobId);
        if (jobEntity == null) {
            return R.failed("任务不存在");
        }
        return R.ok(jobEntity);
    }

    /**
     * 新增校对任务记录
     * <p>
     * 直接创建任务记录,不执行实际校对。
     * 通常用于系统内部或批量导入场景，文档审校统一使用文档工作区 rounds 接口。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckJob 待新增的校对任务对象
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "新增AI校对任务", description = "新增AI校对任务")
    @SysLog("新增AI校对任务")
    @PostMapping
    @HasPermission("knowledge_proofreadJob_add")
    public R save(@RequestBody AiProofreadCheckJobEntity aiProofreadCheckJob) {
		if (aiProofreadCheckJob != null && aiProofreadCheckJob.getDocumentId() != null) {
			return R.failed("文档审校轮次只能通过工作区创建");
		}
        return R.ok(aiProofreadCheckJobService.save(aiProofreadCheckJob));
    }

    /**
     * 修改校对任务信息
     * <p>
     * 更新任务的相关信息,如备注、标签等。
     * 注意:不应修改任务的核心执行数据(如状态、结果等),这些由系统自动维护。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param aiProofreadCheckJob 包含更新信息的任务对象,必须包含ID
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "修改AI校对任务", description = "修改AI校对任务")
    @SysLog("修改AI校对任务")
    @PutMapping
    @HasPermission("knowledge_proofreadJob_edit")
    public R updateById(@RequestBody AiProofreadCheckJobEntity aiProofreadCheckJob) {
		AiProofreadCheckJobEntity ownedJob = aiProofreadCheckJob == null ? null
				: aiProofreadCheckJobService.getOwnedJob(aiProofreadCheckJob.getId());
		if (ownedJob == null) {
			return R.failed("任务不存在");
		}
		if (ownedJob.getDocumentId() != null) {
			return R.failed("文档审校轮次不支持直接修改");
		}
		if (aiProofreadCheckJob.getDocumentId() != null) {
			return R.failed("普通审校任务不能关联文档工作区");
		}
        return R.ok(aiProofreadCheckJobService.updateById(aiProofreadCheckJob));
    }

    /**
     * 批量删除校对任务
     * <p>
     * 根据ID列表批量删除校对任务记录。
     * 注意:删除任务时会级联删除关联的校对结果数据。
     * 操作会被记录到系统日志中
     * </p>
     *
     * @param ids 待删除的任务ID数组
     * @return 操作结果,成功返回true
     */
    @Operation(summary = "通过id删除AI校对任务", description = "通过id删除AI校对任务")
    @SysLog("通过id删除AI校对任务")
    @DeleteMapping
    @HasPermission("knowledge_proofreadJob_del")
    public R removeById(@RequestBody Long[] ids) {
		if (ArrayUtil.isEmpty(ids)) {
			return R.ok(true);
		}
		for (Long id : ids) {
			AiProofreadCheckJobEntity ownedJob = aiProofreadCheckJobService.getOwnedJob(id);
			if (ownedJob == null) {
				return R.failed("任务不存在或无权操作");
			}
			if (ownedJob.getDocumentId() != null) {
				return R.failed("文档审校轮次不支持直接删除");
			}
		}
        return R.ok(aiProofreadCheckJobService.removeBatchByIds(CollUtil.toList(ids)));
    }


    /**
     * 导出校对任务数据到Excel
     * <p>
     * 支持按条件查询或指定ID列表导出任务数据。
     * 返回的数据会被自动转换为Excel格式供下载
     * </p>
     *
     * @param aiProofreadCheckJob 查询条件对象,用于筛选要导出的数据
     * @param ids                 指定要导出的任务ID数组,如果提供则只导出这些ID的数据
     * @return Excel文件流,包含任务数据
     */
    @ResponseExcel
    @GetMapping("/export")
    @HasPermission("knowledge_proofreadJob_export")
    public List<AiProofreadCheckJobEntity> exportExcel(AiProofreadCheckJobEntity aiProofreadCheckJob, Long[] ids) {
		FrameUser user = SecurityUtils.getUser();
		if (user == null) {
			return List.of();
		}
		return aiProofreadCheckJobService.list(Wrappers.lambdaQuery(aiProofreadCheckJob)
				.eq(AiProofreadCheckJobEntity::getCreateBy, user.getUsername())
				.in(ArrayUtil.isNotEmpty(ids), AiProofreadCheckJobEntity::getId, ids));
    }

    /**
     * 从Excel导入校对任务数据
     * <p>
     * 批量导入任务数据,Excel文件会被自动解析为实体对象列表。
     * 支持数据校验,如果存在校验错误会通过bindingResult返回
     * </p>
     *
     * @param aiProofreadCheckJobList Excel解析后的任务对象列表
     * @param bindingResult           数据绑定和校验结果,包含可能的错误信息
     * @return 操作结果,成功返回true,失败返回错误信息
     */
    @PostMapping("/import")
    @HasPermission("knowledge_proofreadJob_export")
    public R importExcel(@RequestExcel List<AiProofreadCheckJobEntity> aiProofreadCheckJobList, BindingResult bindingResult) {
		if (CollUtil.isNotEmpty(aiProofreadCheckJobList)
				&& aiProofreadCheckJobList.stream().anyMatch(job -> job != null && job.getDocumentId() != null)) {
			return R.failed("文档审校轮次不能通过 Excel 导入");
		}
        return R.ok(aiProofreadCheckJobService.saveBatch(aiProofreadCheckJobList));
    }
}
