package erp.procurement.vendor;

import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.VendorDetailResponse;
import erp.procurement.vendor.dto.VendorSummaryResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

// @Controller + @ResponseBody
@RestController
@RequestMapping("/api/v1/vendors")
public class VendorController {

    // 생성자 주입
    private final VendorService vendorService;

    public VendorController(VendorService vendorService) {
        this.vendorService = vendorService;
    }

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
}