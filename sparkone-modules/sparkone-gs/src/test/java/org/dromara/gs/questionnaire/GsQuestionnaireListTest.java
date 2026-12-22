package org.dromara.gs.questionnaire;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.questionnaire.domain.GsQuestionnaire;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireBo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVo;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireMapper;
import org.dromara.gs.questionnaire.service.impl.GsQuestionnaireServiceImpl;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
@ExtendWith(MockitoExtension.class)
class GsQuestionnaireListTest {
    @Mock private GsQuestionnaireMapper mapper;
    @InjectMocks private GsQuestionnaireServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsQuestionnaire.class);
    }

    @ParameterizedTest
    @CsvSource({"draft,0,=", "published,0,>", "disabled,1,", "0,0,", "1,1,", ",,"})
    @SuppressWarnings("unchecked")
    void filtersBeforePagination(String filter, String status, String versionOperator) {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            GsQuestionnaireBo query = new GsQuestionnaireBo();
            query.setStatus(filter);
            query.setProjectId(17L);
            when(mapper.selectVoPage(any(), any())).thenReturn(new Page<GsQuestionnaireVo>(2, 10, 23));
            assertEquals(23L, service.selectPage(query, new PageQuery(10, 2)).getTotal());

            ArgumentCaptor<LambdaQueryWrapper<GsQuestionnaire>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
            verify(mapper).selectVoPage(any(), captor.capture());
            var wrapper = captor.getValue();
            String sql = wrapper.getSqlSegment();
            var values = wrapper.getParamNameValuePairs().values();
            assertTrue(sql.contains("project_id =") && values.contains(17L));
            assertEquals(status != null, sql.contains("status ="));
            if (status != null) assertTrue(values.contains(status));
            assertEquals(versionOperator != null, sql.contains("latest_version_no"));
            if (versionOperator != null) {
                assertTrue(sql.contains("latest_version_no " + versionOperator + " "));
                assertTrue(values.contains(0));
            }
        }
    }
}
