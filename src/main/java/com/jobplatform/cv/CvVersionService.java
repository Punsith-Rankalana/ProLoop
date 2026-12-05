package com.jobplatform.cv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.CvContent;
import com.jobplatform.model.CvVersion;
import com.jobplatform.dto.response.CvVersionResponse;
import com.jobplatform.model.CvExtraction;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.CvVersionRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.service.FileStorageService;
import com.jobplatform.storage.CvFileRules;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Creates and lists CV versions. Versions are only ever inserted: there is no update and no delete here, so the CV an
 * application points at can never change. Identical content never creates a duplicate version.
 */
@Service
@RequiredArgsConstructor
public class CvVersionService {

    private final CvVersionRepository versions;
    private final SeekerProfileRepository profiles;
    private final FileStorageService storage;
    private final CvExtractionService extraction;
    private final CvExtractionRepository extractionRepository;
    private final ObjectMapper mapper;

    public List<CvVersion> list(String seekerId) {
        return versions.findBySeekerIdOrderByVersionDesc(seekerId);
    }

    public CvVersion requireOwn(String seekerId, String versionId) {
        return versions.findById(versionId)
                .filter(v -> seekerId.equals(v.getSeekerId()))
                .orElseThrow(() -> new ResourceNotFoundException("CV not found"));
    }

    /** Snapshot of the profile's skills, work history, projects and coursework. */
    public CvVersion createFromProfile(String seekerId, String label, String summary) {
        SeekerProfile profile = profiles.findByUserId(seekerId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));
        return createFromProfile(seekerId, profile, label, summary);
    }

    CvVersion createFromProfile(String seekerId, SeekerProfile profile, String label, String summary) {
        CvContent content = CvContent.builder()
                .summary(summary == null || summary.isBlank() ? null : summary.trim())
                .skills(copy(profile.getSkills()))
                .experience(copy(profile.getExperience()))
                .projects(copy(profile.getProjects()))
                .coursework(copy(profile.getCoursework()))
                .githubLink(profile.getGithubLink())
                .build();
        String hash = sha256(json(content));
        String name = label == null || label.isBlank() ? "CV from profile, " + LocalDate.now() : label.trim();
        return insert(seekerId, CvVersion.builder().seekerId(seekerId).source(CvVersion.BUILDER).label(name)
                .contentHash(hash).content(content).build());
    }

    public CvVersion addUpload(String seekerId, MultipartFile file) {
        if (file == null || file.isEmpty()) throw new InvalidRequestException("Choose a file to upload");
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidRequestException("The file could not be read");
        }
        String hash = sha256(bytes);
        Optional<CvVersion> same = versions.findBySeekerIdAndContentHash(seekerId, hash);
        if (same.isPresent()) {
            return same.get(); // the same file again: reuse the version and its cached reading
        }
        String key = storage.storePrivateCv(file); // validates type and content, stores privately
        String display = CvFileRules.sanitizeDisplayName(file.getOriginalFilename());
        return insert(seekerId, CvVersion.builder().seekerId(seekerId).source(CvVersion.UPLOAD).label(display)
                .contentHash(hash).fileKey(key).originalName(display).build());
    }

    /**
     * The CV for an application. An explicit choice must belong to the seeker. With no choice: if the seeker already has
     * CVs they must pick one; if they have none, their profile is snapshotted so the evidence is still fixed.
     */
    public CvVersion resolveForApplication(String seekerId, String requestedVersionId, SeekerProfile profile) {
        if (requestedVersionId != null && !requestedVersionId.isBlank()) {
            return requireOwn(seekerId, requestedVersionId);
        }
        if (versions.countBySeekerId(seekerId) > 0) {
            throw new InvalidRequestException("Choose which CV to submit with this application");
        }
        return createFromProfile(seekerId, profile, "CV from profile, " + LocalDate.now(), null);
    }

    /** API view of a version with the state of its reading. Content is included only when asked for. */
    public CvVersionResponse describe(CvVersion v, boolean withContent) {
        CvExtraction ex = extractionRepository.findByCvVersionId(v.getId()).orElse(null);
        CvContent content = null;
        if (withContent) content = ex != null && ex.getContent() != null ? ex.getContent() : v.getContent();
        return new CvVersionResponse(v.getId(), v.getVersion(), v.getSource(), v.getLabel(), v.getOriginalName(), v.getCreatedAt(),
                ex == null ? CvExtraction.PENDING : ex.getStatus(), ex != null && ex.isReadable(), ex != null && ex.isEnriched(),
                ex == null || ex.getUncertainFields() == null ? List.of() : ex.getUncertainFields(), content);
    }

    // ── internals ────────────────────────────────────────────────────────────

    private CvVersion insert(String seekerId, CvVersion draft) {
        Optional<CvVersion> existing = versions.findBySeekerIdAndContentHash(seekerId, draft.getContentHash());
        if (existing.isPresent()) {
            extraction.ensureExtraction(existing.get());
            return existing.get();
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            int next = versions.findFirstBySeekerIdOrderByVersionDesc(seekerId).map(v -> v.getVersion() + 1).orElse(1);
            draft.setId(null);
            draft.setVersion(next);
            try {
                CvVersion saved = versions.save(draft);
                extraction.ensureExtraction(saved);
                return saved;
            } catch (DuplicateKeyException e) {
                Optional<CvVersion> raced = versions.findBySeekerIdAndContentHash(seekerId, draft.getContentHash());
                if (raced.isPresent()) return raced.get();
            }
        }
        throw new IllegalStateException("Could not allocate a CV version number");
    }

    private static <T> List<T> copy(List<T> in) {
        return in == null ? new ArrayList<>() : new ArrayList<>(in);
    }

    private String json(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sha256(String s) {
        return sha256(s.getBytes(StandardCharsets.UTF_8));
    }

    static String sha256(byte[] data) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
