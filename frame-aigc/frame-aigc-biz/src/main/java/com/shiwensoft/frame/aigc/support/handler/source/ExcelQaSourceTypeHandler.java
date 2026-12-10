package com.shiwensoft.frame.aigc.support.handler.source;

import cn.hutool.core.util.StrUtil;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.read.listener.PageReadListener;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.constant.SliceStatusEnums;
import com.shiwensoft.frame.aigc.constant.SourceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiDocumentDTO;
import com.shiwensoft.frame.aigc.dto.AiQAExcelDTO;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.entity.AiSliceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDocumentMapper;
import com.shiwensoft.frame.aigc.mapper.AiSliceMapper;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Excel问答文档处理器
 * <p>
 * 处理Excel格式的问答对数据 将Excel中的问题和答案对解析并存储为文档切片 支持批量导入问答知识库
 *
 * @author frame
 * @date 2024/10/3
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExcelQaSourceTypeHandler extends AbstractFileSourceTypeHandler {

	/**
	 * 远程文件服务
	 */
	private final RemoteFileService remoteFileService;

	/**
	 * 文档数据访问层
	 */
	private final AiDocumentMapper documentMapper;

	/**
	 * 切片数据访问层
	 */
	private final AiSliceMapper sliceMapper;

	/**
	 * 判断是否支持指定的源类型
	 * @param sourceType 源类型
	 * @return 是否支持（仅支持QA类型）
	 */
	@Override
	public boolean supports(String sourceType) {
		return SourceTypeEnums.QA.getType().equals(sourceType);
	}

	/**
	 * 保存文档信息
	 * <p>
	 * 将Excel文件信息保存到数据库
	 * @param documentDTO 文档数据传输对象
	 * @return 保存后的文档实体
	 */
	@Override
	public AiDocumentEntity saveDocument(AiDocumentDTO documentDTO) {
		List<AiDocumentEntity> documentEntityList = documentDTO.getFiles();
		// 创建并保存文档记录
		AiDocumentEntity document = new AiDocumentEntity();
		document.setDatasetId(documentDTO.getDatasetId());
		document.setFileStatus(documentDTO.getFileStatus());
		document.setSourceType(documentDTO.getSourceType());
		// 设置文件信息
		document.setName(documentEntityList.get(0).getName());
		document.setFileUrl(documentEntityList.get(0).getFileUrl());
		document.setFileType("xlsx");
		// 标记为已切片状态
		document.setSliceStatus(SliceStatusEnums.SLICED.getStatus());
		documentMapper.insert(document);
		return document;
	}

	/**
	 * 保存问答切片
	 * <p>
	 * 读取Excel文件中的问答对，将每个问答对保存为独立的切片
	 * Q&A 结构化存储：content 仅存问题，answerText 存答案
	 * 支持问题拆分（按换行符分割多个问题）
	 *
	 * @param documentEntity 文档实体
	 * @param documentDTO 文档数据传输对象
	 */
	@Override
	@SneakyThrows
	public void saveSlice(AiDocumentEntity documentEntity, AiDocumentDTO documentDTO) {
		// 从远程服务获取Excel文件
		Response response = remoteFileService.getFile(documentEntity.getFileUrl());

		InputStream inputStream = response.body().asInputStream();

		List<AiQAExcelDTO> qaExcelDTOList = new ArrayList<>();
		// 使用 FESOD 读取问答数据
		FesodSheet.read(inputStream, AiQAExcelDTO.class, new PageReadListener<AiQAExcelDTO>(qaExcelDTOList::addAll))
			.sheet()
			.doRead();

		// 解析并保存问答对
		for (AiQAExcelDTO aiQAExcelDTO : qaExcelDTOList) {
			String answer = aiQAExcelDTO.getAnswer();
			// 支持一个答案对应多个问题（换行符分割）
			StrUtil.split(aiQAExcelDTO.getQuestion(), StrUtil.LF).forEach(question -> {
				if (StrUtil.isNotBlank(question)) {
					String trimmedQuestion = question.trim();
					AiSliceEntity slice = new AiSliceEntity();
					slice.setDocumentId(documentEntity.getId());
					// 切片名称取问题前50字符
					slice.setName(StrUtil.subPre(trimmedQuestion, 50));
					// content 仅存问题，便于直接向量化
					slice.setContent(trimmedQuestion);
					// 答案独立存储
					slice.setAnswerText(answer);
					slice.setSliceStatus(YesNoEnum.NO.getCode());
					slice.setCharCount((long) trimmedQuestion.length());
					sliceMapper.insert(slice);
				}
			});
		}
	}

}
