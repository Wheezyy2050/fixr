package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.storage.DocumentStorageService;
import io.reflectoring.demo.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class VerificationService {

    private static final int MAX_DOCUMENTS = 3;

    private final VerificationRepository requests;
    private final ProviderProfileRepository profiles;
    private final DocumentStorageService documents;

    public VerificationService(VerificationRepository requests,
                               ProviderProfileRepository profiles,
                               DocumentStorageService documents) {
        this.requests = requests;
        this.profiles = profiles;
        this.documents = documents;
    }

    @Transactional
    public VerificationRequest submit(User providerUser, List<MultipartFile> files) {
        ProviderProfile profile = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create your provider profile first"));

        if (profile.isVerified()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already verified");
        }
        if (requests.existsByProviderAndStatus(profile, VerificationStatus.PENDING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a request under review");
        }
        if (files.isEmpty() || files.size() > MAX_DOCUMENTS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send 1 to 3 documents");
        }

        VerificationRequest request = new VerificationRequest();
        request.setProvider(profile);
        request.getDocuments().addAll(documents.storeAll(files));
        return requests.save(request);
    }

    @Transactional(readOnly = true)
    public Optional<VerificationRequest> latestFor(User providerUser) {
        return profiles.findByUser(providerUser)
                .flatMap(requests::findFirstByProviderOrderBySubmittedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<VerificationRequest> pending() {
        return requests.findByStatusOrderBySubmittedAtAsc(VerificationStatus.PENDING);
    }

    @Transactional
    public VerificationRequest approve(Long id) {
        VerificationRequest request = pendingRequest(id);
        ProviderProfile provider = request.getProvider();
        provider.setVerified(true);
        profiles.save(provider);
        return finish(request, VerificationStatus.APPROVED, null);
    }

    @Transactional
    public VerificationRequest decline(Long id, String note) {
        return finish(pendingRequest(id), VerificationStatus.DECLINED, note.trim());
    }

    @Transactional(readOnly = true)
    public Path documentPath(Long id, String filename) {
        VerificationRequest request = requests.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        if (!request.getDocuments().contains(filename)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
        }
        return documents.path(filename);
    }

    private VerificationRequest pendingRequest(Long id) {
        VerificationRequest request = requests.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        if (request.getStatus() != VerificationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Request already reviewed");
        }
        return request;
    }

    /** Records the decision and deletes the documents. */
    private VerificationRequest finish(VerificationRequest request, VerificationStatus status, String note) {
        documents.deleteAll(request.getDocuments());
        request.getDocuments().clear();
        request.setStatus(status);
        request.setReviewerNote(note);
        request.setReviewedAt(Instant.now());
        return requests.save(request);
    }
}
