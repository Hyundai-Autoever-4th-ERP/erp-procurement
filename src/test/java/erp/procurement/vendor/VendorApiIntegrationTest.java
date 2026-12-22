package erp.procurement.vendor;

import erp.procurement.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class VendorApiIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_MANAGER")))
                .build();
    }

    @Test
    @DisplayName("공급사 코드로 상세 조회하면 200과 상세 정보를 반환한다")
    void getVendor_success() throws Exception {
        mockMvc.perform(get("/api/v1/vendors/VD-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.error").hasJsonPath())
                .andExpect(jsonPath("$.error").value(nullValue()))
                .andExpect(jsonPath("$.data.code").value("VD-001"))
                .andExpect(jsonPath("$.data.name").value("모비스코리아"))
                .andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    @DisplayName("없는 공급사 코드면 404와 VENDOR_NOT_FOUND를 반환한다")
    void getVendor_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/vendors/VD-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").hasJsonPath())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("VENDOR_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("공급사를 찾을 수 없습니다."));
    }

    @Test
    @DisplayName("active=true면 활성 공급사만 반환하고 비활성 공급사는 제외한다")
    void getVendors_activeOnly() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].code", hasItem("VD-001")))
                .andExpect(jsonPath("$.data.content[*].code", not(hasItem("VD-006"))))
                .andExpect(jsonPath("$.data.content[*].active", everyItem(is(true))));
    }

    @Test
    @DisplayName("keyword로 검색하면 일치하는 공급사만 반환한다")
    void getVendors_keyword() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("keyword", "만도"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].code", hasItem("VD-002")))
                .andExpect(jsonPath("$.data.content[*].code", not(hasItem("VD-001"))))
                .andExpect(jsonPath("$.data.content[*].name", everyItem(containsString("만도"))));
    }

    @Test
    @DisplayName("목록에도 공급사의 담당자, 전화번호, 주소를 함께 반환한다")
    void getVendors_contactFields() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("keyword", "VD-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].code").value("VD-001"))
                .andExpect(jsonPath("$.data.content[0].contactPerson").value("김태훈"))
                .andExpect(jsonPath("$.data.content[0].phone").value("02-1234-5678"))
                .andExpect(jsonPath("$.data.content[0].address").value("서울특별시 강남구 역삼동"));
    }

    @Test
    @DisplayName("담당자, 전화번호, 주소가 없는 공급사는 목록에서 세 값을 null로 반환한다")
    void getVendors_contactFieldsNull() throws Exception {
        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content("""
                        {"code":"VD-901","name":"연락처없는부품"}
                        """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/vendors").param("keyword", "VD-901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].code").value("VD-901"))
                .andExpect(jsonPath("$.data.content[0].contactPerson").hasJsonPath())
                .andExpect(jsonPath("$.data.content[0].contactPerson").value(nullValue()))
                .andExpect(jsonPath("$.data.content[0].phone").value(nullValue()))
                .andExpect(jsonPath("$.data.content[0].address").value(nullValue()));
    }

    @Test
    @DisplayName("active에 Boolean이 아닌 값이 오면 400과 INVALID_REQUEST를 반환한다")
    void getVendors_invalidActive() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("active", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("지원하지 않는 정렬 필드면 400과 INVALID_REQUEST를 반환한다")
    void getVendors_invalidSort() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("sort", "password,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("허용된 정렬 필드(name)로는 정상 조회된다")
    void getVendors_validSort() throws Exception {
        mockMvc.perform(get("/api/v1/vendors").param("sort", "name,asc"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("공급사를 등록하면 201과 Location 헤더를 반환하고, 이후 상세 조회된다")
    void createVendor_success() throws Exception {
        String body = """
                {"code":"VD-900","name":"테스트부품","contactPerson":"홍길동","phone":"02-000-0000","address":"서울"}
                """;

        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/vendors/VD-900"))
                .andExpect(jsonPath("$.data.code").value("VD-900"))
                .andExpect(jsonPath("$.data.name").value("테스트부품"))
                .andExpect(jsonPath("$.data.active").value(true));

        mockMvc.perform(get("/api/v1/vendors/VD-900"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contactPerson").value("홍길동"));
    }

    @Test
    @DisplayName("이미 있는 공급사 코드로 등록하면 409와 VENDOR_CODE_DUPLICATED를 반환한다")
    void createVendor_duplicateCode() throws Exception {
        String body = """
                {"code":"VD-001","name":"중복공급사"}
                """;

        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VENDOR_CODE_DUPLICATED"));
    }

    @Test
    @DisplayName("공급사명 없이 등록하면 400과 INVALID_REQUEST를 반환한다")
    void createVendor_missingName() throws Exception {
        String body = """
                {"code":"VD-901"}
                """;

        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VD-12", "ABC-001", "VD-1000", "vd-001"})
    @DisplayName("공급사 코드가 VD-숫자 3자리 형식이 아니면 400을 반환한다")
    void createVendor_invalidCodeFormat(String code) throws Exception {
        String body = """
                {"code":"%s","name":"형식테스트"}
                """.formatted(code);

        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("JSON 형식이 깨진 본문이면 400과 INVALID_REQUEST를 반환한다")
    void createVendor_malformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content("{\"code\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("보낸 필드만 수정되고 나머지는 그대로 유지된다")
    void updateVendor_partial() throws Exception {
        String body = """
                {"contactPerson":"박지은"}
                """;

        mockMvc.perform(patch("/api/v1/vendors/VD-001").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contactPerson").value("박지은"))
                .andExpect(jsonPath("$.data.name").value("모비스코리아"))
                .andExpect(jsonPath("$.data.phone").value("02-1234-5678"))
                .andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    @DisplayName("비활성화하면 활성 공급사 목록에서 제외된다")
    void updateVendor_deactivate() throws Exception {
        mockMvc.perform(patch("/api/v1/vendors/VD-001").contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(get("/api/v1/vendors").param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].code", not(hasItem("VD-001"))));
    }

    @Test
    @DisplayName("비활성 공급사를 다시 활성화할 수 있다")
    void updateVendor_activate() throws Exception {
        mockMvc.perform(patch("/api/v1/vendors/VD-006").contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    @DisplayName("공급사명을 공백으로 수정하면 400과 INVALID_REQUEST를 반환한다")
    void updateVendor_blankName() throws Exception {
        mockMvc.perform(patch("/api/v1/vendors/VD-001").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("없는 공급사를 수정하면 404와 VENDOR_NOT_FOUND를 반환한다")
    void updateVendor_notFound() throws Exception {
        mockMvc.perform(patch("/api/v1/vendors/VD-999").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"아무거나\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("VENDOR_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 경로면 404와 RESOURCE_NOT_FOUND를 반환한다")
    void unknownPath_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/vendorz"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("지원하지 않는 HTTP 메서드면 405와 METHOD_NOT_ALLOWED를 반환한다")
    void unsupportedMethod_methodNotAllowed() throws Exception {
        mockMvc.perform(delete("/api/v1/vendors/VD-001"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("지원하지 않는 Content-Type이면 415와 UNSUPPORTED_MEDIA_TYPE을 반환한다")
    void unsupportedContentType_unsupportedMediaType() throws Exception {
        mockMvc.perform(post("/api/v1/vendors").contentType(MediaType.TEXT_PLAIN).content("{\"code\":\"VD-901\",\"name\":\"형식테스트\"}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }
}