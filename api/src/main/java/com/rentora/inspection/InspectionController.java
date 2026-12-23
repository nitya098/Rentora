package com.rentora.inspection;

import com.rentora.common.web.CurrentUser;
import com.rentora.inspection.InspectionViews.AddItemRequest;
import com.rentora.inspection.InspectionViews.AmendRequest;
import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.InspectionSummary;
import com.rentora.inspection.InspectionViews.ItemView;
import com.rentora.inspection.InspectionViews.PhotoView;
import com.rentora.inspection.InspectionViews.ReviewRequest;
import com.rentora.inspection.InspectionViews.StartRequest;
import com.rentora.inspection.InspectionViews.UpdateItemRequest;
import com.rentora.inspection.InspectionViews.VerificationView;
import com.rentora.rent.RentController;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/inspections")
public class InspectionController {

    private final InspectionService inspections;
    private final PhotoService photos;
    private final SignoffService signoffs;
    private final InspectionReportService reports;

    public InspectionController(InspectionService inspections, PhotoService photos, SignoffService signoffs,
            InspectionReportService reports) {
        this.inspections = inspections;
        this.photos = photos;
        this.signoffs = signoffs;
        this.reports = reports;
    }

    @GetMapping
    public List<InspectionSummary> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return inspections.list(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionDetail start(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody StartRequest request) {
        return inspections.start(tenancyId, CurrentUser.id(jwt), request.type());
    }

    @GetMapping("/{inspectionId}")
    public InspectionDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return inspections.get(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @PatchMapping("/{inspectionId}/items/{itemId}")
    public ItemView updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @PathVariable UUID itemId, @Valid @RequestBody UpdateItemRequest request) {
        return inspections.updateItem(tenancyId, inspectionId, itemId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/{inspectionId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionDetail addItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @Valid @RequestBody AddItemRequest request) {
        return inspections.addItem(tenancyId, inspectionId, CurrentUser.id(jwt), request);
    }

    @PostMapping(path = "/{inspectionId}/items/{itemId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoView uploadPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @PathVariable UUID itemId, @RequestPart("file") MultipartFile file) {
        return photos.upload(tenancyId, inspectionId, itemId, CurrentUser.id(jwt), file);
    }

    @DeleteMapping("/{inspectionId}/items/{itemId}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @PathVariable UUID itemId, @PathVariable UUID photoId) {
        photos.delete(tenancyId, inspectionId, itemId, photoId, CurrentUser.id(jwt));
    }

    @PostMapping("/{inspectionId}/complete")
    public InspectionDetail complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return inspections.complete(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @PutMapping("/{inspectionId}/items/{itemId}/review")
    public InspectionDetail review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @PathVariable UUID itemId, @Valid @RequestBody ReviewRequest request) {
        return signoffs.review(tenancyId, inspectionId, itemId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/{inspectionId}/review/accept-remaining")
    public InspectionDetail acceptRemaining(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return signoffs.acceptRemaining(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @PostMapping("/{inspectionId}/sign")
    public InspectionDetail sign(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return signoffs.sign(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @PostMapping("/{inspectionId}/finalize")
    public InspectionDetail finalizeReview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return signoffs.finalizeReview(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @PostMapping("/{inspectionId}/amendments")
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionDetail amend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId, @Valid @RequestBody AmendRequest request) {
        return signoffs.amend(tenancyId, inspectionId, CurrentUser.id(jwt), request.itemId(), request.text());
    }

    @GetMapping("/{inspectionId}/verify")
    public VerificationView verify(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return signoffs.verify(tenancyId, inspectionId, CurrentUser.id(jwt));
    }

    @GetMapping(path = "/{inspectionId}/report.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        InspectionReportService.Report report = reports.generate(tenancyId, inspectionId, CurrentUser.id(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.filename()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header(RentController.DOCUMENT_CODE, report.code())
                .body(report.bytes());
    }

    @PostMapping("/{inspectionId}/reopen")
    public InspectionDetail reopen(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID inspectionId) {
        return inspections.reopen(tenancyId, inspectionId, CurrentUser.id(jwt));
    }
}
