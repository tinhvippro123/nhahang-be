package vn.thanhtinh.restaurant.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.thanhtinh.restaurant.config.AppProperties;
import vn.thanhtinh.restaurant.exception.ForbiddenException;
import vn.thanhtinh.restaurant.service.DevDataSeeder;

import java.util.Map;

@RestController
@RequestMapping("/api/dev")
public class DevController {

    private final AppProperties appProperties;
    private final DevDataSeeder devDataSeeder;

    public DevController(AppProperties appProperties, DevDataSeeder devDataSeeder) {
        this.appProperties = appProperties;
        this.devDataSeeder = devDataSeeder;
    }

    @PostMapping("/reset")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> reset() {
        if (!appProperties.isDevResetEnabled()) {
            throw new ForbiddenException("Chức năng khôi phục dữ liệu mẫu chỉ bật ở môi trường dev/test.");
        }
        devDataSeeder.resetAndReseed();
        return Map.of("ok", true);
    }
}
