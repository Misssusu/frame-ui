package com.shiwensoft.frame.mp.entity.vo;

import com.shiwensoft.frame.mp.entity.WxAccountFans;
import com.shiwensoft.frame.mp.entity.WxAccountTag;
import lombok.Data;

import java.util.List;

/**
 * 粉丝Vo 对象
 *
 * @author frame
 * @date 2022/1/5
 */
@Data
public class WxAccountFansVo extends WxAccountFans {

	/**
	 * 标签名称列表
	 */
	private List<WxAccountTag> tagList;

}
