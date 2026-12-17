package erp.procurement.purchaseorder;

import erp.procurement.common.auth.AuthUser;
import erp.procurement.common.response.ApiResult;
import erp.procurement.purchaseorder.docs.PurchaseOrderApi;
import erp.procurement.purchaseorder.dto.request.*;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderDetailResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderListResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;

// @Controller + @ResponseBody
@RestController
@RequiredArgsConstructor
public class PurchaseOrderController implements PurchaseOrderApi {

    // 생성자 주입
    private final PurchaseOrderService purchaseOrderService;

    // 목록 조회 (delayed를 생략하면 지연 필터를 쓰지 않는다)
    @Override
    public ApiResult<PurchaseOrderListResponse> getPurchaseOrders(PurchaseOrderStatus status, String vendorCode,
                                                                  LocalDate from, LocalDate to, Boolean delayed,
                                                                  String keyword, Pageable pageable) {
        PurchaseOrderSearchCondition condition = new PurchaseOrderSearchCondition(
                status, vendorCode, from, to, Boolean.TRUE.equals(delayed), keyword);
        return ApiResult.success(purchaseOrderService.getPurchaseOrders(condition, pageable));
    }

    // KPI 요약 (PO-01 상단 카드)
    @Override
    public ApiResult<PurchaseOrderKpiResponse> getKpi() {
        return ApiResult.success(purchaseOrderService.getKpi());
    }

    // 상세 조회 (PO-03)
    @Override
    public ApiResult<PurchaseOrderDetailResponse> getPurchaseOrder(String poNumber) {
        return ApiResult.success(purchaseOrderService.getPurchaseOrder(poNumber));
    }

    // 작성 (PO-02) → 201 Created + Location 헤더(새 발주 주소) + 상세 응답
    @Override
    public ResponseEntity<ApiResult<PurchaseOrderDetailResponse>> createPurchaseOrder(
            AuthUser user, PurchaseOrderCreateRequest request) {
        PurchaseOrderDetailResponse response =
                purchaseOrderService.createPurchaseOrder(request, user.employeeNumber(), user.name());
        return ResponseEntity.created(URI.create("/api/v1/purchase-orders/" + response.poNumber()))
                .body(ApiResult.success(response));
    }

    // 초안 수정 (PO-02) → 수정된 발주 상세
    @Override
    public ApiResult<PurchaseOrderDetailResponse> updatePurchaseOrder(String poNumber,
                                                                      PurchaseOrderUpdateRequest request) {
        return ApiResult.success(purchaseOrderService.updatePurchaseOrder(poNumber, request));
    }

    // 확정 (PO-03 상태별 액션) → 확정자는 로그인 사용자
    @Override
    public ApiResult<PurchaseOrderDetailResponse> confirmPurchaseOrder(AuthUser user, String poNumber,
                                                                       PurchaseOrderConfirmRequest request) {
        return ApiResult.success(
                purchaseOrderService.confirmPurchaseOrder(poNumber, request.version(), user.employeeNumber(), user.name()));
    }

    // 취소 (PO-03 상태별 액션) → 취소자는 로그인 사용자, 사유는 요청 본문
    @Override
    public ApiResult<PurchaseOrderDetailResponse> cancelPurchaseOrder(AuthUser user, String poNumber,
                                                                      PurchaseOrderCancelRequest request) {
        return ApiResult.success(purchaseOrderService.cancelPurchaseOrder(
                poNumber, request.version(), user.employeeNumber(), user.name(), request.reason()));
    }

    // 입고 (PO-03 상태별 액션) → 입고자는 로그인 사용자
    @Override
    public ApiResult<PurchaseOrderDetailResponse> receivePurchaseOrder(AuthUser user, String poNumber,
                                                                       PurchaseOrderReceiveRequest request) {
        return ApiResult.success(
                purchaseOrderService.receivePurchaseOrder(poNumber, request.version(), user.employeeNumber(), user.name()));
    }
}