package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.aigc.dto.AiTerminologyDTO;
import com.shiwensoft.frame.aigc.entity.AiTerminologyEntity;
import com.shiwensoft.frame.aigc.mapper.AiTerminologyMapper;
import com.shiwensoft.frame.aigc.service.AiTerminologyService;
import org.springframework.stereotype.Service;

/**
 * AI术语
 *
 * @author PIG AI
 * @date 2025-09-20 18:59:42
 */
@Service
public class AiTerminologyServiceImpl extends ServiceImpl<AiTerminologyMapper, AiTerminologyEntity>
		implements AiTerminologyService {

	/**
	 * 获取术语详情
	 * @param aiTerminology 术语实体
	 * @return 术语详情
	 */
	@Override
	public R getDetails(AiTerminologyEntity aiTerminology) {
		AiTerminologyEntity terminology = baseMapper.selectById(aiTerminology.getTermId());
		AiTerminologyDTO terminologyDTO = new AiTerminologyDTO();
		BeanUtil.copyProperties(terminology, terminologyDTO);
		baseMapper
			.selectList(Wrappers.<AiTerminologyEntity>lambdaQuery()
				.eq(AiTerminologyEntity::getPid, terminology.getTermId()))
			.forEach(item -> terminologyDTO.getSynonymsList().add(item.getWord()));

		return R.ok(terminologyDTO);
	}

	/**
	 * 保存AI术语
	 * @param aiTerminology AI术语DTO对象
	 * @return 保存后的AI术语对象
	 */
	@Override
	public R saveAiTerminology(AiTerminologyDTO aiTerminology) {
		AiTerminologyEntity terminologyEntity = new AiTerminologyEntity();
		BeanUtil.copyProperties(aiTerminology, terminologyEntity, AiTerminologyDTO.Fields.synonymsList);
		baseMapper.insert(terminologyEntity);

		// 插入同义词
		if (CollUtil.isNotEmpty(aiTerminology.getSynonymsList())) {
			for (String word : aiTerminology.getSynonymsList()) {
				AiTerminologyEntity wordEntity = new AiTerminologyEntity();
				wordEntity.setWord(word);
				wordEntity.setPid(terminologyEntity.getTermId());
				baseMapper.insert(wordEntity);
			}
		}
		return R.ok();
	}

	/**
	 * 更新AI术语
	 * @param aiTerminology AI术语数据传输对象
	 * @return 更新后的AI术语
	 */
	@Override
	public R updateAiTerminology(AiTerminologyDTO aiTerminology) {
		AiTerminologyEntity terminologyEntity = new AiTerminologyEntity();
		BeanUtil.copyProperties(aiTerminology, terminologyEntity, AiTerminologyDTO.Fields.synonymsList);
		baseMapper.updateById(terminologyEntity);

		// 删除旧的同义词
		baseMapper.delete(Wrappers.<AiTerminologyEntity>lambdaQuery()
			.eq(AiTerminologyEntity::getPid, terminologyEntity.getTermId()));

		if (CollUtil.isNotEmpty(aiTerminology.getSynonymsList())) {
			// 插入新的同义词
			for (String word : aiTerminology.getSynonymsList()) {
				AiTerminologyEntity wordEntity = new AiTerminologyEntity();
				wordEntity.setWord(word);
				wordEntity.setPid(terminologyEntity.getTermId());
				baseMapper.insert(wordEntity);
			}
		}
		return null;
	}

}
