package vn.thanhtinh.restaurant.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.ReservationDtos.*;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.service.ReservationService;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    // Khách hàng đặt bàn trực tuyến (không cần đăng nhập)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PublicReservationDto createOnline(@RequestBody CreateReservationRequest req) {
        return reservationService.create(req, false, "Khách hàng");
    }

    // Nhân viên tạo đặt bàn qua điện thoại
    @PostMapping("/staff")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public PublicReservationDto createByStaff(
            @RequestBody CreateReservationRequest req,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return reservationService.create(req, true, user.fullName());
    }

    @GetMapping("/lookup")
    public PublicReservationDto lookup(@RequestParam String code, @RequestParam String phone) {
        return reservationService.lookup(code, phone);
    }

    @PostMapping("/lookup/cancel")
    public PublicReservationDto cancelByCustomer(@RequestBody CustomerCancelRequest req) {
        return reservationService.cancelByCustomer(req.code(), req.phone());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ReservationListResponse list(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword
    ) {
        return reservationService.list(date, status, keyword);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public AdminReservationDto confirm(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        return reservationService.confirm(id, user.fullName());
    }

    @PostMapping("/{id}/check-in")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public AdminReservationDto checkIn(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        return reservationService.checkIn(id, user.fullName());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public AdminReservationDto cancel(
            @PathVariable Long id,
            @RequestBody(required = false) CancelRequest req,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return reservationService.cancel(id, req != null ? req.reason() : "", user.fullName());
    }

    @PostMapping("/{id}/no-show")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public AdminReservationDto markNoShow(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        return reservationService.markNoShow(id, user.fullName());
    }
}
