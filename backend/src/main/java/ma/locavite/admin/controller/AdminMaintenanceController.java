package ma.locavite.admin.controller;

import jakarta.validation.Valid;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.domain.MaintenanceType;
import ma.locavite.vehicle.dto.MaintenanceRequest;
import ma.locavite.vehicle.dto.MaintenanceResponse;
import ma.locavite.vehicle.service.MaintenanceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/maintenances")
@PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
public class AdminMaintenanceController {
    private final MaintenanceService maintenanceService;

    public AdminMaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceResponse create(@Valid @RequestBody MaintenanceRequest request) {
        return maintenanceService.create(request);
    }

    @GetMapping
    public Page<MaintenanceResponse> list(
            @RequestParam(required = false) Long vehicleId,
            @RequestParam(required = false) MaintenanceType type,
            @RequestParam(required = false) MaintenanceStatus statut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @PageableDefault(size = 20, sort = "dateDebut", direction = Sort.Direction.DESC) Pageable pageable) {
        return maintenanceService.list(vehicleId, type, statut, dateDebut, dateFin, pageable);
    }

    @GetMapping("/{id}")
    public MaintenanceResponse get(@PathVariable Long id) {
        return maintenanceService.get(id);
    }

    @PutMapping("/{id}")
    public MaintenanceResponse update(@PathVariable Long id, @Valid @RequestBody MaintenanceRequest request) {
        return maintenanceService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        maintenanceService.delete(id);
    }

    @PutMapping("/{id}/complete")
    public MaintenanceResponse complete(@PathVariable Long id) {
        return maintenanceService.complete(id);
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MaintenanceResponse uploadDocument(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return maintenanceService.uploadDocument(id, file);
    }

    @GetMapping("/{id}/documents/{index}")
    public java.util.Map<String, String> getDocumentUrl(@PathVariable Long id, @PathVariable int index) {
        return java.util.Map.of("url", maintenanceService.getDocumentUrl(id, index));
    }
}
