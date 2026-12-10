package com.shiwensoft.frame.admin.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.shiwensoft.frame.admin.api.entity.SysFile;
import com.shiwensoft.frame.admin.mapper.SysFileGroupMapper;
import com.shiwensoft.frame.admin.mapper.SysFileMapper;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.file.core.FileObject;
import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.core.FileTemplate;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SysFileServiceImplTests {

	@TempDir
	Path storageRoot;

	@BeforeEach
	void setUp() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysFile.class);
	}

	@AfterEach
	void clearTenantContext() {
		TenantContextHolder.clear();
	}

	@Test
	@SuppressWarnings("unchecked")
	void authorizedFileRequiresStorageNameAndUploader() throws Exception {
		FileTemplate fileTemplate = mock(FileTemplate.class);
		SysFileMapper mapper = mock(SysFileMapper.class);
		SysFileServiceImpl service = service(fileTemplate, mapper);
		SysFile file = file();
		when(mapper.selectOne(any(LambdaQueryWrapper.class), eq(false))).thenReturn(file);
		when(fileTemplate.getObject("bucket", "skills", "stored.md"))
			.thenReturn(new FileObject("bucket", "stored.md", "text/markdown", 6L,
					new ByteArrayInputStream("# 需求".getBytes(StandardCharsets.UTF_8))));
		MockHttpServletResponse response = new MockHttpServletResponse();

		boolean result = service.getAuthorizedFile("stored.md", "tester", response);

		ArgumentCaptor<LambdaQueryWrapper<SysFile>> wrapperCaptor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
		verify(mapper).selectOne(wrapperCaptor.capture(), eq(false));
		wrapperCaptor.getValue().getCustomSqlSegment();
		assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values())
			.contains("stored.md", "tester");
		assertThat(result).isTrue();
		assertThat(response.getContentAsString(StandardCharsets.UTF_8)).isEqualTo("# 需求");
	}

	@Test
	void authorizedFileDoesNotReadObjectStorageWhenOwnershipCheckFails() {
		FileTemplate fileTemplate = mock(FileTemplate.class);
		SysFileMapper mapper = mock(SysFileMapper.class);
		SysFileServiceImpl service = service(fileTemplate, mapper);
		when(mapper.selectOne(any(LambdaQueryWrapper.class), eq(false))).thenReturn(null);

		boolean result = service.getAuthorizedFile("stored.md", "another-user", new MockHttpServletResponse());

		assertThat(result).isFalse();
		verify(fileTemplate, never()).getObject(any(), any(), any());
	}

	@Test
	void getFileRejectsPathTraversalBeforeDatabaseLookup() {
		SysFileServiceImpl service = localService(mock(FileTemplate.class));
		MockHttpServletResponse response = new MockHttpServletResponse();

		service.getFile("../secret.txt", response);

		assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_BAD_REQUEST);
	}

	@Test
	@SuppressWarnings("unchecked")
	void uploadWithoutExtensionDoesNotAppendTrailingDot() throws Exception {
		FileTemplate fileTemplate = mock(FileTemplate.class);
		SysFileServiceImpl service = spy(localService(fileTemplate));
		doReturn(true).when(service).save(any(SysFile.class));
		MockMultipartFile file = new MockMultipartFile("file", "README", "text/plain", "content".getBytes());

		R result = service.uploadFile(file, null, null, null, null);

		assertThat(result.isOk()).isTrue();
		String generatedFileName = ((java.util.Map<String, String>) result.getData()).get("fileName");
		assertThat(generatedFileName).doesNotContain(".");
		verify(fileTemplate).putObject(eq("local"), isNull(), eq(generatedFileName), any(InputStream.class),
				eq("text/plain"));
	}

	private SysFileServiceImpl service(FileTemplate fileTemplate, SysFileMapper mapper) {
		SysFileServiceImpl service = new SysFileServiceImpl(fileTemplate, mock(SysFileGroupMapper.class),
				mock(FileProperties.class));
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
		return service;
	}

	private SysFileServiceImpl localService(FileTemplate fileTemplate) {
		FileProperties properties = new FileProperties();
		properties.getLocal().setBasePath(storageRoot.toString());
		return new SysFileServiceImpl(fileTemplate, mock(SysFileGroupMapper.class), properties);
	}

	private SysFile file() {
		SysFile file = new SysFile();
		file.setFileName("stored.md");
		file.setOriginal("需求.md");
		file.setBucketName("bucket");
		file.setDir("skills");
		file.setHash("hash");
		file.setCreateBy("tester");
		return file;
	}

}
