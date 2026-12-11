package com.jobplatform.listing;

import com.jobplatform.dto.response.CursorPageResponse;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.mapper.ListingMapper;
import com.jobplatform.model.Exam;
import com.jobplatform.model.Listing;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.Sector;
import com.jobplatform.repository.CompanyProfileRepository;
import com.jobplatform.repository.ExamRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.service.impl.ListingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListingBrowseServiceTest {

    @Mock ListingRepository listings;
    @Mock CompanyProfileRepository companies;
    @Mock ExamRepository exams;
    @Mock com.jobplatform.cv.ApplicationAnalysisService analysis;
    @Mock MongoTemplate mongo;
    ListingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ListingServiceImpl(listings, companies, exams, new ListingMapper(), analysis, mongo);
    }

    private List<Listing> rows(int n) {
        List<Listing> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(Listing.builder().id(String.format("64b7f0a1c2d3e4f5a6b7c%03d", i)).title("Job " + i).sector(Sector.JOB)
                    .status(ListingStatus.OPEN).createdAt(Instant.parse("2026-12-01T00:00:00Z").minusSeconds(i)).build());
        }
        return out;
    }

    @Test
    void aFullPageCutsTheExtraRowAndHandsBackACursorForTheNextOne() {
        when(mongo.find(any(Query.class), eq(Listing.class))).thenReturn(rows(6)); // 5 + the one extra row
        when(exams.findListingIdsByListingIdIn(any())).thenReturn(List.of());

        CursorPageResponse<ListingResponse> page = service.browseOpenListings(null, null, null, 5);

        assertEquals(5, page.items().size());
        assertTrue(page.hasMore());
        ListingCursor next = ListingCursor.decode(page.nextCursor());
        assertEquals(rows(5).get(4).getId(), next.id(), "the cursor points at the last item shown");
    }

    @Test
    void theLastPageHasNoCursor() {
        when(mongo.find(any(Query.class), eq(Listing.class))).thenReturn(rows(3));
        when(exams.findListingIdsByListingIdIn(any())).thenReturn(List.of());
        CursorPageResponse<ListingResponse> page = service.browseOpenListings(null, null, null, 5);
        assertEquals(3, page.items().size());
        assertFalse(page.hasMore());
        assertNull(page.nextCursor());
    }

    @Test
    void examFlagsForTheWholePageComeFromOneLookupNotOnePerListing() {
        List<Listing> r = rows(5);
        when(mongo.find(any(Query.class), eq(Listing.class))).thenReturn(r);
        when(exams.findListingIdsByListingIdIn(any())).thenReturn(List.of(Exam.builder().listingId(r.get(2).getId()).build()));

        CursorPageResponse<ListingResponse> page = service.browseOpenListings(null, null, null, 10);

        verify(exams, times(1)).findListingIdsByListingIdIn(any());
        verify(exams, never()).existsByListingId(any());
        assertTrue(page.items().get(2).isHasExam());
        assertFalse(page.items().get(0).isHasExam());
    }

    @Test
    void thePageSizeIsCappedAndDefaultedAndNothingElseIsLoaded() {
        when(mongo.find(any(Query.class), eq(Listing.class))).thenReturn(List.of());
        service.browseOpenListings(null, null, null, 5000);
        service.browseOpenListings(null, null, null, 0);
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(2)).find(q.capture(), eq(Listing.class));
        assertEquals(51, q.getAllValues().get(0).getLimit(), "capped at 50 (+1 to detect a next page)");
        assertEquals(11, q.getAllValues().get(1).getLimit(), "default 10");
        verify(listings, never()).findByStatus(any());
        verify(listings, never()).findAll();
    }

    @Test
    void aBadCursorIsRejectedBeforeAnyQueryRuns() {
        assertThrows(InvalidRequestException.class, () -> service.browseOpenListings(null, null, "garbage!!", 10));
        verifyNoInteractions(mongo);
    }

    @Test
    void aCompanysOwnListingsAlsoUseOneBatchedExamLookup() {
        List<Listing> r = rows(4);
        when(listings.findByCompanyId("c1")).thenReturn(r);
        when(exams.findListingIdsByListingIdIn(any())).thenReturn(List.of());
        service.getCompanyListings("c1");
        verify(exams, times(1)).findListingIdsByListingIdIn(any(Collection.class));
        verify(exams, never()).existsByListingId(any());
    }
}
