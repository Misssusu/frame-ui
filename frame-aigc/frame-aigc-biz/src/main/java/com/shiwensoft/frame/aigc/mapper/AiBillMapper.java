package com.shiwensoft.frame.aigc.mapper;

import com.shiwensoft.frame.common.data.datascope.FrameBaseMapper;
import com.shiwensoft.frame.aigc.entity.AiBillEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI账单数据访问接口
 * <p>
 * 提供AI使用账单的数据库访问操作 记录用户使用AI服务的token消耗和费用明细
 *
 * @author pig
 * @date 2024-03-26 11:26:59
 */
@Mapper
public interface AiBillMapper extends FrameBaseMapper<AiBillEntity> {

	/**
	 * 查询账单汇总信息
	 * @param startDate 查询开始日期
	 * @return 账单汇总信息列表
	 */
	List<AiBillEntity> selectBillSum(@Param("startDate") LocalDateTime startDate);

}
