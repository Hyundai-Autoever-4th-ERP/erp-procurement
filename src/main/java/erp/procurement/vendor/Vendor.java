package erp.procurement.vendor;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "vendors")
// 값을 읽는 메서드들(값을 쓰기는 막고, 읽기만 public으로 열기)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vendor {

    // 공급사 ID
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 공급사 코드
    @Column(nullable = false, unique = true)
    private String code;

    // 공급사명
    @Column(nullable = false)
    private String name;

    // 담당자명
    private String contactPerson;   // contact_person으로 자동 매핑

    // 전화번호
    private String phone;

    // 공급사 주소
    private String address;

    // 거래가 가능한지 상태
    @Column(nullable = false)
    private boolean active;

    // 버전 (낙관적 락): UPDATE 때마다 1씩 올라가고, 내가 읽은 뒤 다른 요청이 먼저 수정했으면 내 UPDATE는 실패한다
    @Version
    private Long version;

    // 생성 메서드(의미있는 이름, 여러 만드는 방법 등)을 열어두고 생성자는 private로 막기
    private Vendor(String code, String name, String contactPerson, String phone, String address) {
        this.code = code;
        this.name = name;
        this.contactPerson = contactPerson;
        this.phone = phone;
        this.address = address;
        this.active = true;
    }

    // 생성 메서드
    public static Vendor create(String code, String name, String contactPerson, String phone, String address) {
        return new Vendor(code, name, contactPerson, phone, address);
    }

    // 정보 수정: null로 들어온 값은 바꾸지 않는다 (code는 변경 불가라 받지 않음)
    public void update(String name, String contactPerson, String phone, String address) {
        if (name != null) {
            this.name = name;
        }
        if (contactPerson != null) {
            this.contactPerson = contactPerson;
        }
        if (phone != null) {
            this.phone = phone;
        }
        if (address != null) {
            this.address = address;
        }
    }

    // 거래 재개
    public void activate() {
        this.active = true;
    }

    // 거래 중단 (삭제 대신 비활성화해서 과거 PO 이력 보존)
    public void deactivate() {
        this.active = false;
    }
}