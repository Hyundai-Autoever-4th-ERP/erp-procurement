package erp.procurement.common.auth;

import erp.procurement.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class AuthorizationIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/vendors", "/api/v1/purchase-orders", "/api/v1/purchase-orders/summary"})
    @DisplayName("토큰 없이 요청하면 401과 UNAUTHORIZED를 반환한다")
    void noToken(String url) throws Exception {
        mockMvc.perform(get(url))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("리프레시 토큰으로 요청하면 401을 반환한다")
    void refreshToken() throws Exception {
        Map<String, Object> claims = TestTokens.claims("HQ_MANAGER");
        claims.put("tokenType", "REFRESH");

        mockMvc.perform(get("/api/v1/vendors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.token(claims)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @CsvSource({
            "ADMIN, /api/v1/vendors",
            "HQ_MANAGER, /api/v1/vendors",
            "HQ_STAFF, /api/v1/vendors",
            "HQ_STAFF, /api/v1/vendors/VD-001",
            "HQ_STAFF, /api/v1/purchase-orders",
            "HQ_STAFF, /api/v1/purchase-orders/summary"
    })
    @DisplayName("본사 역할은 공급사·발주 조회 API를 사용할 수 있다")
    void hqRoles_canRead(String role, String url) throws Exception {
        mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(role)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
            "BRANCH_MANAGER, /api/v1/vendors",
            "BRANCH_STAFF, /api/v1/vendors/VD-001",
            "BRANCH_MANAGER, /api/v1/purchase-orders",
            "BRANCH_STAFF, /api/v1/purchase-orders/summary",
            "BRANCH_MANAGER, /api/v1/purchase-orders/PO-2026-0001"
    })
    @DisplayName("지점 역할은 구매 API를 사용할 수 없다")
    void branchRoles_forbidden(String role, String url) throws Exception {
        mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("HQ_STAFF는 공급사를 등록할 수 없다")
    void hqStaff_cannotCreateVendor() throws Exception {
        mockMvc.perform(post("/api/v1/vendors")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "VD-950", "name": "권한테스트"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("HQ_STAFF는 공급사를 수정할 수 없다")
    void hqStaff_cannotUpdateVendor() throws Exception {
        mockMvc.perform(patch("/api/v1/vendors/VD-001")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contactPerson": "박지은"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("ADMIN은 공급사를 등록할 수 있다")
    void admin_canCreateVendor() throws Exception {
        mockMvc.perform(post("/api/v1/vendors")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "VD-950", "name": "권한테스트"}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("지점 역할은 구매 발주를 작성할 수 없다")
    void branchRole_cannotCreatePurchaseOrder() throws Exception {
        mockMvc.perform(post("/api/v1/purchase-orders")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("BRANCH_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vendorCode": "VD-001", "targetWarehouseCode": "WH-HQ-001", "expectedArrival": "2099-01-01", "lines": [{"sku": "OIL-FLT-001", "quantity": 1}]}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("Swagger 문서는 토큰 없이 볼 수 있다")
    void apiDocs_withoutToken() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("HQ_STAFF는 구매 발주를 취소할 수 없다")
    void hqStaff_cannotCancelPurchaseOrder() throws Exception {
        mockMvc.perform(post("/api/v1/purchase-orders/PO-2026-0001/cancel")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "권한테스트"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("지점 역할은 구매 발주를 확정할 수 없다")
    void branchRole_cannotConfirmPurchaseOrder() throws Exception {
        mockMvc.perform(post("/api/v1/purchase-orders/PO-2026-0001/confirm")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("BRANCH_STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("지점 역할은 구매 발주를 수정할 수 없다")
    void branchRole_cannotUpdatePurchaseOrder() throws Exception {
        mockMvc.perform(patch("/api/v1/purchase-orders/PO-2026-0001")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("BRANCH_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"note": "권한테스트"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }
}