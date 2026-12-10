package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.common.core.util.R;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptDocumentFileStoreTests {

	@Mock
	private RemoteFileService remoteFileService;

	@Test
	void uploadsGeneratedDocumentsThroughInternalEndpoint() {
		AipptDocumentFileStore fileStore = new AipptDocumentFileStore(remoteFileService,
				new AipptOnlyOfficeProperties());
		String filename = "aippt-10-doc-key.pptx";
		when(remoteFileService.innerUpload(any(), eq(filename)))
			.thenReturn(R.ok(Map.of("url", "/admin/sys-file/oss/file?fileName=deck.pptx")));

		String url = fileStore.upload(10L, "doc-key", new byte[] { 1, 2, 3 });

		assertThat(url).isEqualTo("/admin/sys-file/oss/file?fileName=deck.pptx");
		verify(remoteFileService).innerUpload(any(), eq(filename));
		verifyNoMoreInteractions(remoteFileService);
	}
}
