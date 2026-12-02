package vn.thanhtinh.restaurant.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.MenuDtos.MenuItemDto;
import vn.thanhtinh.restaurant.dto.MenuDtos.MenuStatusRequest;
import vn.thanhtinh.restaurant.dto.MenuDtos.MenuUpsertRequest;
import vn.thanhtinh.restaurant.service.MenuService;

import java.util.List;

@RestController
@RequestMapping("/api/menu-items")
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/public")
    public List<MenuItemDto> listPublic() {
        return menuService.listPublic();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<MenuItemDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status
    ) {
        return menuService.list(keyword, category, status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public MenuItemDto create(@RequestBody MenuUpsertRequest req) {
        return menuService.create(req);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MenuItemDto update(@PathVariable Long id, @RequestBody MenuUpsertRequest req) {
        return menuService.update(id, req);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public MenuItemDto setStatus(@PathVariable Long id, @RequestBody MenuStatusRequest req) {
        return menuService.setStatus(id, req.status());
    }
}
