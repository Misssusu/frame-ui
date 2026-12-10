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

package com.shiwensoft.frame.pay.handler.impl;

import com.shiwensoft.frame.common.sequence.sequence.Sequence;
import com.shiwensoft.frame.pay.entity.PayChannel;
import com.shiwensoft.frame.pay.entity.PayGoodsOrder;
import com.shiwensoft.frame.pay.entity.PayTradeOrder;
import com.shiwensoft.frame.pay.handler.PayOrderHandler;
import com.shiwensoft.frame.pay.mapper.PayGoodsOrderMapper;
import com.shiwensoft.frame.pay.utils.ChannelPayApiConfigKit;
import com.shiwensoft.frame.pay.utils.OrderStatusEnum;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author frame
 * @date 2019-05-31
 */
public abstract class AbstractPayOrderHandler implements PayOrderHandler {

	@Autowired
	private PayGoodsOrderMapper goodsOrderMapper;

	@Autowired
	private Sequence paySequence;

	/**
	 * 创建商品订单
	 * @param goodsOrder 商品订单
	 * @return
	 */
	@Override
	public void createGoodsOrder(PayGoodsOrder goodsOrder) {
		goodsOrder.setPayOrderId(Long.parseLong(paySequence.nextNo()));
		goodsOrder.setStatus(OrderStatusEnum.INIT.getStatus());
		goodsOrderMapper.insert(goodsOrder);
	}

	/**
	 * 调用入口
	 * @return
	 */
	@Override
	public Object handle(PayGoodsOrder payGoodsOrder) {
		PayChannel payChannel = preparePayParams();
		ChannelPayApiConfigKit.put(payChannel);

        try {
            createGoodsOrder(payGoodsOrder);
            PayTradeOrder tradeOrder = createTradeOrder(payGoodsOrder);
            Object result = pay(payGoodsOrder, tradeOrder);
            updateOrder(payGoodsOrder, tradeOrder);
            return result;
        } finally {
            // 清理 ThreadLocal
            ChannelPayApiConfigKit.remove();
        }
	}

}
