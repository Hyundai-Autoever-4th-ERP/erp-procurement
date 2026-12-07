package erp.procurement.vendor;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.request.VendorCreateRequest;
import erp.procurement.vendor.dto.response.VendorDetailResponse;
import erp.procurement.vendor.dto.response.VendorSummaryResponse;
import erp.procurement.vendor.dto.request.VendorUpdateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class VendorService {

    // 정렬을 허용하는 필드 (그 외 필드는 400)
    private static final Set<String> SORTABLE_FIELDS = Set.of("code", "name");

    // 생성자 주입
    private final VendorRepository vendorRepository;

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

    // 등록 (클래스의 readOnly를 덮어써서 쓰기 허용)
    @Transactional
    public VendorDetailResponse createVendor(VendorCreateRequest request) {

        // 이미 있는 코드면 409
        if (vendorRepository.existsByCode(request.code())) {
            throw new BusinessException(ErrorCode.VENDOR_CODE_DUPLICATED);
        }

        Vendor vendor = Vendor.create(
                request.code(), request.name(), request.contactPerson(), request.phone(), request.address());

        try {
            // 바로 INSERT를 실행해서 UNIQUE 위반을 이 자리에서 잡는다
            return VendorDetailResponse.from(vendorRepository.saveAndFlush(vendor));
        } catch (DataIntegrityViolationException e) {
            // 동시에 같은 코드로 등록되어 위 검사를 둘 다 통과한 경우 → DB UNIQUE 제약이 막음 → 409
            throw new BusinessException(ErrorCode.VENDOR_CODE_DUPLICATED);
        }
    }

    // 수정·활성화·비활성화 (save를 다시 부르지 않아도 트랜잭션이 끝날 때 바뀐 값만 UPDATE: 더티 체킹)
    @Transactional
    public VendorDetailResponse updateVendor(String code, VendorUpdateRequest request) {
        Vendor vendor = vendorRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.VENDOR_NOT_FOUND));

        vendor.update(request.name(), request.contactPerson(), request.phone(), request.address());

        // active를 보낸 경우에만 상태 변경
        if (request.active() != null) {
            if (request.active()) {
                vendor.activate();
            } else {
                vendor.deactivate();
            }
        }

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