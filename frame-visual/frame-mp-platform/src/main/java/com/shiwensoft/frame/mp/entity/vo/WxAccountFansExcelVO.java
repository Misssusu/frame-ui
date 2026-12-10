package com.shiwensoft.frame.mp.entity.vo;

import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.annotation.write.style.ColumnWidth;

/**
 * 公众号粉丝 Excel 行，由导出接口从实体转换；状态和日期为展示文本，OpenID 为脱敏副本。 该对象仅用于文件输出，不接受写入请求，不参与粉丝身份识别。
 */
@Data
@ColumnWidth(24)
public class WxAccountFansExcelVO {

	/** 用户标识，固定六位掩码，仅保留末三位；null 时单元格为空。 */
	@ExcelProperty("OpenID")
	private String openid;

	/** 关注状态展示文本：已关注或未关注。 */
	@ExcelProperty("关注状态")
	private String subscribeStatus;

	/** 关注时间，格式 yyyy-MM-dd HH:mm:ss；未记录时为空。 */
	@ExcelProperty("关注时间")
	private String subscribeTime;

	/** 粉丝昵称，可为空。 */
	@ExcelProperty("昵称")
	private String nickname;

	/** 微信返回的语言代码，可为空。 */
	@ExcelProperty("语言")
	private String language;

	/** 黑名单状态展示文本：是或否。 */
	@ExcelProperty("黑名单")
	private String isBlack;

	/** 标签 ID 的逗号分隔文本，无标签时为空。 */
	@ExcelProperty("标签ID")
	private String tagIds;

	/** 粉丝备注，可为空。 */
	@ExcelProperty("备注")
	private String remark;

	/** 粉丝所属公众号名称，可为空。 */
	@ExcelProperty("公众号名称")
	private String wxAccountName;

}
