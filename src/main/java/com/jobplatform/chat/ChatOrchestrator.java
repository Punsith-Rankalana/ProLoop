package com.jobplatform.chat;

import com.jobplatform.ai.ChatAgentService;
import com.jobplatform.cv.CvEvidence;
import com.jobplatform.cv.CvVersionService;
import com.jobplatform.ai.IntentInterpreter;
import com.jobplatform.ai.LlmClient;
import com.jobplatform.dto.request.ChatActionRequest;
import com.jobplatform.dto.response.ChatReply;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.*;
import com.jobplatform.model.*;
import com.jobplatform.repository.ChatSessionRepository;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.ListingRepository;
import com.jobplatform.repository.SeekerProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The seeker chat. The backend decides what to do and does it: rules first, at most one AI call to interpret a message
 * the rules could not place, then the same search, scoring and explanation code the recommendations page uses.
 * Quick actions and ordinary messages therefore work with no Gemini key and cost nothing.
 *
 * The AI never sees the profile, a CV, listings or results, and never calculates a score.
 */
@Service
@RequiredArgsConstructor
public class ChatOrchestrator {

    static final int CARDS = 5;
    static final int MAX_TURNS = 40;
    static final int TURN_CHARS = 2000;

    static final String HELP = "I'm the ProLoop assistant. I can find jobs and internships that match your profile, narrow them "
            + "(for example \"part-time only\" or \"remote only\"), check how well you fit a vacancy, and tell you what to improve for it.";

    private final VacancySearchService search;
    private final ListingRepository listings;
    private final SeekerProfileRepository profiles;
    private final ChatSessionRepository sessions;
    private final IntentInterpreter interpreter;
    private final MatchingProperties props;
    private final ChatAgentService legacy;
    private final CvVersionService cvVersions;
    private final CvExtractionRepository extractions;

    public ChatReply handle(String userId, String sessionId, String message, String uiListingId) {
        return handle(userId, sessionId, message, uiListingId, null, null);
    }

    public ChatReply handle(String userId, String sessionId, String message, String uiListingId, String evidenceSource, String cvVersionId) {
        return run(userId, sessionId, message, null, uiListingId, evidenceSource, cvVersionId);
    }

    public ChatReply action(String userId, String sessionId, ChatActionRequest.Action action, String listingId) {
        return action(userId, sessionId, action, listingId, null, null);
    }

    public ChatReply action(String userId, String sessionId, ChatActionRequest.Action action, String listingId,
                            String evidenceSource, String cvVersionId) {
        Intent preset = switch (action) {
            case FIND_MATCHES -> new Intent(Intent.Kind.FIND, null, null, null, null, false, null);
            case FIND_INTERNSHIPS -> new Intent(Intent.Kind.FIND, Sector.INTERNSHIP, null, null, null, false, null);
            case CHECK_FIT -> Intent.of(Intent.Kind.CHECK_FIT);
        };
        String label = switch (action) {
            case FIND_MATCHES -> "Find matches";
            case FIND_INTERNSHIPS -> "Find internships";
            case CHECK_FIT -> "Check my fit";
        };
        return run(userId, sessionId, label, preset, listingId, evidenceSource, cvVersionId);
    }

    public List<LlmClient.DisplayMessage> transcript(String userId, String sessionId) {
        ChatSession s = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Chat session not found"));
        if (s.getTurns() == null || s.getTurns().isEmpty()) {
            return legacy.transcript(userId, sessionId); // sessions from before the rule-based chat
        }
        return s.getTurns().stream().map(t -> new LlmClient.DisplayMessage(t.getRole(), t.getText())).toList();
    }

    public void delete(String userId, String sessionId) {
        legacy.deleteSession(userId, sessionId);
    }

    // ── one message ──────────────────────────────────────────────────────────

    private record Out(String reply, List<VacancySearchService.Card> cards, FitAdvisor.FitReport fit,
                       boolean needsSelection, List<String> next, ChatReply.Evidence evidence) {
        Out(String reply, List<VacancySearchService.Card> cards, FitAdvisor.FitReport fit, boolean needsSelection, List<String> next) {
            this(reply, cards, fit, needsSelection, next, null);
        }

        static Out text(String reply, List<String> next) {
            return new Out(reply, List.of(), null, false, next, null);
        }
    }

    private ChatReply run(String userId, String sessionId, String userText, Intent preset, String uiListingId,
                          String evidenceSource, String cvVersionId) {
        SeekerProfile profile = profiles.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));
        ChatSession session = loadOrCreate(userId, sessionId);
        ChatState state = session.getState() == null ? new ChatState() : session.getState();
        if (state.getLastResultIds() == null) state.setLastResultIds(new ArrayList<>());

        boolean usedAi = false;
        Intent intent = preset;
        if (intent == null) {
            intent = IntentRules.parse(userText);
            if (intent.kind() == Intent.Kind.UNKNOWN) {
                Optional<Intent> ai = interpreter.interpret(userId, userText, state.filters(),
                        state.getSelectedListingId() != null || notBlank(uiListingId));
                if (ai.isPresent()) {
                    intent = ai.get();
                    usedAi = true;
                }
            }
        }
        if (notBlank(uiListingId)) state.setSelectedListingId(uiListingId);
        applyEvidenceChoice(userId, state, evidenceSource, cvVersionId);

        Out out = switch (intent.kind()) {
            case FIND, REFINE -> find(profile, state, intent);
            case SELECT -> select(state, intent);
            case CHECK_FIT, IMPROVE -> fit(userId, profile, state, intent);
            case HELP, UNKNOWN -> Out.text(HELP, List.of("Find matches", "Find internships"));
        };

        append(session, "user", userText);
        append(session, "assistant", out.reply());
        session.setState(state);
        if (session.getTitle() == null) session.setTitle(clip(userText, 60));
        ChatSession saved = sessions.save(session);

        return new ChatReply(saved.getId(), out.reply(), out.cards(), out.fit(), filtersOf(state.filters()),
                selectedOf(state), out.needsSelection(), out.next(), usedAi, out.evidence());
    }

    // ── find ─────────────────────────────────────────────────────────────────

    private Out find(SeekerProfile profile, ChatState state, Intent intent) {
        SearchFilters filters = intent.applyTo(state.filters());
        state.setFilters(filters);
        VacancySearchService.Result r = search.search(profile, filters, 0, CARDS);

        List<VacancySearchService.Card> cards = new ArrayList<>();
        if (r.topMatch() != null) cards.add(r.topMatch());
        cards.addAll(r.items());
        state.setLastResultIds(new ArrayList<>(cards.stream().map(VacancySearchService.Card::id).toList()));

        if (cards.isEmpty()) {
            VacancySearchService.EmptyState e = r.emptyState();
            String text = e == null ? "No matching vacancies right now." : e.message() + (e.suggestions().isEmpty() ? "" : " " + String.join(" ", e.suggestions()));
            return new Out(text, List.of(), null, false, List.of("Clear filters"));
        }
        VacancySearchService.Card top = r.topMatch();
        String where = filters.active().isEmpty() ? "" : " with your filters (" + String.join(", ", describe(filters)) + ")";
        String text = "Your best match" + where + " is " + top.title() + " at " + top.companyName()
                + (top.score() == null ? "" : " (" + top.score() + "%)") + ". Here "
                + (cards.size() == 1 ? "is 1 vacancy" : "are " + cards.size() + " vacancies") + (r.totalItems() + 1 > cards.size() ? " of " + (r.totalItems() + 1) : "") + ".";
        if (!r.notes().isEmpty()) text += " " + r.notes().get(0);
        return new Out(text, cards, null, false, List.of("Part-time only", "Remote only", "Check my fit"));
    }

    private Out select(ChatState state, Intent intent) {
        String id = pick(state, intent.ordinal());
        if (id == null) {
            return Out.text("I only showed " + state.getLastResultIds().size() + " vacancies. Ask me to find matches first.", List.of("Find matches"));
        }
        state.setSelectedListingId(id);
        Optional<Listing> l = listings.findById(id);
        String name = l.map(x -> x.getTitle() + " at " + x.getCompanyName()).orElse("that vacancy");
        return Out.text("Selected " + name + ". Ask me to check your fit or what to improve.", List.of("Check my fit", "What should I improve?"));
    }

    // ── fit and improve ──────────────────────────────────────────────────────

    private Out fit(String userId, SeekerProfile profile, ChatState state, Intent intent) {
        String id = intent.ordinal() != null ? pick(state, intent.ordinal()) : state.getSelectedListingId();
        if (id == null) {
            VacancySearchService.Result r = search.search(profile, state.filters(), 0, CARDS);
            List<VacancySearchService.Card> cards = new ArrayList<>();
            if (r.topMatch() != null) cards.add(r.topMatch());
            cards.addAll(r.items());
            state.setLastResultIds(new ArrayList<>(cards.stream().map(VacancySearchService.Card::id).toList()));
            return new Out("Which vacancy should I look at? Choose one below, or open a listing and ask again.",
                    cards, null, true, List.of());
        }
        Optional<Listing> found = listings.findById(id);
        if (found.isEmpty()) {
            state.setSelectedListingId(null);
            return Out.text("That vacancy is no longer available. Pick another one.", List.of("Find matches"));
        }
        Listing l = found.get();
        state.setSelectedListingId(l.getId());
        if (!com.jobplatform.listing.ListingRules.isOpen(l.getStatus(), l.getOpenUntil(), l.getClosesAt(), Instant.now())) {
            return Out.text(l.getTitle() + " at " + l.getCompanyName() + " is closed.", List.of("Find matches"));
        }

        Evidence ev = resolveEvidence(userId, profile, state);
        if (!ev.usable()) {
            // The chosen CV cannot be used yet. Say why and offer the profile; do NOT switch on our own.
            return new Out(ev.label() + " " + ev.problem() + " I have not switched to your profile. If you would like a profile-based check instead, choose \"Use my profile\".",
                    List.of(), null, false, List.of("Use my profile"),
                    new ChatReply.Evidence("CV", ev.label(), ev.status(), true, state.getCvVersionId()));
        }
        MatchCore.Breakdown b = MatchCore.score(ev.candidate(), VacancySearchService.vacancyOf(l),
                props.weights(), YearMonth.now(ZoneOffset.UTC));
        FitAdvisor.FitReport report = FitAdvisor.report(l.getTitle(), b, ev.label());
        LocationRules.Fit loc = LocationRules.check(l.getWorkMode(), l.getEligibleLocations(), l.getOfficeCountry(), profile.getCountry());
        String name = l.getTitle() + " at " + l.getCompanyName();

        String text;
        if (intent.kind() == Intent.Kind.CHECK_FIT) {
            List<String> lines = MatchExplainer.lines(b, loc);
            text = b.score() == null
                    ? name + " does not list specific skills or experience yet, so I cannot give a percentage."
                    : "Based on " + ev.label() + ": for " + name + " your match is " + b.score() + "%. " + String.join(". ", lines.subList(0, Math.min(2, lines.size()))) + "."
                    + (b.needsReview() || ev.note() != null ? " Some evidence is missing, so treat this as a rough guide." : "");
        } else {
            text = "Based on " + ev.label() + ". " + improveSummary(name, report);
        }
        if (ev.note() != null) text += " " + ev.note();
        return new Out(text, List.of(), report, false, List.of("What should I improve?", "Find matches"),
                new ChatReply.Evidence(ev.source(), ev.label(), "READY", false, ev.cvVersionId()));
    }

    /** The evidence a fit check is based on, and whether it can be used right now. */
    private record Evidence(String source, String label, boolean usable, String status, String problem, String note,
                            com.jobplatform.matching.MatchInputs.Candidate candidate, String cvVersionId) {
    }

    /**
     * PROFILE (the default) uses the profile. CV uses exactly the chosen version: the saved structured data of a builder CV, or the
     * saved reading of an uploaded file. Nothing is read again and no AI is called here. If the CV is still being read or could not be
     * read, it says so and stays on the CV: only the seeker can choose to switch to the profile.
     */
    private Evidence resolveEvidence(String userId, SeekerProfile profile, ChatState state) {
        if (!"CV".equals(state.getEvidenceSource())) {
            return new Evidence("PROFILE", "your profile", true, "READY", null, null, VacancySearchService.candidateOf(profile), null);
        }
        CvVersion v = cvVersions.requireOwn(userId, state.getCvVersionId()); // 404 for anyone else's CV
        String label = "CV version " + v.getVersion() + (CvVersion.UPLOAD.equals(v.getSource())
                ? " (uploaded file " + v.getOriginalName() + ")" : " (saved from your profile)");
        CvExtraction ex = extractions.findByCvVersionId(v.getId()).orElse(null);
        if (ex == null || CvExtraction.PENDING.equals(ex.getStatus()) || CvExtraction.RUNNING.equals(ex.getStatus())) {
            return new Evidence("CV", label, false, "PENDING", "is still being read, so it cannot be compared yet.", null, null, v.getId());
        }
        if (!ex.isReadable() || !CvExtraction.READY.equals(ex.getStatus())) {
            return new Evidence("CV", label, false, "UNREADABLE", "could not be read (for example a scanned image or a protected file).", null, null, v.getId());
        }
        String note = ex.isEnriched() ? null : "Only skills were read from this file, so work history could not be checked.";
        return new Evidence("CV", label, true, "READY", null, note, CvEvidence.candidateOf(ex.getContent()), v.getId());
    }

    /** Records an explicit choice from the seeker. A CV choice is checked for ownership at once. */
    private void applyEvidenceChoice(String userId, ChatState state, String source, String cvVersionId) {
        if (source == null || source.isBlank()) return;
        if ("PROFILE".equalsIgnoreCase(source)) {
            state.setEvidenceSource("PROFILE");
            state.setCvVersionId(null);
            return;
        }
        if (!"CV".equalsIgnoreCase(source)) {
            throw new com.jobplatform.exception.InvalidRequestException("evidenceSource must be PROFILE or CV");
        }
        String id = notBlank(cvVersionId) ? cvVersionId : state.getCvVersionId();
        if (!notBlank(id)) {
            throw new com.jobplatform.exception.InvalidRequestException("Choose which CV to use");
        }
        cvVersions.requireOwn(userId, id);
        state.setEvidenceSource("CV");
        state.setCvVersionId(id);
    }

    static String improveSummary(String name, FitAdvisor.FitReport r) {
        StringBuilder sb = new StringBuilder("For " + name + ": ");
        if (r.needsAttention().isEmpty() && r.couldStrengthen().isEmpty() && r.experience().stream().noneMatch(x -> !x.startsWith("Your relevant experience meets"))) {
            return sb.append("you already show everything this role asks for. Make sure each skill is backed by a project or a work-history line.").toString();
        }
        if (!r.needsAttention().isEmpty()) {
            sb.append("required skills to address: ").append(String.join(", ", r.needsAttention().stream().map(FitAdvisor.Item::label).toList())).append(". ");
        }
        if (!r.couldStrengthen().isEmpty()) {
            sb.append("preferred skills that would strengthen your application: ").append(String.join(", ", r.couldStrengthen().stream().map(FitAdvisor.Item::label).toList())).append(". ");
        }
        if (!r.experience().isEmpty()) sb.append(r.experience().get(0));
        return sb.toString().trim();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static String pick(ChatState state, Integer ordinal) {
        List<String> ids = state.getLastResultIds();
        if (ordinal == null || ids == null || ordinal < 1 || ordinal > ids.size()) return null;
        return ids.get(ordinal - 1);
    }

    private ChatSession loadOrCreate(String userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return ChatSession.builder().userId(userId).messages(new ArrayList<>()).turns(new ArrayList<>()).build();
        }
        ChatSession s = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Chat session not found"));
        if (s.getTurns() == null) s.setTurns(new ArrayList<>());
        return s;
    }

    private static void append(ChatSession s, String role, String text) {
        s.getTurns().add(ChatTurn.builder().role(role).text(clip(text, TURN_CHARS)).at(Instant.now()).build());
        while (s.getTurns().size() > MAX_TURNS) s.getTurns().remove(0);
    }

    private ChatReply.Filters filtersOf(SearchFilters f) {
        return new ChatReply.Filters(name(f.sector()), name(f.employmentType()), name(f.workMode()), name(f.category()));
    }

    private ChatReply.Selected selectedOf(ChatState state) {
        if (state.getSelectedListingId() == null) return null;
        return listings.findById(state.getSelectedListingId())
                .map(l -> new ChatReply.Selected(l.getId(), l.getTitle(), l.getCompanyName())).orElse(null);
    }

    private static List<String> describe(SearchFilters f) {
        List<String> out = new ArrayList<>();
        if (f.sector() != null) out.add(f.sector().name().toLowerCase());
        if (f.employmentType() != null) out.add(f.employmentType() == EmploymentType.PART_TIME ? "part-time" : "full-time");
        if (f.workMode() != null) out.add(f.workMode().name().toLowerCase().replace('_', '-'));
        if (f.category() != null) out.add(f.category().name().toLowerCase().replace('_', ' '));
        return out;
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String clip(String s, int max) {
        return s == null ? "" : (s.length() > max ? s.substring(0, max) : s);
    }
}
