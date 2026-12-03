package erp.procurement.common.config;

import erp.procurement.common.auth.AuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Spring MVC 설정
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    // 생성자 주입
    private final AuthInterceptor authInterceptor;

    // 업무 API(/api/**)에만 인증·인가 검사를 건다 (헬스 체크 /actuator, Swagger 문서는 대상 밖)
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/**");
    }
}