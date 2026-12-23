package com.rentora.inspection;

import com.rentora.audit.AuditLog;
import com.rentora.common.web.ApiException;
import com.rentora.inspection.InspectionViews.PhotoView;
import com.rentora.storage.PhotoRecords;
import com.rentora.storage.PhotoStorage;
import com.rentora.storage.PhotoUploads;
import com.rentora.storage.SignedPhotoLinks;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores inspection photos as evidence. The server computes the SHA-256 over the exact bytes it stores and
 * records its own receive time, so neither can be faked by the uploader.
 */
@Service
public class PhotoService {

    private static final Logger log = LoggerFactory.getLogger(PhotoService.class);

    static final int MAX_PHOTOS_PER_ITEM = 12;

    private final InspectionService inspections;
    private final InspectionPhotoRepository photos;
    private final InspectionMapper mapper;
    private final PhotoStorage storage;
    private final SignedPhotoLinks links;
    private final AuditLog audit;
    private final Clock clock;
    private final PhotoUploads uploads;
    private final List<PhotoRecords> records;

    public PhotoService(InspectionService inspections, InspectionPhotoRepository photos, InspectionMapper mapper,
            PhotoStorage storage, SignedPhotoLinks links, AuditLog audit, Clock clock, PhotoUploads uploads,
            List<PhotoRecords> records) {
        this.uploads = uploads;
        this.records = records;
        this.inspections = inspections;
        this.photos = photos;
        this.mapper = mapper;
        this.storage = storage;
        this.links = links;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public PhotoView upload(UUID tenancyId, UUID inspectionId, UUID itemId, UUID userId, MultipartFile file) {
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        // During review, the other side can add photos to back up a dispute; otherwise only while recording.
        PhotoPurpose purpose = inspection.isReviewer(userId) ? PhotoPurpose.DISPUTE : PhotoPurpose.RECORD;
        if (purpose == PhotoPurpose.RECORD) {
            inspection.requireInProgress();
        }
        InspectionItem item = InspectionService.item(inspection, itemId);
        if (item.getPhotos().size() >= MAX_PHOTOS_PER_ITEM) {
            throw new ApiException(HttpStatus.CONFLICT, "Too many photos",
                    "An item can have at most " + MAX_PHOTOS_PER_ITEM + " photos.");
        }

        PhotoUploads.Stored stored = uploads.store("inspections/" + inspection.getId(), file);
        Instant now = clock.instant();
        InspectionPhoto photo = item.addPhoto(new InspectionPhoto(stored.id(), item, userId, stored.key(),
                stored.contentType(), stored.sizeBytes(), stored.sha256(), stored.width(), stored.height(), now, purpose));
        photos.save(photo);
        if (purpose == PhotoPurpose.RECORD) {
            inspection.touch(now);
        }
        return mapper.photo(photo, userId);
    }

    /**
     * Only the uploader may remove a photo: record photos while the inspection is in progress, dispute
     * photos while their reviewer hasn't signed yet.
     */
    @Transactional
    public void delete(UUID tenancyId, UUID inspectionId, UUID itemId, UUID photoId, UUID userId) {
        Inspection inspection = inspections.loadForUpdate(tenancyId, inspectionId, userId);
        InspectionItem item = InspectionService.item(inspection, itemId);
        InspectionPhoto photo = item.findPhoto(photoId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Photo not found", "We couldn't find that photo."));
        boolean reviewersOwnDisputePhoto = photo.getPurpose() == PhotoPurpose.DISPUTE && inspection.isReviewer(userId);
        if (!reviewersOwnDisputePhoto) {
            inspection.requireInProgress();
        }
        if (!photo.getUploadedBy().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not your photo", "Only the person who took a photo can remove it.");
        }
        item.removePhoto(photo);
        if (inspection.getStatus() == InspectionStatus.IN_PROGRESS) {
            inspection.touch(clock.instant());
        }
        audit.record(tenancyId, userId, "INSPECTION_PHOTO_REMOVED", "%s removed a photo of “%s” in %s (fingerprint %s…)"
                .formatted(inspections.name(userId), item.getName(), item.getRoomName(), photo.getSha256().substring(0, 12)));
        String key = photo.getStorageKey();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    storage.delete(key);
                } catch (RuntimeException e) {
                    log.warn("Could not delete stored photo {}", key, e);
                }
            }
        });
    }

    /** Serves a photo (of any feature) for a signed, unexpired link. Anything else gets a plain 404. */
    @Transactional(readOnly = true)
    public StoredPhoto open(UUID photoId, long expires, String signature) {
        if (!links.isValid(photoId, expires, signature)) {
            throw notFound();
        }
        PhotoRecords.PhotoRecord photo = records.stream()
                .map(r -> r.find(photoId))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(PhotoService::notFound);
        try {
            return new StoredPhoto(storage.open(photo.storageKey()), photo.contentType(), photo.sizeBytes(), photo.sha256());
        } catch (PhotoStorage.StoredObjectNotFoundException e) {
            log.error("Photo {} is in the database but missing from storage", photoId);
            throw notFound();
        }
    }

    public record StoredPhoto(InputStream content, String contentType, long sizeBytes, String sha256) {}

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Photo not found", "This photo link is invalid or has expired.");
    }
}
