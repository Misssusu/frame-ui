package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.constant.AiModelProviderConstants;
import com.shiwensoft.frame.common.core.util.TenantTable;
import com.shiwensoft.frame.common.sensitive.annotation.Sensitive;
import com.shiwensoft.frame.common.sensitive.core.SensitiveTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.fesod.sheet.annotation.ExcelIgnore;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * AI 模型厂商配置
 *
 * @author frame
 * @date 2026-06-12
 */
@Data
@TenantTable
@TableName("ai_model_provider")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 模型厂商配置")
public class AiModelProviderEntity extends Model<AiModelProviderEntity> {

	/**
	 * 按厂商编码判断是否为可删除的自定义厂商，内置编码比较忽略大小写。
	 * 此判断不检查模型引用，实际删除前由服务层校验。
	 * @return 编码非 null 且不属于内置厂商时返回 true，否则返回 false
	 */
	@Schema(description = "是否允许删除，内置厂商不可删除", accessMode = Schema.AccessMode.READ_ONLY)
	public boolean isDeletable() {
		return provider != null && !AiModelProviderConstants.BUILT_IN_PROVIDERS.contains(provider.toLowerCase(Locale.ROOT));
	}

	/**
	 * 主键ID
	 */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "主键ID")
	private Long id;

	/**
	 * 厂商编码
	 */
	@Schema(description = "厂商编码")
	private String provider;

	/**
	 * 厂商名称
	 */
	@Schema(description = "厂商名称")
	private String name;

	/**
	 * Logo映射Key
	 */
	@Schema(description = "Logo映射Key")
	private String logoKey;

	/**
	 * apiKey
	 */
	@ExcelIgnore
	@Sensitive(type = SensitiveTypeEnum.KEY)
	@Schema(description = "apiKey")
	private String apiKey;

	/**
	 * baseUrl
	 */
	@Schema(description = "baseUrl")
	private String baseUrl;

	/**
	 * 厂商排序，越小越靠前
	 */
	@Schema(description = "厂商排序，越小越靠前")
	private Integer providerSort;

	/**
	 * 厂商支持能力
	 */
	@Schema(description = "厂商支持能力")
	private String[] providerCapabilities;

	/**
	 * ext 数据
	 */
	@Schema(description = "扩展数据")
	private String extData;

	/**
	 * 创建人
	 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	/**
	 * 创建时间
	 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/**
	 * 修改人
	 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	/**
	 * 修改时间
	 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

	/**
	 * 删除标记
	 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记")
	private String delFlag;

}
