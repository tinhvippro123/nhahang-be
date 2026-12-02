package vn.thanhtinh.restaurant.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.InvoiceDtos.InvoiceViewDto;
import vn.thanhtinh.restaurant.dto.InvoiceDtos.PayInvoiceRequest;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.service.InvoiceService;

import java.util.List;

@RestController
@RequestMapping("/api/invoices")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping("/from-order/{orderId}")
    public InvoiceViewDto createFromOrder(
            @PathVariable Long orderId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return invoiceService.createFromOrder(orderId, user.fullName());
    }

    @GetMapping
    public List<InvoiceViewDto> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String keyword
    ) {
        return invoiceService.list(status, from, to, keyword);
    }

    @GetMapping("/{id}")
    public InvoiceViewDto get(@PathVariable Long id) {
        return invoiceService.get(id);
    }

    @PostMapping("/{id}/pay")
    public InvoiceViewDto pay(
            @PathVariable Long id,
            @RequestBody PayInvoiceRequest req,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return invoiceService.pay(id, req, user.fullName());
    }
}
