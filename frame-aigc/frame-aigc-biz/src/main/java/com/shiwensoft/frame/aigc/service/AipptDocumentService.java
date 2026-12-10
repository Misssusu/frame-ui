package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AipptOnlyOfficeCallbackDTO;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentContent;
import com.shiwensoft.frame.aigc.vo.AipptOnlyOfficeCallbackResultVO;
import com.shiwensoft.frame.aigc.vo.AipptOnlyOfficeEditorConfigVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import org.springframework.web.multipart.MultipartFile;

public interface AipptDocumentService {
	AipptProjectVO register(Long projectId, Integer projectVersion, MultipartFile file);
	AipptProjectVO refreshCover(Long projectId);
	AipptDocumentContent download(Long projectId);
	AipptDocumentContent publicDownload(String key);
	AipptOnlyOfficeEditorConfigVO editorConfig(Long projectId, boolean editable);
	AipptOnlyOfficeCallbackResultVO callback(Long projectId, AipptOnlyOfficeCallbackDTO callback);
}
