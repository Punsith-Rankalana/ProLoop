package com.jobplatform.cv;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.CvVersion;
import com.jobplatform.model.Experience;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.CvVersionRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CvVersionServiceTest {

    @Mock CvVersionRepository versions;
    @Mock SeekerProfileRepository profiles;
    @Mock FileStorageService storage;
    @Mock CvExtractionService extraction;
    @Mock CvExtractionRepository extractionRepository;
    CvVersionService service;

    final List<CvVersion> db = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new CvVersionService(versions, profiles, storage, extraction, extractionRepository, new ObjectMapper());
        lenient().when(versions.findBySeekerIdAndContentHash(any(), any())).thenAnswer(i ->
                db.stream().filter(v -> v.getSeekerId().equals(i.getArgument(0)) && v.getContentHash().equals(i.getArgument(1))).findFirst());
        lenient().when(versions.findFirstBySeekerIdOrderByVersionDesc(any())).thenAnswer(i ->
                db.stream().filter(v -> v.getSeekerId().equals(i.getArgument(0))).max(java.util.Comparator.comparingInt(CvVersion::getVersion)));
        lenient().when(versions.save(any(CvVersion.class))).thenAnswer(i -> {
            CvVersion v = i.getArgument(0);
            v.setId("cv" + (db.size() + 1));
            db.add(v);
            return v;
        });
        lenient().when(versions.countBySeekerId(any())).thenAnswer(i -> (long) db.stream().filter(v -> v.getSeekerId().equals(i.getArgument(0))).count());
    }

    private SeekerProfile profile(String... skills) {
        return SeekerProfile.builder().userId("s1").skills(new ArrayList<>(List.of(skills)))
                .experience(new ArrayList<>(List.of(Experience.builder().role("QA Tester").duration("2 years").build()))).build();
    }

    @Test
    void aSnapshotNeverChangesWhenTheProfileChangesAfterwards() {
        SeekerProfile p = profile("Postman");
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(p));

        CvVersion v1 = service.createFromProfile("s1", "First", null);
        p.getSkills().add("Selenium");                       // the profile moves on
        p.getExperience().add(Experience.builder().role("Lead").build());
        CvVersion v2 = service.createFromProfile("s1", "Second", null);

        assertEquals(1, v1.getVersion());
        assertEquals(2, v2.getVersion());
        assertEquals(List.of("Postman"), v1.getContent().getSkills(), "version 1 still holds what it held when saved");
        assertEquals(1, v1.getContent().getExperience().size());
        assertEquals(List.of("Postman", "Selenium"), v2.getContent().getSkills());
        verify(versions, never()).delete(any());
        verify(versions, never()).deleteById(any());
        verify(versions, times(2)).save(any());
    }

    @Test
    void savingTheSameContentAgainReturnsTheExistingVersion() {
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(profile("Postman")));
        CvVersion a = service.createFromProfile("s1", "One", null);
        CvVersion b = service.createFromProfile("s1", "Two", null);
        assertSame(a, b);
        verify(versions, times(1)).save(any());
    }

    @Test
    void theSameFileUploadedTwiceIsStoredAndReadOnce() {
        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-1.7 same bytes".getBytes());
        when(storage.storePrivateCv(file)).thenReturn("cv/abc.pdf");

        CvVersion first = service.addUpload("s1", file);
        CvVersion second = service.addUpload("s1", file);

        assertSame(first, second);
        verify(storage, times(1)).storePrivateCv(any());
        verify(extraction, atLeastOnce()).ensureExtraction(any());
        assertEquals("UPLOAD", first.getSource());
        assertEquals("cv/abc.pdf", first.getFileKey());
    }

    @Test
    void anApplicationCanOnlyUseTheSeekersOwnVersion() {
        CvVersion others = CvVersion.builder().id("x").seekerId("someone-else").version(1).build();
        when(versions.findById("x")).thenReturn(Optional.of(others));
        assertThrows(ResourceNotFoundException.class, () -> service.resolveForApplication("s1", "x", profile()));
    }

    @Test
    void withCvsOnFileTheSeekerMustChooseOneButWithNoneTheProfileIsSnapshotted() {
        // none yet: a snapshot is made so the evidence is still fixed
        CvVersion auto = service.resolveForApplication("s1", null, profile("Postman"));
        assertEquals("BUILDER", auto.getSource());
        assertEquals(1, db.size());
        // now there is one: an explicit choice is required
        assertThrows(InvalidRequestException.class, () -> service.resolveForApplication("s1", null, profile("Postman")));
    }

    @Test
    void anUploadThatFailsValidationLeavesNoVersionBehind() {
        MockMultipartFile bad = new MockMultipartFile("file", "cv.pdf", "application/pdf", "<html>".getBytes());
        when(storage.storePrivateCv(bad)).thenThrow(new com.jobplatform.exception.FileStorageException("content does not match"));
        assertThrows(com.jobplatform.exception.FileStorageException.class, () -> service.addUpload("s1", bad));
        assertTrue(db.isEmpty());
    }
}
