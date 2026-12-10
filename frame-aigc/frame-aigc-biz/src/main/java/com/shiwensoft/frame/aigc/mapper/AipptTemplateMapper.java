package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.aigc.entity.AipptTemplateEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 演示文稿平台模板 Mapper。
 */
@Mapper
public interface AipptTemplateMapper extends BaseMapper<AipptTemplateEntity> {

	/**
	 * 按ID和版本查询当前已启用模板。
	 */
	@Select("SELECT * FROM ai_ppt_template WHERE id = #{id} AND template_version = #{templateVersion} "
			+ "AND status = '1' AND del_flag = '0' LIMIT 1")
	AipptTemplateEntity selectEnabledVersion(@Param("id") Long id,
			@Param("templateVersion") Integer templateVersion);

}
