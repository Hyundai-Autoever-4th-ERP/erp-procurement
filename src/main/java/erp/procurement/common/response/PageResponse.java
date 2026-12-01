package erp.procurement.common.response;

import org.springframework.data.domain.Page;

import java.util.List;

// 목록의 한 페이지
/*
ex) 공급사가 100곳이고 ?page=0&size=20으로 요청하면
content: 1 ~ 20번째 공급사 20곳
totalElements: 100
totalPages: 5
*/
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}