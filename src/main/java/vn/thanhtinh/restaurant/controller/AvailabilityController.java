package vn.thanhtinh.restaurant.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.thanhtinh.restaurant.dto.ReservationDtos.AvailabilityResponse;
import vn.thanhtinh.restaurant.exception.UnauthorizedException;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.service.ReservationService;

@RestController
@RequestMapping("/api/tables")
public class AvailabilityController {

    private final ReservationService reservationService;

    public AvailabilityController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @GetMapping("/availability")
    public AvailabilityResponse search(
            @RequestParam String date,
            @RequestParam String time,
            @RequestParam Integer partySize,
            @RequestParam(defaultValue = "false") boolean staff,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        if (staff && user == null) {
            throw new UnauthorizedException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.");
        }
        return reservationService.searchAvailability(date, time, partySize, staff);
    }
}
