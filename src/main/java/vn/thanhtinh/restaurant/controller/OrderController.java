package vn.thanhtinh.restaurant.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.OrderDtos.*;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.service.OrderService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/floor")
    public List<FloorTableDto> getFloor() {
        return orderService.getFloor();
    }

    @GetMapping("/tables/{tableId}")
    public TableDetailDto getTableDetail(@PathVariable Long tableId) {
        return orderService.getTableDetail(tableId);
    }

    @PostMapping("/walk-in")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderViewDto openWalkIn(
            @RequestBody OpenWalkInRequest req,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return orderService.openWalkIn(req.tableId(), req.guests(), user.fullName());
    }

    @PostMapping("/{orderId}/items")
    public OrderViewDto addItem(@PathVariable Long orderId, @RequestBody AddOrderItemRequest req) {
        return orderService.addItem(orderId, req.menuItemId(), req.quantity());
    }

    @PatchMapping("/{orderId}/items/{itemId}")
    public OrderViewDto updateItem(
            @PathVariable Long orderId,
            @PathVariable Long itemId,
            @RequestBody UpdateOrderItemRequest req
    ) {
        return orderService.updateItem(orderId, itemId, req.quantity());
    }

    @PostMapping("/{orderId}/close-empty")
    public Map<String, Boolean> closeEmpty(
            @PathVariable Long orderId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        orderService.closeEmpty(orderId, user.fullName());
        return Map.of("ok", true);
    }
}
