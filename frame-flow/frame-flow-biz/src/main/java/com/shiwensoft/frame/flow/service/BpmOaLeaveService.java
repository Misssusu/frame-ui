package com.shiwensoft.frame.flow.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.flow.entity.BpmOaLeaveEntity;
import com.shiwensoft.frame.flow.event.IProcessInstanceStatusEventService;

/**
 * 请假申请服务接口
 *
 * @author frame
 * @date 2026-02-10
 */
public interface BpmOaLeaveService extends IService<BpmOaLeaveEntity>, IProcessInstanceStatusEventService {

	/**
	 * 保存并启动请假流程
	 * @param bpmOaLeave 请假实体对象
	 * @return 保存后的请假实体对象
	 */
	BpmOaLeaveEntity saveAndStartProcess(BpmOaLeaveEntity bpmOaLeave);

}
