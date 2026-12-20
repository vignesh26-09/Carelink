package com.learning.carelink.repository;

import com.learning.carelink.entity.Hospital;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepository extends JpaRepository<Hospital, String> {
    List<Hospital> findAllByOrderByNameAsc();
}
