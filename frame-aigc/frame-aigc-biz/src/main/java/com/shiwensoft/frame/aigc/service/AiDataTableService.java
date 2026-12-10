package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.entity.AiDataTableEntity;

/**
 * AI数据表和视图服务接口
 * <p>
 * 提供 AI 问数元数据管理功能，支持物理表和视图信息的同步和管理
 * </p>
 *
 * @author frame
 */
public interface AiDataTableService extends IService<AiDataTableEntity> {

	/**
	 * 同步指定数据源的物理表和视图信息
	 * @param dsName 数据源名称
	 * @return 同步成功返回 true
	 * @throws IllegalStateException 数据源不存在、连接失败、元数据读取或同步失败时
	 */
	boolean sync(String dsName);

}
