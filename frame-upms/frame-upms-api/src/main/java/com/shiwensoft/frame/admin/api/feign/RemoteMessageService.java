/*
 *
 *      Copyright (c) 2018-2025, frame All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 *  this list of conditions and the following disclaimer.
 *  Redistributions in binary form must reproduce the above copyright
 *  notice, this list of conditions and the following disclaimer in the
 *  documentation and/or other materials provided with the distribution.
 *  Neither the name of the pig4cloud.com developer nor the names of its
 *  contributors may be used to endorse or promote products derived from
 *  this software without specific prior written permission.
 *  Author: frame
 *
 */

package com.shiwensoft.frame.admin.api.feign;

import com.shiwensoft.frame.admin.api.dto.FlowMessageRemovalDTO;
import com.shiwensoft.frame.admin.api.dto.MessageEmailDTO;
import com.shiwensoft.frame.admin.api.dto.MessageHookDTO;
import com.shiwensoft.frame.admin.api.dto.MessageNoticeDTO;
import com.shiwensoft.frame.admin.api.dto.MessageSmsDTO;
import com.shiwensoft.frame.common.core.constant.ServiceNameConstants;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.feign.annotation.NoToken;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 远程消息服务
 *
 * @author frame
 * @date 2024/07/18
 */
@FeignClient(contextId = "remoteMessageService", value = ServiceNameConstants.UPMS_SERVICE)
public interface RemoteMessageService {

    /**
     * 发送短消息
     *
     * @param smsDTO 短信 DTO
     * @return {@link R }
     */
    @PostMapping("/sysMessage/send/sms")
    R sendSms(@RequestBody MessageSmsDTO smsDTO);

    /**
     * 发送邮件
     *
     * @param emailDTO 电子邮件 DTO
     * @return {@link R }
     */
    @PostMapping("/sysMessage/send/email")
    R sendEmail(@RequestBody MessageEmailDTO emailDTO);

    /**
     * 发送钩子
     *
     * @param hookDTO 钩子 dto
     * @return {@link R }
     */
    @PostMapping("/sysMessage/send/hook")
    R sendHook(@RequestBody MessageHookDTO hookDTO);

    /**
     * 发送站内消息/公告
     *
     * @param noticeDTO 站内消息 DTO
     * @return {@link R }
     */
    @NoToken
    @PostMapping("/sysMessage/internal/notice")
    R sendNotice(@RequestBody MessageNoticeDTO noticeDTO);

    /**
     * 逻辑删除指定流程通知在原接收人下的接收记录；仅供流程服务内部调用。
     *
     * @param removal 任务 ID、通知事件标识和原接收人
     * @return 处理成功为 true，记录不存在也视为成功
     */
    @NoToken
    @PostMapping("/sysMessage/internal/flow-notice/remove")
    R<Boolean> removeFlowNotice(@RequestBody FlowMessageRemovalDTO removal);

}
