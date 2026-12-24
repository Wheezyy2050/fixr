package io.reflectoring.demo.photo;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.dispute.DisputeRepository;
import io.reflectoring.demo.dispute.DisputeStatus;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.storage.ImageTypes;
import io.reflectoring.demo.storage.PhotoStorageService;
import io.reflectoring.demo.user.AdminAuthority;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Job photo rules: who may upload, view and delete, plus the per-kind limits
 * and the magic-byte checks. Completion photos are optional extras; the
 * existing PIN completion flow does not depend on them.
 */
@Service
public class JobPhotoService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_ISSUE = 3;
    public static final int MAX_COMPLETION = 2;

    /* A job still being worked on may still get problem photos. */
    private static final Set<JobStatus> ACTIVE_STATUSES = EnumSet.of(
            JobStatus.OPEN, JobStatus.QUOTED, JobStatus.BOOKED,
            JobStatus.ON_THE_WAY, JobStatus.IN_PROGRESS);

    private enum Access { FULL, ISSUE_ONLY, NONE }

    public record PhotoContent(String contentType, byte[] data) {
    }

    private final JobPhotoRepository photos;
    private final JobRepository jobs;
    private final BookingRepository bookings;
    private final ProviderProfileRepository profiles;
    private final PhotoStorageService storage;
    private final DisputeRepository disputes;

    public JobPhotoService(JobPhotoRepository photos, JobRepository jobs,
                           BookingRepository bookings, ProviderProfileRepository profiles,
                           PhotoStorageService storage, DisputeRepository disputes) {
        this.photos = photos;
        this.jobs = jobs;
        this.bookings = bookings;
        this.profiles = profiles;
        this.storage = storage;
        this.disputes = disputes;
    }

    @Transactional
    public JobPhotoResponse upload(User me, Long jobId, JobPhotoKind kind, MultipartFile file) {
        /* The job row is locked, so two uploads cannot both pass the count check. */
        Job job = jobs.findByIdForUpdate(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        switch (kind) {
            case ISSUE -> {
                if (!job.getCustomer().getId().equals(me.getId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Only the customer who posted this job can add problem photos");
                }
                if (!ACTIVE_STATUSES.contains(job.getStatus())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This job is closed, so new problem photos cannot be added");
                }
            }
            case COMPLETION -> {
                ProviderProfile profile = profiles.findByUser(me)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "Create a provider profile first"));
                if (!bookings.existsByJobAndProviderAndStatus(job, profile, BookingStatus.ACCEPTED)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Only the tradesperson assigned to this job can add completion photos");
                }
            }
        }

        int max = kind == JobPhotoKind.ISSUE ? MAX_ISSUE : MAX_COMPLETION;
        if (photos.countByJobAndKind(job, kind) >= max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    kind == JobPhotoKind.ISSUE
                            ? "A job can have at most " + MAX_ISSUE + " problem photos"
                            : "A completion can have at most " + MAX_COMPLETION + " photos");
        }

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a photo to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Each photo must be 5 MB or less");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the photo");
        }
        ImageTypes.Detected type = ImageTypes.detect(content);
        if (type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use JPG, PNG or WebP photos");
        }

        String storageKey = storage.save(content, type.extension());
        JobPhoto photo = new JobPhoto();
        photo.setJob(job);
        photo.setUploadedBy(me);
        photo.setKind(kind);
        photo.setStorageKey(storageKey);
        photo.setContentType(type.contentType());
        photo.setSizeBytes(content.length);
        try {
            photo = photos.save(photo);
        } catch (RuntimeException e) {
            storage.delete(storageKey);
            throw e;
        }
        return response(photo, me);
    }

    @Transactional(readOnly = true)
    public List<JobPhotoResponse> list(User me, Long jobId) {
        Job job = findJob(jobId);
        Access access = access(me, job);
        if (access == Access.NONE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You cannot view photos for this job");
        }
        return photos.findByJobOrderByCreatedAtAscIdAsc(job).stream()
                .filter(photo -> access == Access.FULL || photo.getKind() == JobPhotoKind.ISSUE)
                .map(photo -> response(photo, me))
                .toList();
    }

    @Transactional(readOnly = true)
    public PhotoContent content(User me, Long jobId, Long photoId) {
        JobPhoto photo = readable(me, jobId, photoId);
        return new PhotoContent(photo.getContentType(), storage.load(photo.getStorageKey()));
    }

    @Transactional
    public void delete(User me, Long jobId, Long photoId) {
        JobPhoto photo = photos.findByIdAndJob(photoId, findJob(jobId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        if (!photo.getUploadedBy().getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the person who uploaded this photo can delete it");
        }
        photos.delete(photo);
        storage.delete(photo.getStorageKey());
    }

    private JobPhoto readable(User me, Long jobId, Long photoId) {
        Job job = findJob(jobId);
        Access access = access(me, job);
        if (access == Access.NONE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You cannot view photos for this job");
        }
        JobPhoto photo = photos.findByIdAndJob(photoId, job)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        if (access == Access.ISSUE_ONLY && photo.getKind() != JobPhotoKind.ISSUE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You cannot view this photo");
        }
        return photo;
    }

    /*
     * The customer owns the job. The assigned provider (accepted booking) sees
     * everything. Any provider may see ISSUE photos of an OPEN job, matching
     * the open-jobs board. Admins may read photos of a job that has a dispute
     * (open, under review or resolved). Everyone else gets nothing.
     */
    private Access access(User me, Job job) {
        if (job.getCustomer().getId().equals(me.getId())) {
            return Access.FULL;
        }
        if (AdminAuthority.isAdmin(me)
                && disputes.existsByBookingJobAndStatusIn(job,
                        List.of(DisputeStatus.OPEN, DisputeStatus.UNDER_REVIEW, DisputeStatus.RESOLVED))) {
            return Access.FULL;
        }
        if (me.getRole() != Role.PROVIDER) {
            return Access.NONE;
        }
        ProviderProfile profile = profiles.findByUser(me).orElse(null);
        if (profile != null
                && bookings.existsByJobAndProviderAndStatus(job, profile, BookingStatus.ACCEPTED)) {
            return Access.FULL;
        }
        if (job.getStatus() == JobStatus.OPEN) {
            return Access.ISSUE_ONLY;
        }
        return Access.NONE;
    }

    private Job findJob(Long jobId) {
        return jobs.findById(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private JobPhotoResponse response(JobPhoto photo, User me) {
        return new JobPhotoResponse(
                photo.getId(),
                photo.getKind(),
                photo.getContentType(),
                photo.getSizeBytes(),
                photo.getCreatedAt(),
                "/api/jobs/" + photo.getJob().getId() + "/photos/" + photo.getId() + "/content",
                photo.getUploadedBy().getId().equals(me.getId()));
    }
}
