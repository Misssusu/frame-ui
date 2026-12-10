package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PigWork 桌面版本：一条记录对应一个版本的一个平台，全租户共用（不加 @TenantTable）。
 * <p>
 * 删除为物理删除，避免逻辑删除后唯一键挡住同一版本重新上传。
 * </p>
 */
@Data
@TableName("ai_work_release")
@Schema(description = "PigWork 桌面版本")
public class AiWorkReleaseEntity {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "主键")
	private Long id;

	@Schema(description = "版本号")
	private String version;

	@Schema(description = "平台：windows / mac / linux")
	private String platform;

	@Schema(description = "1 增量（zip 更新包） 2 全量（安装包）")
	private String packageType;

	@Schema(description = "electron-updater 更新清单 yml")
	private String updateInfo;

	@Schema(description = "文件数")
	private Integer fileCount;

	@Schema(description = "文件总大小，字节")
	private Long totalSize;

	@Schema(description = "版本说明")
	private String releaseNotes;

	@Schema(description = "0 草稿 1 已发布 2 已撤回")
	private String status;

	@Schema(description = "发布时间")
	private LocalDateTime publishTime;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新人")
	private String updateBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "更新时间")
	private LocalDateTime updateTime;

}
