package erp.procurement.vendor;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.VendorDetailResponse;
import erp.procurement.vendor.dto.VendorSummaryResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@Transactional(readOnly = true)
public class VendorService {

    // 정렬을 허용하는 필드 (그 외 필드는 400)
    private static final Set<String> SORTABLE_FIELDS = Set.of("code", "name");

    // 생성자 주입
    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    // 목록 조회
    public PageResponse<VendorSummaryResponse> getVendors(Boolean active, String keyword, Pageable pageable) {

        // 정렬 필드 검사
        validateSort(pageable.getSort());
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

    // 허용하지 않은 정렬 필드가 하나라도 있으면 400 (INVALID_REQUEST)
    private void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
        }
    }

    // 검색어 정리
    private String toPattern(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return "%" + keyword.trim().toLowerCase() + "%";
    }
}