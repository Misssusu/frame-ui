package com.shiwensoft.frame.aigc.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import cn.hutool.core.util.StrUtil;
import java.net.URI;
import java.util.Objects;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 全租户共用的 PigWork 应用内品牌，不涉及安装包和系统图标。 */
@Data
public class AiWorkBrandConfigDTO {

	/** 产品名称，必填，最多 50 个 UTF-16 单元。 */
	@NotBlank
	@Size(max = 50)
	private String appName = "PigWork";

	/** 浅色 Logo 地址，留空使用本地 Logo。 */
	@Size(max = 1024)
	private String logoLight = StrUtil.EMPTY;

	/** 深色 Logo 地址，留空使用本地 Logo。 */
	@Size(max = 1024)
	private String logoDark = StrUtil.EMPTY;

	/** 登录页介绍，留空不展示。 */
	@Size(max = 200)
	private String loginDescription = StrUtil.EMPTY;

	/** 页脚版权，留空不展示。 */
	@Size(max = 100)
	private String copyright = StrUtil.EMPTY;

	/** 用户协议 HTTP(S) 地址，留空不展示。 */
	@Size(max = 1024)
	private String termsUrl = StrUtil.EMPTY;

	/** 隐私政策 HTTP(S) 地址，留空不展示。 */
	@Size(max = 1024)
	private String privacyUrl = StrUtil.EMPTY;

	/**
	 * 校验可选地址；Logo 允许站内绝对路径，协议链接仅允许无账号密码的 HTTP(S) 地址。
	 * @return 所有地址为空或符合约束时返回 true
	 */
	@com.fasterxml.jackson.annotation.JsonIgnore
	@AssertTrue(message = "Logo 必须使用 HTTP(S) 或站内路径，协议链接必须使用完整 HTTP(S) 地址")
	public boolean isUrlsValid() {
		return validUrl(logoLight, true) && validUrl(logoDark, true) && validUrl(termsUrl, false)
				&& validUrl(privacyUrl, false);
	}

	private static boolean validUrl(String value, boolean relative) {
		if (StrUtil.isEmpty(value))
			return true;
		try {
			URI uri = URI.create(value);
			if (relative && value.startsWith(StrUtil.SLASH) && !value.startsWith("//")) {
				return Objects.isNull(uri.getRawAuthority()) && Objects.isNull(uri.getScheme());
			}
			return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
					&& StrUtil.isNotBlank(uri.getHost()) && Objects.isNull(uri.getRawUserInfo())
					&& uri.getPort() <= 65535;
		}
		catch (IllegalArgumentException exception) {
			return false;
		}
	}

}
