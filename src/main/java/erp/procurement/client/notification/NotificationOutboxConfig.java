package erp.procurement.client.notification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "notification.outbox.enabled", havingValue = "true")
class NotificationOutboxConfig {

    @Bean
    NotificationOutbox notificationOutbox(DataSource dataSource, JdbcTemplate jdbcTemplate,
                                          PlatformTransactionManager transactionManager) {
        // 개발 서버는 일반 SQL 초기화가 꺼져 있어 이 기능의 테이블만 별도로 준비한다.
        var script = new ResourceDatabasePopulator(new ClassPathResource("notification-outbox.sql"));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> script.execute(dataSource));
        return new NotificationOutbox(jdbcTemplate);
    }

    @Bean
    NotificationDispatcher notificationDispatcher(NotificationOutbox outbox, RestClient.Builder builder,
            @Value("${notification.base-url}") String baseUrl,
            @Value("${notification.publisher-token}") String token) {
        return new NotificationDispatcher(outbox, builder, baseUrl, token);
    }
}
