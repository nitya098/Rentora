package com.rentora.inspection;

import com.rentora.storage.PhotoRecords;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class InspectionPhotoRecords implements PhotoRecords {

    private final InspectionPhotoRepository photos;

    InspectionPhotoRecords(InspectionPhotoRepository photos) {
        this.photos = photos;
    }

    @Override
    public Optional<PhotoRecord> find(UUID photoId) {
        return photos.findById(photoId)
                .map(p -> new PhotoRecord(p.getStorageKey(), p.getContentType(), p.getSizeBytes(), p.getSha256()));
    }
}
