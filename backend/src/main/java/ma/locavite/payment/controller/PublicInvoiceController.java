package ma.locavite.payment.controller;

import ma.locavite.payment.service.InvoiceDownloadLinkService;
import ma.locavite.payment.service.InvoiceService;
import ma.locavite.reservation.domain.ContractLanguage;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/public/invoices")
public class PublicInvoiceController {

    private final InvoiceDownloadLinkService linkService;
    private final InvoiceService invoiceService;

    public PublicInvoiceController(InvoiceDownloadLinkService linkService, InvoiceService invoiceService) {
        this.linkService = linkService;
        this.invoiceService = invoiceService;
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<byte[]> download(
            @PathVariable Long paymentId,
            @RequestParam long expires,
            @RequestParam String token,
            @RequestParam(defaultValue = "FR") String language) {
        if (!linkService.isValid(paymentId, expires, token)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Lien de facture invalide ou expiré");
        }
        ContractLanguage contractLanguage = ContractLanguage.from(language);
        byte[] pdf = invoiceService.downloadInvoicePdfForPublicLink(paymentId, contractLanguage);
        String filename = invoiceService.getInvoiceFilename(paymentId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }
}
