package com.learning.carelink.controller;

import com.learning.carelink.entity.Hospital;
import com.learning.carelink.repository.HospitalRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hospitals")
@RequiredArgsConstructor
public class HospitalController {
    private final HospitalRepository hospitals;

    @GetMapping
    public List<Hospital> list() {
        return hospitals.findAllByOrderByNameAsc();
    }

    @PostMapping
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    public Hospital add(@Valid @RequestBody Details record) {
        return hospitals.save(new Hospital(UUID.randomUUID().toString(),
                record.name().strip(), record.place().strip(), record.focus().strip()));
    }

    public record Details(@NotBlank @Size(max = 120) String name,
                          @NotBlank @Size(max = 120) String place,
                          @NotBlank @Size(max = 120) String focus) {}
}
