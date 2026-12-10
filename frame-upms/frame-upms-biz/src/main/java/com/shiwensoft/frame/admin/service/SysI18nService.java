package com.shiwensoft.frame.admin.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.admin.api.entity.SysI18nEntity;
import com.shiwensoft.frame.common.core.util.R;

import java.util.Map;

public interface SysI18nService extends IService<SysI18nEntity> {

	Map listMap();

	/**
	 * 同步数据
	 * @return R
	 */
	R syncI18nCache();

}
