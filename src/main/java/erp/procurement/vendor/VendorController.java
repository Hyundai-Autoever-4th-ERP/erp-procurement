package erp.procurement.vendor;

import erp.procurement.common.response.ApiResult;
import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.docs.VendorApi;
import erp.procurement.vendor.dto.request.VendorCreateRequest;
import erp.procurement.vendor.dto.request.VendorUpdateRequest;
import erp.procurement.vendor.dto.response.VendorDetailResponse;
import erp.procurement.vendor.dto.response.VendorSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

// @Controller + @ResponseBody
@RestController
@RequiredArgsConstructor
public class VendorController implements VendorApi {

    // 생성자 주입
    private final VendorService vendorService;

    // 목록 조회
    @Override
    public ApiResult<PageResponse<VendorSummaryResponse>> getVendors(Boolean active, String keyword, Pageable pageable) {
        return ApiResult.success(vendorService.getVendors(active, keyword, pageable));
    }

    // 상세 조회
    @Override
    public ApiResult<VendorDetailResponse> getVendor(String code) {
        return ApiResult.success(vendorService.getVendor(code));
    }

    // 등록 → 201 Created + Location 헤더(새 공급사 주소) + 상세 응답
    @Override
    public ResponseEntity<ApiResult<VendorDetailResponse>> createVendor(VendorCreateRequest request) {
        VendorDetailResponse response = vendorService.createVendor(request);
        return ResponseEntity.created(URI.create("/api/v1/vendors/" + response.code()))
                .body(ApiResult.success(response));
    }

    // 수정·활성화·비활성화 → 200 + 수정된 상세 응답
    @Override
    public ApiResult<VendorDetailResponse> updateVendor(String code, VendorUpdateRequest request) {
        return ApiResult.success(vendorService.updateVendor(code, request));
    }
}