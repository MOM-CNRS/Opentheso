package fr.cnrs.opentheso.concept.alignment.batch;

import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.ApplyTotals;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.Candidate;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.Counts;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.Entry;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.Item;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels.Status;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Future;

/**
 * État d'un enrichissement par lot pour une session : analyse, confirmations, écriture.
 * Le travail réseau se fait hors verrou ; chaque concept modifié reçoit une révision,
 * ce qui permet au navigateur de ne recharger que les lignes changées.
 */
public class WikidataBatchJob {

    public static final String IDLE = "idle";
    public static final String RUNNING = "running";
    public static final String DONE = "done";
    public static final String CANCELLED = "cancelled";
    public static final String FAILED = "failed";

    public static final String PHASE_ANALYZE = "analyze";
    public static final String PHASE_CONFIRM = "confirm";
    public static final String PHASE_APPLY = "apply";

    private String jobId = "";
    private String status = IDLE;
    private String phase = PHASE_ANALYZE;
    private String thesaurusId = "";
    private String workLang = "fr";
    private WikidataBatchModels.StartRequest request;
    private int total;
    private int processed;
    private String current = "";
    private String error = "";
    private long rev;
    private final Map<String, WikidataBatchEntry> entries = new LinkedHashMap<>();
    private ApplyTotals applied;
    private final List<String> warnings = new ArrayList<>();
    private volatile boolean cancelRequested;
    private Future<?> worker;

    public synchronized void init(WikidataBatchModels.StartRequest request, String workLang, Collection<String> conceptIds) {
        cancelWorker();
        jobId = UUID.randomUUID().toString();
        status = IDLE;
        phase = PHASE_ANALYZE;
        this.request = request;
        this.thesaurusId = request.thesaurusId();
        this.workLang = workLang;
        total = 0;
        processed = 0;
        current = "";
        error = "";
        applied = null;
        warnings.clear();
        entries.clear();
        cancelRequested = false;
        for (String id : conceptIds) {
            WikidataBatchEntry entry = new WikidataBatchEntry(id);
            entry.rev = ++rev;
            entries.put(id, entry);
        }
    }

    public synchronized void reset() {
        cancelWorker();
        jobId = "";
        status = IDLE;
        entries.clear();
        warnings.clear();
        applied = null;
        request = null;
        rev++;
    }

    public synchronized void begin(String phase, int total) {
        this.phase = phase;
        this.status = RUNNING;
        this.total = total;
        this.processed = 0;
        this.current = "";
        this.error = "";
        this.cancelRequested = false;
        rev++;
    }

    synchronized void step(String label) {
        current = label == null ? "" : label;
        rev++;
    }

    synchronized void advance() {
        processed++;
        rev++;
    }

    synchronized void finish() {
        status = cancelRequested ? CANCELLED : DONE;
        current = "";
        worker = null;
        rev++;
    }

    public synchronized void fail(String message) {
        status = FAILED;
        error = message == null ? "" : message;
        current = "";
        worker = null;
        rev++;
    }

    synchronized void touch(WikidataBatchEntry entry) {
        entry.rev = ++rev;
    }

    synchronized void setApplied(ApplyTotals totals, List<String> messages) {
        applied = totals;
        warnings.clear();
        warnings.addAll(messages);
        rev++;
    }

    public synchronized void attachWorker(Future<?> future) {
        worker = future;
    }

    public void requestCancel() {
        cancelRequested = true;
    }

    boolean isCancelRequested() {
        return cancelRequested || Thread.currentThread().isInterrupted();
    }

    private void cancelWorker() {
        cancelRequested = true;
        if (worker != null) {
            worker.cancel(true);
            worker = null;
        }
    }

    public synchronized boolean isRunning() {
        return RUNNING.equals(status);
    }

    public synchronized boolean hasJob() {
        return !jobId.isEmpty();
    }

    public synchronized String getThesaurusId() {
        return thesaurusId;
    }

    synchronized String getWorkLang() {
        return workLang;
    }

    synchronized WikidataBatchModels.StartRequest getRequest() {
        return request;
    }

    synchronized WikidataBatchEntry entry(String conceptId) {
        return entries.get(conceptId);
    }

    synchronized List<WikidataBatchEntry> entriesSnapshot() {
        return new ArrayList<>(entries.values());
    }

    public synchronized Status toStatus(long since) {
        int queued = 0;
        int ready = 0;
        int confirm = 0;
        int nothing = 0;
        int nomatch = 0;
        int unaligned = 0;
        int errors = 0;
        int done = 0;
        List<Entry> changed = new ArrayList<>();
        for (WikidataBatchEntry e : entries.values()) {
            switch (e.state) {
                case WikidataBatchEntry.READY -> ready++;
                case WikidataBatchEntry.CONFIRM -> confirm++;
                case WikidataBatchEntry.NOTHING -> nothing++;
                case WikidataBatchEntry.NOMATCH -> nomatch++;
                case WikidataBatchEntry.UNALIGNED -> unaligned++;
                case WikidataBatchEntry.ERROR -> errors++;
                case WikidataBatchEntry.DONE -> done++;
                default -> queued++;
            }
            if (e.rev > since) {
                changed.add(toEntry(e));
            }
        }
        return new Status(jobId, status, phase, thesaurusId, total, processed, current, error, rev,
                new Counts(queued, ready, confirm, nothing, nomatch, unaligned, errors, done),
                changed, applied, List.copyOf(warnings));
    }

    private static Entry toEntry(WikidataBatchEntry e) {
        List<Candidate> candidates = e.candidates.stream()
                .map(h -> new Candidate(h.id(), h.label(), h.description()))
                .toList();
        List<Item> items = new ArrayList<>();
        addItems(items, e.enrichment.getLabels());
        addItems(items, e.enrichment.getAliases());
        addItems(items, e.enrichment.getDefinitions());
        addItems(items, e.enrichment.getImages());
        addItems(items, e.enrichment.getGps());
        return new Entry(e.conceptId, e.label, e.state, e.entityId, e.entityUri(), e.entityLabel,
                e.alignedBefore, e.addAlignment, candidates, items, e.enrichment.getIdenticalCount(),
                e.message, e.rev);
    }

    private static void addItems(List<Item> out, List<WikidataEnrichItem> list) {
        for (int i = 0; i < list.size(); i++) {
            WikidataEnrichItem it = list.get(i);
            out.add(new Item(it.getKind() + ":" + i, it.getKind(), it.getLang(), it.getLangLabel(),
                    it.getLocalValue(), it.getRemoteValue(), it.isDiff(), it.isSelected(), it.getAction(),
                    it.getThumbUrl(), it.getFileName(), it.getCreator(), it.getLicense(), it.getPageUrl()));
        }
    }
}
