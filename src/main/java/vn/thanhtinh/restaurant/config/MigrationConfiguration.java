package vn.thanhtinh.restaurant.config;

import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MigrationConfiguration {

    /**
     * Đảm bảo SqlMigrationRunner chạy xong trước khi Hibernate tạo EntityManagerFactory và kiểm tra schema.
     */
    @Bean
    static EntityManagerFactoryDependsOnPostProcessor sqlMigrationDependsOn() {
        return new EntityManagerFactoryDependsOnPostProcessor("sqlMigrationRunner");
    }
}
