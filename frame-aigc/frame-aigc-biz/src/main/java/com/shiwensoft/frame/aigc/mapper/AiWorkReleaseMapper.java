package com.shiwensoft.frame.aigc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.shiwensoft.frame.aigc.entity.AiWorkReleaseEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** PigWork 桌面版本 Mapper。 */
@Mapper
public interface AiWorkReleaseMapper extends BaseMapper<AiWorkReleaseEntity> {

	/**
	 * 以标准 LIKE 筛选安装器候选，只读取 ID 与版本号，不加载完整清单。
	 * @param platform 非 null 平台
	 * @param filePatterns 非空文件名 LIKE 模式列表，全部作为绑定参数
	 * @param status 已发布状态码
	 * @param packageType 全量包类型码
	 * @return 无排序的候选列表，无匹配时为空
	 */
	List<AiWorkReleaseEntity> selectInstallerCandidates(@Param("platform") String platform,
			@Param("filePatterns") List<String> filePatterns, @Param("status") String status,
			@Param("packageType") String packageType);

	/**
	 * 按一批候选 ID 读取清单，并重新校验发布状态和包类型。
	 * @param ids 非空候选 ID 列表，调用方每批最多传入 16 个
	 * @param status 已发布状态码
	 * @param packageType 全量包类型码
	 * @return 仍符合条件的 ID、版本号和清单；不保证顺序
	 */
	List<AiWorkReleaseEntity> selectInstallerManifests(@Param("ids") List<Long> ids, @Param("status") String status,
			@Param("packageType") String packageType);

}
