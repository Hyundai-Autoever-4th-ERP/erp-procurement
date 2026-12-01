package erp.procurement.vendor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
    @DisplayName("active=true면 활성 공급사만 반환하고 비활성 공급사는 제외한다")
    void getVendors_activeOnly() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", hasItem("VD-001")))
                .andExpect(jsonPath("$.content[*].code", not(hasItem("VD-006"))))
                .andExpect(jsonPath("$.content[*].active", everyItem(is(true))));
    }

    @Test
    @DisplayName("keyword로 검색하면 일치하는 공급사만 반환한다")
    void getVendors_keyword() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("keyword", "만도"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", hasItem("VD-002")))
                .andExpect(jsonPath("$.content[*].code", not(hasItem("VD-001"))))
                .andExpect(jsonPath("$.content[*].name", everyItem(containsString("만도"))));
    }

    @Test
    @DisplayName("active에 Boolean이 아닌 값이 오면 400과 INVALID_REQUEST를 반환한다")
    void getVendors_invalidActive() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("지원하지 않는 정렬 필드면 400과 INVALID_REQUEST를 반환한다")
    void getVendors_invalidSort() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("sort", "password,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("허용된 정렬 필드(name)로는 정상 조회된다")
    void getVendors_validSort() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("sort", "name,asc"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("없는 경로면 404와 RESOURCE_NOT_FOUND를 반환한다")
    void unknownPath_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/vendorz"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("지원하지 않는 HTTP 메서드면 405와 METHOD_NOT_ALLOWED를 반환한다")
    void unsupportedMethod_methodNotAllowed() throws Exception {
        mockMvc.perform(delete("/api/v1/vendors/VD-001"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}