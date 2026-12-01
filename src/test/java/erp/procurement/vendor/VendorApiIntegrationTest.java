package erp.procurement.vendor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class VendorApiIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    @DisplayName("공급사 코드로 상세 조회하면 200과 상세 정보를 반환한다")
    void getVendor_success() throws Exception {
        mockMvc.perform(get("/api/v1/vendors/VD-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("VD-001"))
                .andExpect(jsonPath("$.name").value("모비스코리아"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @DisplayName("없는 공급사 코드면 404와 VENDOR_NOT_FOUND를 반환한다")
    void getVendor_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/vendors/VD-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VENDOR_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("공급사를 찾을 수 없습니다."));
    }

    @Test
    @DisplayName("active=true면 활성 공급사만 반환한다")
    void getVendors_activeOnly() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].active", everyItem(is(true))));
    }

    @Test
    @DisplayName("keyword로 공급사 이름을 검색한다")
    void getVendors_keyword() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("keyword", "만도"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", hasItem("VD-002")));
    }

    @Test
    @DisplayName("active에 Boolean이 아닌 값이 오면 400과 INVALID_REQUEST를 반환한다")
    void getVendors_invalidActive() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}