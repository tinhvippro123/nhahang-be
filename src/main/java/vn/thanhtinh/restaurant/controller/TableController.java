package vn.thanhtinh.restaurant.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.TableDtos.TableAdminDto;
import vn.thanhtinh.restaurant.dto.TableDtos.TableStatusRequest;
import vn.thanhtinh.restaurant.dto.TableDtos.TableUpsertRequest;
import vn.thanhtinh.restaurant.service.TableService;

import java.util.List;

@RestController
@RequestMapping("/api/tables")
public class TableController {

    private final TableService tableService;

    public TableController(TableService tableService) {
        this.tableService = tableService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<TableAdminDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String status
    ) {
        return tableService.list(keyword, area, status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public TableAdminDto create(@RequestBody TableUpsertRequest req) {
        return tableService.create(req);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public TableAdminDto update(@PathVariable Long id, @RequestBody TableUpsertRequest req) {
        return tableService.update(id, req);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public TableAdminDto setStatus(@PathVariable Long id, @RequestBody TableStatusRequest req) {
        return tableService.setStatus(id, req.status());
    }
}
