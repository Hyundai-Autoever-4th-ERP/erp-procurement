package erp.procurement.vendor.dto.response;

import erp.procurement.vendor.Vendor;

// 공급사 상세 조회 응답(한 공급사의 세부 정보를 포함)
public record VendorDetailResponse(
        String code,
        String name,
        String contactPerson,
        String phone,
        String address,
        boolean active
) {
    public static VendorDetailResponse from(Vendor vendor) {
        return new VendorDetailResponse(
                vendor.getCode(), vendor.getName(), vendor.getContactPerson(),
                vendor.getPhone(), vendor.getAddress(), vendor.isActive());
    }
}