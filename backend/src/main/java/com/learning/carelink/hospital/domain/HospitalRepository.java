package com.learning.carelink.hospital.domain;

import com.learning.carelink.hospital.domain.Hospital;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepository extends JpaRepository<Hospital, String> {
    org.springframework.data.domain.Page<Hospital> findAllByOrderByNameAsc(org.springframework.data.domain.Pageable pageable);
}
