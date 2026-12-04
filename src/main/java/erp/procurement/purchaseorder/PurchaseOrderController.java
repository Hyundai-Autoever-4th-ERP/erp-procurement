package erp.procurement.purchaseorder;

import erp.procurement.common.response.ApiResult;
import erp.procurement.purchaseorder.docs.PurchaseOrderApi;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderSearchCondition;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderDetailResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderListResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RestController;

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
}