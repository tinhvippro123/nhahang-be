package vn.thanhtinh.restaurant.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.TableDtos.TableAdminDto;
import vn.thanhtinh.restaurant.dto.TableDtos.TableUpsertRequest;
import vn.thanhtinh.restaurant.entity.DiningTable;
import vn.thanhtinh.restaurant.entity.Order;
import vn.thanhtinh.restaurant.entity.Reservation;
import vn.thanhtinh.restaurant.exception.ConflictException;
import vn.thanhtinh.restaurant.exception.NotFoundException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.DiningTableRepository;
import vn.thanhtinh.restaurant.repository.OrderRepository;
import vn.thanhtinh.restaurant.repository.ReservationRepository;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TableService {

    private final DiningTableRepository tableRepository;
    private final ReservationRepository reservationRepository;
    private final OrderRepository orderRepository;

    public TableService(
            DiningTableRepository tableRepository,
            ReservationRepository reservationRepository,
            OrderRepository orderRepository
    ) {
        this.tableRepository = tableRepository;
        this.reservationRepository = reservationRepository;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<TableAdminDto> list(String keyword, String area, String status) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        Instant now = Instant.now();

        Map<Long, Long> upcomingCounts = reservationRepository
                .findAllUpcoming(BusinessRules.OCCUPYING_RESERVATION_STATUSES, now)
                .stream()
                .collect(Collectors.groupingBy(Reservation::getTableId, Collectors.counting()));

        Set<Long> inServiceTableIds = orderRepository
                .findByStatusIn(BusinessRules.ACTIVE_ORDER_STATUSES)
                .stream()
                .map(Order::getTableId)
                .collect(Collectors.toSet());

        return tableRepository.findAllByOrderByCodeAsc().stream()
                .filter(t -> kw.isEmpty()
                        || t.getCode().toLowerCase(Locale.ROOT).contains(kw)
                        || t.getNote().toLowerCase(Locale.ROOT).contains(kw))
                .filter(t -> area == null || area.isBlank() || t.getArea().equals(area))
                .filter(t -> status == null || status.isBlank() || t.getStatus().equals(status))
                .map(t -> toDto(t, upcomingCounts.getOrDefault(t.getId(), 0L), inServiceTableIds.contains(t.getId())))
                .toList();
    }

    @Transactional
    public TableAdminDto create(TableUpsertRequest req) {
        ValidatedTable data = validate(req, null);
        DiningTable table = new DiningTable();
        table.setCode(data.code());
        table.setArea(data.area());
        table.setCapacity(data.capacity());
        table.setNote(data.note());
        table.setStatus("INACTIVE".equals(req.status()) ? "INACTIVE" : "ACTIVE");
        table.setCreatedAt(Instant.now());
        DiningTable saved = tableRepository.save(table);
        return toDto(saved, 0L, false);
    }

    @Transactional
    public TableAdminDto update(Long id, TableUpsertRequest req) {
        DiningTable table = tableRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));
        ValidatedTable data = validate(req, id);

        List<Reservation> upcoming = reservationRepository.findUpcomingByTableId(
                id, BusinessRules.OCCUPYING_RESERVATION_STATUSES, Instant.now());
        long tooBig = upcoming.stream().filter(r -> r.getPartySize() > data.capacity()).count();
        if (tooBig > 0) {
            throw new ConflictException("Có " + tooBig + " đặt bàn sắp tới vượt quá sức chứa mới (" + data.capacity() + " khách).");
        }

        table.setCode(data.code());
        table.setArea(data.area());
        table.setCapacity(data.capacity());
        table.setNote(data.note());
        DiningTable saved = tableRepository.save(table);
        boolean inService = orderRepository.existsByTableIdAndStatusIn(id, BusinessRules.ACTIVE_ORDER_STATUSES);
        return toDto(saved, upcoming.size(), inService);
    }

    @Transactional
    public TableAdminDto setStatus(Long id, String status) {
        DiningTable table = tableRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));
        if (!"ACTIVE".equals(status) && !"INACTIVE".equals(status)) {
            throw new ValidationException("Trạng thái không hợp lệ.");
        }

        List<Reservation> upcoming = reservationRepository.findUpcomingByTableId(
                id, BusinessRules.OCCUPYING_RESERVATION_STATUSES, Instant.now());
        boolean inService = orderRepository.existsByTableIdAndStatusIn(id, BusinessRules.ACTIVE_ORDER_STATUSES);

        if ("INACTIVE".equals(status)) {
            if (inService) {
                throw new ConflictException("Bàn " + table.getCode() + " đang phục vụ khách, chưa thể ngừng hoạt động.");
            }
            if (!upcoming.isEmpty()) {
                throw new ConflictException("Bàn " + table.getCode() + " còn " + upcoming.size() + " đặt bàn sắp tới. Hãy chuyển hoặc hủy các đặt bàn này trước.");
            }
        }
        table.setStatus(status);
        DiningTable saved = tableRepository.save(table);
        return toDto(saved, upcoming.size(), inService);
    }

    private ValidatedTable validate(TableUpsertRequest req, Long excludeId) {
        String code = req.code() == null ? "" : req.code().trim().toUpperCase(Locale.ROOT);
        if (!BusinessRules.TABLE_CODE_PATTERN.matcher(code).matches()) {
            throw new ValidationException("Mã bàn gồm 1–2 chữ cái và 2 chữ số, ví dụ: B01, V01.");
        }
        boolean duplicate = excludeId == null
                ? tableRepository.existsByCodeIgnoreCase(code)
                : tableRepository.existsByCodeIgnoreCaseAndIdNot(code, excludeId);
        if (duplicate) {
            throw new ConflictException("Mã bàn " + code + " đã tồn tại.");
        }
        if (req.capacity() == null || req.capacity() < 1 || req.capacity() > BusinessRules.MAX_PARTY_SIZE) {
            throw new ValidationException("Sức chứa phải là số nguyên từ 1 đến " + BusinessRules.MAX_PARTY_SIZE + ".");
        }
        if (req.area() == null || !BusinessRules.TABLE_AREAS.contains(req.area())) {
            throw new ValidationException("Khu vực không hợp lệ.");
        }
        String note = req.note() == null ? "" : req.note().trim();
        if (note.length() > 200) note = note.substring(0, 200);
        return new ValidatedTable(code, req.area(), req.capacity(), note);
    }

    private static TableAdminDto toDto(DiningTable t, long upcoming, boolean inService) {
        return new TableAdminDto(
                t.getId(), t.getCode(), t.getArea(), t.getCapacity(),
                t.getStatus(), t.getNote(), t.getCreatedAt(), upcoming, inService
        );
    }

    private record ValidatedTable(String code, String area, int capacity, String note) {}
}
