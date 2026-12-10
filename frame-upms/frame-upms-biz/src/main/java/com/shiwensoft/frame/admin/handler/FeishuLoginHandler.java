package com.shiwensoft.frame.admin.handler;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.admin.api.dto.UserDTO;
import com.shiwensoft.frame.admin.api.dto.UserInfo;
import com.shiwensoft.frame.admin.api.entity.SysSocialDetails;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.entity.SysUserSocial;
import com.shiwensoft.frame.admin.mapper.SysSocialDetailsMapper;
import com.shiwensoft.frame.admin.mapper.SysUserSocialMapper;
import com.shiwensoft.frame.admin.service.SysUserService;
import com.shiwensoft.frame.common.core.constant.enums.LoginTypeEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 企业自建飞书应用登录处理器。使用 UPMS 配置交换授权码，以应用内 open_id 查询或绑定已有系统账号；不按手机号匹配，也不自动注册用户。
 */
@Component("FEISHU")
@RequiredArgsConstructor
public class FeishuLoginHandler extends AbstractLoginHandler {

	private final SysUserService sysUserService;

	private final SysSocialDetailsMapper sysSocialDetailsMapper;

	private final SysUserSocialMapper sysUserSocialMapper;

	/**
	 * 使用配置中的应用凭证和回调地址交换授权码，再向飞书查询用户身份。
	 * @param code 飞书回调的一次性授权码，不可为空
	 * @return 飞书应用内非空的 open_id
	 * @throws IllegalArgumentException 授权码为空
	 * @throws IllegalStateException 应用配置不完整、飞书返回失败或缺少访问凭证、用户身份
	 * @throws cn.hutool.core.io.IORuntimeException 网络请求失败或超时
	 * @throws cn.hutool.json.JSONException 飞书响应无法解析为 JSON
	 */
	@Override
	public String identify(String code) {
		if (StrUtil.isBlank(code)) {
			throw new IllegalArgumentException("飞书授权码不能为空");
		}
		SysSocialDetails details = sysSocialDetailsMapper.selectOne(
				Wrappers.<SysSocialDetails>lambdaQuery().eq(SysSocialDetails::getType, LoginTypeEnum.FEISHU.getType()));
		if (details == null || StrUtil.hasBlank(details.getAppId(), details.getAppSecret(), details.getRedirectUrl())) {
			throw new IllegalStateException("请先配置企业飞书 App ID、App Secret 和回调地址");
		}

		JSONObject token = request(HttpRequest.post("https://accounts.feishu.cn/oauth/v3/token")
			.form("grant_type", "authorization_code")
			.form("client_id", details.getAppId())
			.form("client_secret", details.getAppSecret())
			.form("code", code)
			.form("redirect_uri", details.getRedirectUrl()));
		String accessToken = token.getStr("access_token");
		if (StrUtil.isBlank(accessToken)) {
			throw new IllegalStateException("飞书未返回有效访问凭证，请重新扫码");
		}
		JSONObject user = request(HttpRequest.get("https://open.feishu.cn/open-apis/authen/v1/user_info")
			.header("Authorization", "Bearer " + accessToken)).getJSONObject("data");
		String openId = user == null ? null : user.getStr("open_id");
		if (StrUtil.isBlank(openId)) {
			throw new IllegalStateException("飞书未返回用户身份，请重新扫码");
		}
		return openId;
	}

	// 统一限制请求时长并关闭响应；错误信息不包含访问凭证或完整用户信息。
	JSONObject request(HttpRequest request) {
		try (HttpResponse response = request.timeout(10000).execute()) {
			if (!response.isOk()) {
				throw new IllegalStateException("飞书授权请求失败，请检查应用配置或重新扫码");
			}
			JSONObject body = JSONUtil.parseObj(response.body());
			if (body.getInt("code", -1) != 0) {
				// 不记录完整响应，避免泄露访问凭证或用户信息。
				throw new IllegalStateException("飞书授权失败，错误码：" + body.getInt("code", -1));
			}
			return body;
		}
	}

	/**
	 * 按 FEISHU 类型和 open_id 查询已绑定账号，由用户服务组装角色与权限。
	 * @param openId 飞书应用内的用户标识，允许为空
	 * @return 已绑定的系统用户信息；标识为空或未匹配到有效用户时返回 null
	 */
	@Override
	public UserInfo info(String openId) {
		if (StrUtil.isBlank(openId)) {
			return null;
		}
		UserDTO query = new UserDTO();
		query.setFeishuOpenid(openId);
		return sysUserService.getUserInfo(query).getData();
	}

	/**
	 * 将已验证的飞书身份绑定到系统用户，沿用社交身份表的唯一约束。 同一用户已有飞书绑定时更新 identifier，否则新增；不创建系统用户。
	 * @param user 待绑定的系统用户，不可为 null，且 userId 必须有效
	 * @param identify 经 identify 验证的非空飞书 open_id
	 * @return 插入或更新影响行数大于零时为 true，否则为 false
	 * @throws IllegalArgumentException 飞书身份为空
	 * @throws org.springframework.dao.DuplicateKeyException 该飞书身份已绑定其他用户
	 */
	@Override
	public Boolean bind(SysUser user, String identify) {
		if (StrUtil.isBlank(identify)) {
			throw new IllegalArgumentException("飞书用户身份不能为空");
		}
		SysUserSocial existing = sysUserSocialMapper.selectOne(Wrappers.<SysUserSocial>lambdaQuery()
			.eq(SysUserSocial::getUserId, user.getUserId())
			.eq(SysUserSocial::getType, LoginTypeEnum.FEISHU.getType()));
		if (existing != null) {
			existing.setIdentifier(identify);
			return sysUserSocialMapper.updateById(existing) > 0;
		}
		SysUserSocial social = new SysUserSocial();
		social.setUserId(user.getUserId());
		social.setType(LoginTypeEnum.FEISHU.getType());
		social.setIdentifier(identify);
		return sysUserSocialMapper.insert(social) > 0;
	}

}
