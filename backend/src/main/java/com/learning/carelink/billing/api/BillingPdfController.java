package com.learning.carelink.billing.api;

import com.learning.carelink.billing.application.BillingPdfService;
import com.learning.carelink.common.security.AccountUserDetails;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/api/v1/appointments/{id}")
@PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
public class BillingPdfController {
    private final BillingPdfService pdf;
    @GetMapping(value="/invoice.pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> invoice(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {return download(pdf.invoice(user.getAccount(),id,false),"invoice.pdf");}
    @GetMapping(value="/receipt.pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> receipt(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {return download(pdf.invoice(user.getAccount(),id,true),"receipt.pdf");}
    @GetMapping(value="/prescription.pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> prescription(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {return download(pdf.prescription(user.getAccount(),id),"prescription.pdf");}
    private static ResponseEntity<byte[]> download(byte[] body,String name) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(name).build().toString()).body(body);
    }
}
