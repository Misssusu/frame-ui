/*
 *    Copyright (c) 2018-2025, frame All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 * Neither the name of the pig4cloud.com developer nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 * Author: frame
 */

package com.shiwensoft.frame.admin.handler;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import com.shiwensoft.frame.common.core.util.R;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author frame
 * @date 2023-10-14
 * <p>
 * 钉钉登录
 */
@Slf4j
@Component("DINGTALK")
@AllArgsConstructor
public class DingTalkLoginHandler extends AbstractLoginHandler {

    private final SysUserService sysUserService;

    private final SysSocialDetailsMapper sysSocialDetailsMapper;

    private final SysUserSocialMapper sysUserSocialMapper;

    /**
     * QQ登录传入code
     * <p>
     * 通过code 调用qq 获取唯一标识
     *
     * @param code
     * @return
     */
    @Override
    public String identify(String code) {
        SysSocialDetails condition = new SysSocialDetails();
        condition.setType(LoginTypeEnum.DINGTALK.getType());
        SysSocialDetails socialDetails = sysSocialDetailsMapper.selectOne(new QueryWrapper<>(condition));

        String getAccessTokenUrl = "https://api.dingtalk.com/v1.0/oauth2/userAccessToken";
        String accessTokenResult = HttpUtil.post(getAccessTokenUrl,
                JSONUtil.createObj()
                        .set("clientId", socialDetails.getAppId())
                        .set("clientSecret", socialDetails.getAppSecret())
                        .set("grantType", "authorization_code")
                        .set("code", code)
                        .toString());
        log.debug("获取钉钉Token响应报文：{}", accessTokenResult);
        String accessToken = JSONUtil.parseObj(accessTokenResult).getStr("accessToken");
        String getUserIdUrl = "https://api.dingtalk.com/v1.0/contact/users/me";

        String userResult = HttpRequest.get(getUserIdUrl)
                .header("x-acs-dingtalk-access-token", accessToken)
                .execute()
                .body();
        log.debug("获取钉钉UserId响应报文:{}", userResult);
        // 企微唯一标识
        return JSONUtil.parseObj(userResult).getStr("openId");
    }

    /**
     * 根据openId获取用户信息
     *
     * @param openId 用户openId
     * @return 用户信息，不存在时返回null
     */
    @Override
    public UserInfo info(String openId) {
        if (StrUtil.isBlank(openId)) {
            log.warn("钉钉openId为空，无法获取用户信息");
            return null;
        }

        UserDTO userDTO = new UserDTO();
        userDTO.setWxDingUserid(openId);

        R<UserInfo> userInfoR = sysUserService.getUserInfo(userDTO);

        if (userInfoR.getData() == null) {
            log.info("钉钉不存在用户:{}", openId);
            return null;
        }

        return userInfoR.getData();
    }

    /**
     * 将钉钉 openId 绑定到指定用户。
     * <p>
     * 按用户 ID + 平台类型写入 {@code sys_user_social}：已存在则覆盖 {@code identifier}，
     * 不存在则插入。同一用户同一平台仅保留一条绑定。
     * </p>
     *
     * @param user     待绑定用户，不可为 null，且 {@code userId} 必须有效
     * @param identify 钉钉 openId，渠道返回的唯一凭据
     * @return 写入成功返回 {@code true}，插入或更新影响行数小于 1 时返回 {@code false}
     * @throws org.springframework.dao.DuplicateKeyException 当 {@code identify} 已被其他用户占用时
     */
    @Override
    public Boolean bind(SysUser user, String identify) {
        SysUserSocial existing = sysUserSocialMapper.selectOne(Wrappers.<SysUserSocial>lambdaQuery()
                .eq(SysUserSocial::getUserId, user.getUserId())
                .eq(SysUserSocial::getType, LoginTypeEnum.DINGTALK.getType()));
        if (existing != null) {
            existing.setIdentifier(identify);
            return sysUserSocialMapper.updateById(existing) > 0;
        }
        SysUserSocial social = new SysUserSocial();
        social.setUserId(user.getUserId());
        social.setType(LoginTypeEnum.DINGTALK.getType());
        social.setIdentifier(identify);
        return sysUserSocialMapper.insert(social) > 0;
    }

}
