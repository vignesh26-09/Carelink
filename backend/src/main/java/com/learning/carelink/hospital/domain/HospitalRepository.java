package com.learning.carelink.hospital.domain;

import com.learning.carelink.hospital.domain.Hospital;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepository extends JpaRepository<Hospital, String> {
    boolean existsByIdAndStatus(String id,String status);
    org.springframework.data.domain.Page<Hospital> findByStatusOrderByNameAsc(String status,org.springframework.data.domain.Pageable pageable);
}
