package erp.procurement.vendor;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.VendorDetailResponse;
import erp.procurement.vendor.dto.VendorSummaryResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VendorService {

    // 생성자 주입
    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    // 목록 조회
    public PageResponse<VendorSummaryResponse> getVendors(Boolean active, String keyword, Pageable pageable) {
        return PageResponse.from(
                vendorRepository.search(active, toPattern(keyword), pageable)
                        .map(VendorSummaryResponse::from));
    }

    // 상세 조회
    public VendorDetailResponse getVendor(String code) {
        Vendor vendor = vendorRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.VENDOR_NOT_FOUND));
        return VendorDetailResponse.from(vendor);
    }

    // 검색어 정리
    private String toPattern(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return "%" + keyword.trim().toLowerCase() + "%";
    }
}