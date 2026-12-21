package com.learning.carelink.hospital.application;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.HospitalSummary;
import com.learning.carelink.hospital.domain.Hospital;
import com.learning.carelink.hospital.domain.HospitalRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HospitalService {
    private final HospitalRepository hospitals;
    private final ApiViewMapper mapper;

    @org.springframework.cache.annotation.Cacheable(cacheNames="legacyHospitals",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public List<HospitalSummary> list(int page,int size) {
        return hospitals.findByStatusOrderByNameAsc("ACTIVE",com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id"))).map(mapper::hospital).getContent();
    }
    public HospitalSummary add(String name,String place,String focus) {
        return mapper.hospital(hospitals.save(new Hospital(UUID.randomUUID().toString(),name.strip(),place.strip(),focus.strip())));
    }
}
