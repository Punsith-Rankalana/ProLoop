package com.jobplatform.service;

import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.model.Application;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.ApplicationRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.service.impl.CvAccessServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CvAccessServiceImplTest {

    @Mock SeekerProfileRepository profiles;
    @Mock ApplicationRepository applications;
    @Mock ListingRepository listings;
    @Mock FileStorageService storage;
    @Mock com.jobplatform.repository.CvVersionRepository cvVersions;
    @InjectMocks CvAccessServiceImpl service;

    private Application app(String cvKey) {
        return Application.builder().id("a1").listingId("L1").seekerId("s1").cvFileKey(cvKey).cvOriginalName("me.pdf").build();
    }

    @Test
    void owningCompanyGetsTheSubmittedCv() {
        when(applications.findById("a1")).thenReturn(Optional.of(app("cv/key-1.pdf")));
        when(listings.findById("L1")).thenReturn(Optional.of(Listing.builder().id("L1").companyId("c1").build()));
        when(storage.loadPrivate("cv/key-1.pdf")).thenReturn(new ByteArrayResource(new byte[]{1}));

        var dl = service.applicationCv("a1", "c1");
        assertEquals("application/pdf", dl.contentType());
        assertEquals("me.pdf", dl.filename());
    }

    @Test
    void otherCompanyCannotReadTheCv() {
        when(applications.findById("a1")).thenReturn(Optional.of(app("cv/key-1.pdf")));
        when(listings.findById("L1")).thenReturn(Optional.of(Listing.builder().id("L1").companyId("c1").build()));

        assertThrows(ResourceNotFoundException.class, () -> service.applicationCv("a1", "c2"));
        verifyNoInteractions(storage);
    }

    @Test
    void seekerSeesOnlyTheirOwnCurrentCv() {
        when(profiles.findByUserId("s1")).thenReturn(Optional.of(
                SeekerProfile.builder().userId("s1").cvFileKey("cv/own.pdf").cvOriginalName("own.pdf").build()));
        when(storage.loadPrivate("cv/own.pdf")).thenReturn(new ByteArrayResource(new byte[]{1}));
        assertEquals("own.pdf", service.ownCv("s1").filename());
    }

    @Test
    void missingCvAndTamperedKeysAreNotFound() {
        when(applications.findById("a1")).thenReturn(Optional.of(app(null)));
        when(listings.findById("L1")).thenReturn(Optional.of(Listing.builder().id("L1").companyId("c1").build()));
        assertThrows(ResourceNotFoundException.class, () -> service.applicationCv("a1", "c1"));

        when(profiles.findByUserId("s2")).thenReturn(Optional.of(SeekerProfile.builder().userId("s2").cvFileKey("../../etc/passwd").build()));
        assertThrows(ResourceNotFoundException.class, () -> service.ownCv("s2"));
        verifyNoInteractions(storage);
    }
}
