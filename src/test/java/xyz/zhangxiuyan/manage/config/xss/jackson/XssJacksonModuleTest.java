package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("XssJacksonModule")
class XssJacksonModuleTest {

    record Dto(@XssPolicy(Policy.NONE) String password, String note) {}

    @Test
    @DisplayName("registerModule_defaultNone_unannotatedPassthrough")
    void registerModule_defaultNone_unannotatedPassthrough() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new XssJacksonModule());
        Dto d = mapper.readValue("{\"password\":\"<x>ENC</x>\",\"note\":\"<b>hi</b>\"}", Dto.class);
        assertThat(d.password()).isEqualTo("<x>ENC</x>");
        assertThat(d.note()).isEqualTo("<b>hi</b>");
    }
}
