package erp.procurement.vendor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VendorRepository extends JpaRepository<Vendor, Long> {

    // 공급사 코드로 공급사 하나 조회 (없으면 빈 Optional)
    Optional<Vendor> findByCode(String code);

    // 공급사 코드가 이미 있는지 확인 (등록 시 중복 검사)
    boolean existsByCode(String code);

    // 공급사 목록에서 키워드 + 활성 여부로 검색하기
    @Query("""
            select v from Vendor v
            where (:active is null or v.active = :active)
              and (:pattern is null
                   or lower(v.code) like :pattern
                   or lower(v.name) like :pattern)
            """)
    Page<Vendor> search(@Param("active") Boolean active,
                        @Param("pattern") String pattern,
                        Pageable pageable);
}