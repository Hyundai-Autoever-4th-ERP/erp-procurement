package erp.procurement.vendor;

import erp.procurement.vendor.dto.request.VendorUpdateRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class VendorConcurrencyTest {

    @Autowired
    VendorRepository vendorRepository;

    @Autowired
    VendorService vendorService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void restoreSeed() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Vendor vendor = vendorRepository.findByCode("VD-001").orElseThrow();
            vendor.update("모비스코리아", "김태훈", "02-1234-5678", "서울특별시 강남구 역삼동");
            vendor.activate();
        });
    }

    @Test
    @DisplayName("전화번호 수정 중 거래 중단이 먼저 커밋되면 전화번호 수정은 충돌로 실패하고 거래 중단이 유지된다")
    void phoneUpdate_conflictsWithDeactivate() {
        TransactionTemplate requestA = new TransactionTemplate(transactionManager);
        TransactionTemplate requestB = new TransactionTemplate(transactionManager);
        requestB.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> requestA.executeWithoutResult(status -> {
            Vendor vendor = vendorRepository.findByCode("VD-001").orElseThrow();

            requestB.executeWithoutResult(inner ->
                    vendorService.updateVendor("VD-001", new VendorUpdateRequest(null, null, null, null, false)));

            vendor.update(null, null, "02-9999-0000", null);
        })).isInstanceOf(OptimisticLockingFailureException.class);

        Vendor result = vendorRepository.findByCode("VD-001").orElseThrow();
        assertThat(result.isActive()).isFalse();
        assertThat(result.getPhone()).isEqualTo("02-1234-5678");
    }

    @Test
    @DisplayName("거래 중단 뒤 최신 상태에서 전화번호를 수정하면 거래 중단을 유지한 채 성공한다")
    void phoneUpdate_afterDeactivate_keepsDeactivated() {
        vendorService.updateVendor("VD-001", new VendorUpdateRequest(null, null, null, null, false));
        vendorService.updateVendor("VD-001", new VendorUpdateRequest(null, null, "02-9999-0000", null, null));

        Vendor result = vendorRepository.findByCode("VD-001").orElseThrow();
        assertThat(result.isActive()).isFalse();
        assertThat(result.getPhone()).isEqualTo("02-9999-0000");
    }
}