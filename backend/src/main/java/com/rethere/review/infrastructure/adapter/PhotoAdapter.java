package com.rethere.review.infrastructure.adapter;

import com.rethere.global.domain.InvalidValueException;
import com.rethere.photo.PhotoCleaner;
import com.rethere.photo.PhotoStorage;
import com.rethere.review.application.port.PhotoPort;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 사진 도구(photo)를 부른다. */
@Component
class PhotoAdapter implements PhotoPort {

    private final PhotoStorage storage;

    PhotoAdapter(PhotoStorage storage) {
        this.storage = storage;
    }

    @Override
    public UUID save(byte[] original) {
        return storage.save(clean(original));
    }

    private static byte[] clean(byte[] original) {
        try {
            return PhotoCleaner.toJpeg(original);
        } catch (IllegalArgumentException e) {
            throw new InvalidValueException("올릴 수 없는 사진이다");
        }
    }

    @Override
    public Optional<byte[]> read(UUID file) {
        return storage.read(file);
    }

    @Override
    public void delete(UUID file) {
        storage.delete(file);
    }

    @Override
    public void deleteAfterCommit(Collection<UUID> files) {
        storage.deleteAfterCommit(files);
    }
}
