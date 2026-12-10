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

package com.shiwensoft.frame.pay.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.pay.entity.PayRefundOrder;

/**
 * 退款
 *
 * @author frame
 * @date 2019-05-28 23:58:11
 */
public interface PayRefundOrderService extends IService<PayRefundOrder> {

	/**
	 * 退款操作
	 * @param refundOrder refundOrder
	 * @return true/false
	 */
	Boolean refund(PayRefundOrder refundOrder);

}
