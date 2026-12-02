package erp.procurement.vendor;

import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.request.VendorCreateRequest;
import erp.procurement.vendor.dto.response.VendorDetailResponse;
import erp.procurement.vendor.dto.response.VendorSummaryResponse;
import erp.procurement.vendor.dto.request.VendorUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

// @Controller + @ResponseBody
@RestController
@RequestMapping("/api/v1/vendors")
@RequiredArgsConstructor
public class VendorController {

    // 생성자 주입
    private final VendorService vendorService;

    // 목록 조회
    @GetMapping
    public PageResponse<VendorSummaryResponse> getVendors(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String keyword,
            @ParameterObject @PageableDefault(size = 20, sort = "code") Pageable pageable) {
        return vendorService.getVendors(active, keyword, pageable);
    }

    // 상세 조회
    @GetMapping("/{code}")
    public VendorDetailResponse getVendor(@PathVariable String code) {
        return vendorService.getVendor(code);
    }

    // 등록 → 201 Created + Location 헤더(새 공급사 주소) + 상세 응답
    @PostMapping
    public ResponseEntity<VendorDetailResponse> createVendor(@Valid @RequestBody VendorCreateRequest request) {
        VendorDetailResponse response = vendorService.createVendor(request);
        return ResponseEntity.created(URI.create("/api/v1/vendors/" + response.code()))
                .body(response);
    }

    // 수정·활성화·비활성화 → 200 + 수정된 상세 응답
    @PatchMapping("/{code}")
    public VendorDetailResponse updateVendor(@PathVariable String code,
                                             @Valid @RequestBody VendorUpdateRequest request) {
        return vendorService.updateVendor(code, request);
    }
}