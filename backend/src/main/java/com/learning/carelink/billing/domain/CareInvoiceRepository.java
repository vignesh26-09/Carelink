package com.learning.carelink.billing.domain;
import com.learning.carelink.billing.domain.CareInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CareInvoiceRepository extends JpaRepository<CareInvoice, Long> {}
