package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentCreateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadDocumentImportResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadOriginalFile;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadRoundResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkingStateResponse;
import com.shiwensoft.frame.aigc.dto.AiProofreadWorkspaceResponse;
import com.shiwensoft.frame.aigc.entity.AiProofreadDocumentEntity;
import org.springframework.web.multipart.MultipartFile;

public interface AiProofreadDocumentService extends IService<AiProofreadDocumentEntity> {

	AiProofreadDocumentImportResponse importDocument(MultipartFile file);

	AiProofreadDocumentImportResponse createDocument(AiProofreadDocumentCreateRequest request);

	AiProofreadWorkspaceResponse getWorkspace(Long documentId);

	AiProofreadWorkingStateResponse saveWorkingState(Long documentId, AiProofreadWorkingStateRequest request);

	AiProofreadRoundResponse startRound(Long documentId, AiProofreadRoundRequest request);

	AiProofreadOriginalFile getOriginalFile(Long documentId);

	AiProofreadDocumentEntity getOwnedDocument(Long documentId);
}
