package com.shiwensoft.frame.admin.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.admin.api.dto.FlowMessageRemovalDTO;
import com.shiwensoft.frame.admin.api.dto.MessageEmailDTO;
import com.shiwensoft.frame.admin.api.dto.MessageHookDTO;
import com.shiwensoft.frame.admin.api.dto.MessageNoticeDTO;
import com.shiwensoft.frame.admin.api.dto.MessageSmsDTO;
import com.shiwensoft.frame.admin.api.entity.SysMessageEntity;
import com.shiwensoft.frame.admin.api.vo.SysMessageVO;
import com.shiwensoft.frame.common.core.util.R;

public interface SysMessageService extends IService<SysMessageEntity> {

    /**
     * 发送信息
     *
     * @param id 消息ID
     * @return true/false
     */
    Boolean sendMessage(Long id);

    /**
     * 保存
     *
     * @param sysMessage 消息
     * @return true/false
     */
    Boolean saveOrUpdateMessage(SysMessageVO sysMessage);

    /**
     * 获取用户的信息列表
     *
     * @return list
     */
    IPage<SysMessageVO> pageUserMessage(Page page, SysMessageVO sysMessage);

    /**
     * 读取信息
     *
     * @param id id
     * @return true/false
     */
    Boolean readMessage(Long id);

    /**
     * 删除当前用户的消息接收记录，不影响消息本身及其他接收人。
     *
     * @param id 消息 ID
     * @return 始终返回 true；记录不存在或不属于当前用户时不删除任何数据
     */
    Boolean removeUserMessage(Long id);

    /**
     * 获取信息
     *
     * @param id id
     * @return messageVO
     */
    SysMessageVO getMessage(Long id);

    /**
     * 查询用户阅读情况
     *
     * @param page      分页
     * @param messageId 消息ID
     * @param name      姓名
     * @return page
     */
    Page pageUserRead(Page page, Long messageId, String name);

    /**
     * 发送手机验证码
     *
     * @param mobile              手机号码
     * @param registered          是否已注册
     * @param captchaType         图形验证码类型
     * @param captchaVerification 图形验证码凭据
     * @return 发送结果
     */
    R<Boolean> sendSmsCode(String mobile, boolean registered, String captchaType, String captchaVerification);

    /**
     * 发送短信
     *
     * @param messageSmsDTO 消息 短信 DTO
     * @return {@link R }
     */
    R sendSms(MessageSmsDTO messageSmsDTO);

    /**
     * 发送邮件
     *
     * @param messageEmailDTO 留言内容 电子邮件 DTO
     * @return {@link R }
     */
    R sendEmail(MessageEmailDTO messageEmailDTO);

    /**
     * 发送钩子消息
     *
     * @param messageHookDTO 消息挂钩 DTO
     * @return {@link R }
     */
    R sendHook(MessageHookDTO messageHookDTO);

    /**
     * 列出 Hook 业务代码
     *
     * @param messageHookDTO 消息钩子 DTO
     * @return {@link R }
     */
    R listHookBizCode(MessageHookDTO messageHookDTO);

    /**
     * 发送站内消息/公告
     *
     * @param noticeDTO 站内消息 DTO
     * @return {@link R }
     */
    R sendNotice(MessageNoticeDTO noticeDTO);

    /**
     * 逻辑删除指定流程通知在原接收人下的接收记录，不删除消息正文和其他接收人的记录。
     *
     * @param removal 任务 ID、通知事件标识（须以 flow: 开头）和原接收人
     * @return 处理成功为 true，记录不存在也视为成功
     * @throws IllegalArgumentException 参数缺失或通知事件标识不属于流程通知
     */
    Boolean removeFlowNotice(FlowMessageRemovalDTO removal);

}
