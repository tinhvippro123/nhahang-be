package vn.thanhtinh.restaurant.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.MenuDtos.MenuItemDto;
import vn.thanhtinh.restaurant.dto.MenuDtos.MenuUpsertRequest;
import vn.thanhtinh.restaurant.entity.MenuItem;
import vn.thanhtinh.restaurant.exception.ConflictException;
import vn.thanhtinh.restaurant.exception.NotFoundException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.MenuItemRepository;

import java.math.BigDecimal;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class MenuService {

    private final MenuItemRepository menuItemRepository;
    private final Collator viCollator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));

    public MenuService(MenuItemRepository menuItemRepository) {
        this.menuItemRepository = menuItemRepository;
    }

    @Transactional(readOnly = true)
    public List<MenuItemDto> listPublic() {
        return list(null, null, null);
    }

    @Transactional(readOnly = true)
    public List<MenuItemDto> list(String keyword, String category, String status) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return menuItemRepository.findAll().stream()
                .filter(m -> kw.isEmpty() || m.getName().toLowerCase(Locale.ROOT).contains(kw))
                .filter(m -> category == null || category.isBlank() || m.getCategory().equals(category))
                .filter(m -> status == null || status.isBlank() || m.getStatus().equals(status))
                .sorted(Comparator
                        .comparingInt((MenuItem m) -> categoryOrder(m.getCategory()))
                        .thenComparing(MenuItem::getName, viCollator))
                .map(MenuService::toDto)
                .toList();
    }

    @Transactional
    public MenuItemDto create(MenuUpsertRequest req) {
        ValidatedMenu data = validate(req, null);
        MenuItem item = new MenuItem();
        item.setName(data.name());
        item.setCategory(data.category());
        item.setPrice(BigDecimal.valueOf(data.price()));
        item.setIcon(data.icon());
        item.setImageUrl(data.imageUrl());
        item.setDescription(data.description());
        item.setStatus("UNAVAILABLE".equals(req.status()) ? "UNAVAILABLE" : "AVAILABLE");
        return toDto(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemDto update(Long id, MenuUpsertRequest req) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món."));
        ValidatedMenu data = validate(req, id);
        // Đổi giá chỉ áp dụng cho món gọi mới; order_items lưu unit_price_snapshot (K.1)
        item.setName(data.name());
        item.setCategory(data.category());
        item.setPrice(BigDecimal.valueOf(data.price()));
        item.setIcon(data.icon());
        item.setImageUrl(data.imageUrl());
        item.setDescription(data.description());
        return toDto(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemDto setStatus(Long id, String status) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món."));
        if (!"AVAILABLE".equals(status) && !"UNAVAILABLE".equals(status)) {
            throw new ValidationException("Trạng thái không hợp lệ.");
        }
        item.setStatus(status);
        return toDto(menuItemRepository.save(item));
    }

    private ValidatedMenu validate(MenuUpsertRequest req, Long excludeId) {
        String name = req.name() == null ? "" : req.name().trim();
        if (name.length() < 2 || name.length() > 80) {
            throw new ValidationException("Tên món từ 2 đến 80 ký tự.");
        }
        boolean duplicate = excludeId == null
                ? menuItemRepository.existsByNameIgnoreCase(name)
                : menuItemRepository.existsByNameIgnoreCaseAndIdNot(name, excludeId);
        if (duplicate) {
            throw new ConflictException("Món \"" + name + "\" đã có trong thực đơn.");
        }
        if (req.category() == null || !BusinessRules.MENU_CATEGORIES.contains(req.category())) {
            throw new ValidationException("Danh mục không hợp lệ.");
        }
        if (req.price() == null || req.price() < BusinessRules.MIN_MENU_PRICE || req.price() > BusinessRules.MAX_MENU_PRICE) {
            throw new ValidationException("Giá phải là số nguyên từ 1.000đ đến 10.000.000đ.");
        }
        String icon = (req.icon() == null || req.icon().isBlank()) ? "🍽️" : req.icon().trim();
        if (icon.length() > 16) icon = icon.substring(0, 16);

        String imageUrl = req.imageUrl() == null ? "" : req.imageUrl().trim();
        if (!imageUrl.isEmpty()) {
            if (imageUrl.length() > 500) {
                throw new ValidationException("Đường dẫn ảnh tối đa 500 ký tự.");
            }
            if (!(imageUrl.startsWith("/") || imageUrl.startsWith("http://") || imageUrl.startsWith("https://"))) {
                throw new ValidationException("Đường dẫn ảnh phải bắt đầu bằng /, http:// hoặc https://.");
            }
        }

        String desc = req.description() == null ? "" : req.description().trim();
        if (desc.length() > 300) desc = desc.substring(0, 300);
        return new ValidatedMenu(name, req.category(), req.price(), icon, imageUrl, desc);
    }

    private static int categoryOrder(String cat) {
        int idx = BusinessRules.MENU_CATEGORIES.indexOf(cat);
        return idx < 0 ? Integer.MAX_VALUE : idx;
    }

    public static MenuItemDto toDto(MenuItem m) {
        return new MenuItemDto(
                m.getId(), m.getName(), m.getCategory(),
                m.getPrice().longValueExact(), m.getIcon(), m.getImageUrl(), m.getDescription(), m.getStatus()
        );
    }

    private record ValidatedMenu(String name, String category, long price, String icon, String imageUrl, String description) {}
}
