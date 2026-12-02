package vn.thanhtinh.restaurant.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.thanhtinh.restaurant.entity.MenuItem;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
