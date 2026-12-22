package com.rentora.repair;

import com.rentora.storage.PhotoRecords;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class RepairPhotoRecords implements PhotoRecords {

    private final RepairPhotoRepository photos;

    RepairPhotoRecords(RepairPhotoRepository photos) {
        this.photos = photos;
    }

    @Override
    public Optional<PhotoRecord> find(UUID photoId) {
        return photos.findById(photoId)
                .map(p -> new PhotoRecord(p.getStorageKey(), p.getContentType(), p.getSizeBytes(), p.getSha256()));
    }
}
