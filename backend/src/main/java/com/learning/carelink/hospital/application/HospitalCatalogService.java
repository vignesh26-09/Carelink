package com.learning.carelink.hospital.application;

import com.learning.carelink.hospital.domain.HospitalRepository;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HospitalCatalogService {
    private final HospitalRepository repository;

    public boolean existsById(String id) { return repository.existsByIdAndStatus(id,"ACTIVE"); }
}
