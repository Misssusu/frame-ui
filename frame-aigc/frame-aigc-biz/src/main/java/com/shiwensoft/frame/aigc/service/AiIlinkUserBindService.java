package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;

import java.util.List;

/**
 * iLink 用户绑定服务。
 *
 * @author frame
 * @date 2026/06/16
 */
public interface AiIlinkUserBindService extends IService<AiIlinkUserBindEntity> {

    /**
     * 按 session 的 tenantId/botId/botToken 查询当前会话绑定。
     * session 必须携带 tenantId、botId、botToken。
     * @param session 当前 Bot 会话
     * @param ilinkUserId iLink 用户 ID
     * @return 绑定记录，不存在或不唯一时返回 null
     */
    AiIlinkUserBindEntity getEnabledBind(AiIlinkUserBindEntity session, String ilinkUserId);

    /**
     * 查询所有已登录的活跃 Bot 会话，按 tenantId+botId+botToken 去重，供轮询任务遍历。
     * @return 活跃 Bot 会话列表
     */
    List<AiIlinkUserBindEntity> listActiveBotSessions();

    /**
     * 按绑定场景值查询绑定记录（含待扫码、待消息、已绑定、已过期状态）。
     * @param scene 绑定会话场景值
     * @return 绑定记录，不存在时返回 null
     */
    AiIlinkUserBindEntity getByScene(String scene);

    /**
     * 查询当前会话等待消息绑定，session 必须携带 tenantId、botId、botToken。
     * @param session 当前 Bot 会话
     * @return 等待绑定记录，不存在或不唯一时返回 null
     */
    AiIlinkUserBindEntity getWaitingMessageBind(AiIlinkUserBindEntity session);

    /**
     * 扫码登录成功后回写 Bot 登录态，并在 SDK 返回登录用户 ID 时直接完成绑定。
     * @param id 绑定记录 ID
     * @param context iLink 登录上下文，包含 botToken、botId、iLink 用户 ID、baseUrl
     */
    void markLoginSuccess(Long id, LoginContext context);

    /**
     * 标记当前 Bot 会话登录过期，session 必须携带 tenantId、botId、botToken。
     * @param session 当前 Bot 会话
     */
    void markLoginExpired(AiIlinkUserBindEntity session);

    /**
     * 更新当前 Bot 会话轮询游标，session 必须携带 tenantId、botId、botToken。
     * @param session 当前 Bot 会话
     * @param pollCursor 轮询游标
     */
    void updatePollCursor(AiIlinkUserBindEntity session, String pollCursor);

    /**
     * 更新当前会话绑定用户的消息上下文，session 必须携带 tenantId、botId、botToken。
     * @param session 当前 Bot 会话
     * @param ilinkUserId iLink 用户 ID
     * @param message iLink 消息
     */
    void updateMessageContext(AiIlinkUserBindEntity session, String ilinkUserId, WeixinMessage message);

    /**
     * 从当前会话消息完成绑定，必要时释放同租户同 Bot 同 iLink 用户的旧绑定。
     * 无等待记录、重复 waiting 或重复 bound 等不可确定情况返回 null；
     * 释放旧绑定失败或 CAS 绑定失败会抛出 IllegalStateException 并通过事务回滚。
     * 最终唯一性由数据库 uk_ai_ilink_user_bind(tenant_id, bot_id, ilink_user_id) 唯一键兜底，
     * 唯一键冲突会通过事务回滚。
     * @param session 当前 Bot 会话，必须携带 tenantId、botId、botToken
     * @param ilinkUserId iLink 用户 ID
     * @param message iLink 消息
     * @return 完成绑定后的等待记录，不可确定时返回 null
     */
    AiIlinkUserBindEntity bindFromMessage(AiIlinkUserBindEntity session, String ilinkUserId, WeixinMessage message);

}
