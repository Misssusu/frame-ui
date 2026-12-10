package com.shiwensoft.frame.aigc.support.handler.parse;

import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiDatasetParseModelResolver} 单元测试。
 *
 * @author frame
 * @date 2026/07/08
 */
class AiDatasetParseModelResolverTests {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void resolveEnabledModelCachesByTenant() {
        AiModelService aiModelService = mock(AiModelService.class);
        AiDatasetParseModelResolver resolver = new AiDatasetParseModelResolver(aiModelService);
        AiDatasetEntity dataset = new AiDatasetEntity();
        dataset.setParseModelType(ModelTypeEnums.PARSE.getType());
        dataset.setParseModel("parser");

        when(aiModelService.listEnabledModels(any(String[].class))).thenReturn(
                List.of(model(ModelSupportEnums.MINERU.getCode())),
                List.of(model(ModelSupportEnums.PPOCR.getCode())));

        TenantContextHolder.setTenantId(1L);
        assertThat(resolver.resolveEnabledModel(dataset).getModelName()).isEqualTo(ModelSupportEnums.MINERU.getCode());
        assertThat(resolver.resolveEnabledModel(dataset).getModelName()).isEqualTo(ModelSupportEnums.MINERU.getCode());

        TenantContextHolder.setTenantId(2L);
        assertThat(resolver.resolveEnabledModel(dataset).getModelName()).isEqualTo(ModelSupportEnums.PPOCR.getCode());

        verify(aiModelService, times(2)).listEnabledModels(any(String[].class));
    }

    private AiModelEntity model(String modelName) {
        AiModelEntity model = new AiModelEntity();
        model.setName("parser");
        model.setModelName(modelName);
        return model;
    }

}
