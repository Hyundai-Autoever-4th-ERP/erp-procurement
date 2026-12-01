package erp.procurement.vendor;

import jakarta.persistence.*;

@Entity
@Table(name = "vendors")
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

    protected Vendor() {
    }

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

    // 값을 읽는 메서드들(값을 쓰기는 막고, 읽기만 public으로 열기)
    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getContactPerson() { return contactPerson; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public boolean isActive() { return active; }
}