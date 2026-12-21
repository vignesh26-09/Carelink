package com.learning.carelink.storage.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.storage.application.PatientDocumentService;
import com.learning.carelink.storage.application.PatientDocumentService.*;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/patient/documents")
@PreAuthorize("hasRole('PATIENT')")
@RequiredArgsConstructor
public class PatientDocumentController {
    private final PatientDocumentService documents;

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="List")
    public PageResponse<Document> list(@AuthenticationPrincipal AccountUserDetails user,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return documents.list(user.getAccount().getId(),page,size);
    }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Upload")
    public Document upload(@AuthenticationPrincipal AccountUserDetails user,@RequestParam Kind kind,
        @RequestParam("file") MultipartFile file) throws IOException {
        return documents.upload(user.getAccount().getId(),kind,file.getBytes());
    }
    @GetMapping("/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Download")
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> download(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        var document=documents.download(user.getAccount().getId(),id);
        String extension=switch(document.contentType()) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> "";
        };
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(document.contentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename("carelink-document"+extension).build().toString())
            .contentLength(document.size()).body(output->{try(var input=document.stream()){input.transferTo(output);}});
    }
    @GetMapping(value="/{id}/thumbnail",produces=MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> thumbnail(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        var document=documents.thumbnail(user.getAccount().getId(),id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).contentLength(document.size())
            .body(output->{try(var input=document.stream()){input.transferTo(output);}});
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Delete")
    public void delete(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        documents.delete(user.getAccount().getId(),id);
    }
}
