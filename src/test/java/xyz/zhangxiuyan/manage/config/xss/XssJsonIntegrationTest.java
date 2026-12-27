package xyz.zhangxiuyan.manage.config.xss;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import xyz.zhangxiuyan.manage.ZXYManageApplication;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = { ZXYManageApplication.class, XssTestController.class })
@AutoConfigureMockMvc
@DisplayName("XSS End-to-End (filter + Jackson module)")
class XssJsonIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    @Test
    @DisplayName("post_defaultFieldPassthrough_richTextSanitized_noneUntouched")
    void post_defaultFieldPassthrough_richTextSanitized_noneUntouched() throws Exception {
        // title 无注解 → 默认 NONE → 透传（依赖前端 Vue 转义）
        // content @XssPolicy(RICH_TEXT) → 保留 <b>，剥离 <script>
        // password @XssPolicy(NONE) → 透传
        String body = mapper.writeValueAsString(new XssTestController.Payload(
                "<script>bad</script>Hi",
                "<b>ok</b><script>bad</script>",
                "<enc>$$$</enc>"));

        mockMvc.perform(post("/api/__xss_test__/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("<script>bad</script>Hi"))
                .andExpect(jsonPath("$.content").value(containsString("<b>ok</b>")))
                .andExpect(jsonPath("$.content").value(not(containsString("script"))))
                .andExpect(jsonPath("$.password").value("<enc>$$$</enc>"));
    }
}
