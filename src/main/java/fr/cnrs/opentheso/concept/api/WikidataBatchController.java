package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchJob;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchJobStore;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchModels;
import fr.cnrs.opentheso.concept.alignment.batch.WikidataBatchService;
import fr.cnrs.opentheso.concept.write.service.ConceptLexicalMutationService;
import fr.cnrs.opentheso.entites.User;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.UserRepository;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Enrichissement Wikidata d'une sélection de concepts (panneau « sélection » de l'arbre).
 * Session de l'interface, sans clé API ; écriture réservée aux rôles qui modifient le contenu des concepts.
 */
@RestController
@RequestMapping("/api/wikidata-enrich")
public class WikidataBatchController {

    private static final int MAX_CONCEPTS = 1000;

    private final WikidataBatchService service;
    private final WikidataBatchJobStore jobStore;
    private final ThreadPoolTaskExecutor executor;
    private final RightsService rightsService;
    private final AuthenticatedUserSource authenticatedUserSource;
    private final ConceptRepository conceptRepository;
    private final UserRepository userRepository;
    private final ToolboxPreferencePersistence preferences;
    private final ConceptLexicalMutationService lexicalMutationService;

    public WikidataBatchController(
            WikidataBatchService service,
            WikidataBatchJobStore jobStore,
            @Qualifier("wikidataBatchExecutor") ThreadPoolTaskExecutor executor,
            RightsService rightsService,
            AuthenticatedUserSource authenticatedUserSource,
            ConceptRepository conceptRepository,
            UserRepository userRepository,
            ToolboxPreferencePersistence preferences,
            ConceptLexicalMutationService lexicalMutationService) {
        this.service = service;
        this.jobStore = jobStore;
        this.executor = executor;
        this.rightsService = rightsService;
        this.authenticatedUserSource = authenticatedUserSource;
        this.conceptRepository = conceptRepository;
        this.userRepository = userRepository;
        this.preferences = preferences;
        this.lexicalMutationService = lexicalMutationService;
    }

    @GetMapping(value = "/options", produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.OptionsResponse options(@RequestParam String thesaurusId) {
        String id = StringUtils.trimToEmpty(thesaurusId);
        if (!canWrite(id)) {
            return new WikidataBatchModels.OptionsResponse("", List.of(), false);
        }
        String workLang = preferences.getWorkLanguage(id);
        List<WikidataBatchModels.LanguageOption> languages = lexicalMutationService
                .listUsedLanguages(id, workLang).stream()
                .map(l -> new WikidataBatchModels.LanguageOption(l.getCode(),
                        StringUtils.defaultIfBlank(l.getValue(), l.getCode())))
                .toList();
        return new WikidataBatchModels.OptionsResponse(workLang, languages, true);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status start(@RequestBody WikidataBatchModels.StartRequest request) {
        if (request == null || StringUtils.isBlank(request.thesaurusId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.svc.thesaurusManquant"));
        }
        String thesaurusId = request.thesaurusId().trim();
        requireWrite(thesaurusId);
        Set<String> ids = new LinkedHashSet<>();
        if (request.conceptIds() != null) {
            request.conceptIds().stream()
                    .filter(StringUtils::isNotBlank)
                    .map(String::trim)
                    .filter(id -> conceptRepository.existsByIdConceptAndIdThesaurus(id, thesaurusId))
                    .forEach(ids::add);
        }
        if (ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.wd.noConcept"));
        }
        if (ids.size() > MAX_CONCEPTS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.wd.tooMany", MAX_CONCEPTS));
        }
        if (request.kinds() == null || request.kinds().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.wd.noKind"));
        }
        WikidataBatchModels.StartRequest normalized = new WikidataBatchModels.StartRequest(thesaurusId,
                List.copyOf(ids), List.copyOf(request.kinds()),
                request.languages() == null ? List.of() : List.copyOf(request.languages()),
                StringUtils.defaultIfBlank(request.policy(), WikidataBatchModels.POLICY_KEEP));

        WikidataBatchJob job = jobStore.current();
        synchronized (job) {
            if (job.isRunning()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, I18n.tr("java.wd.busy"));
            }
            job.init(normalized, preferences.getWorkLanguage(thesaurusId), ids);
            submit(job, WikidataBatchJob.PHASE_ANALYZE, ids.size(), () -> service.analyze(job));
            return job.toStatus(0);
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WikidataBatchModels.Status> status(@RequestParam(defaultValue = "0") long since) {
        WikidataBatchJob job = jobStore.current();
        if (job.hasJob()) {
            requireWrite(job.getThesaurusId());
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(job.toStatus(since));
    }

    @PostMapping(value = "/confirm", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status confirm(@RequestBody WikidataBatchModels.ConfirmRequest request,
                                              @RequestParam(defaultValue = "0") long since) {
        WikidataBatchJob job = requireJob();
        if (request == null || StringUtils.isBlank(request.conceptId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (job.isRunning() && !WikidataBatchJob.PHASE_ANALYZE.equals(job.toStatus(Long.MAX_VALUE).phase())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, I18n.tr("java.wd.busy"));
        }
        if (!service.confirm(job, request.conceptId().trim(), request.entityId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.wd.badEntity"));
        }
        return job.toStatus(since);
    }

    @PostMapping(value = "/confirm-all", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status confirmAll(@RequestBody WikidataBatchModels.ConfirmAllRequest request,
                                                 @RequestParam(defaultValue = "0") long since) {
        WikidataBatchJob job = requireJob();
        Map<String, String> choices = new LinkedHashMap<>();
        if (request != null && request.choices() != null) {
            request.choices().forEach((k, v) -> {
                if (StringUtils.isNotBlank(k)) {
                    choices.put(k.trim(), StringUtils.trimToEmpty(v));
                }
            });
        }
        synchronized (job) {
            if (job.isRunning()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, I18n.tr("java.wd.busy"));
            }
            submit(job, WikidataBatchJob.PHASE_CONFIRM, choices.size(), () -> service.confirmAll(job, choices));
            return job.toStatus(since);
        }
    }

    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status apply(@RequestBody WikidataBatchModels.ApplyRequest request,
                                            @RequestParam(defaultValue = "0") long since) {
        WikidataBatchJob job = requireJob();
        int userId = authenticatedUserSource.getUserId()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String contributor = userRepository.findById(userId).map(User::getUsername).orElse("");
        Map<String, WikidataBatchModels.ConceptDecision> decisions = request == null || request.decisions() == null
                ? Map.of() : new LinkedHashMap<>(request.decisions());
        if (decisions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, I18n.tr("java.wd.noneSelected"));
        }
        synchronized (job) {
            if (job.isRunning()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, I18n.tr("java.wd.busy"));
            }
            submit(job, WikidataBatchJob.PHASE_APPLY, decisions.size(),
                    () -> service.apply(job, decisions, userId, contributor));
            return job.toStatus(since);
        }
    }

    @PostMapping(value = "/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status cancel(@RequestParam(defaultValue = "0") long since) {
        WikidataBatchJob job = jobStore.current();
        job.requestCancel();
        return job.toStatus(since);
    }

    @PostMapping(value = "/reset", produces = MediaType.APPLICATION_JSON_VALUE)
    public WikidataBatchModels.Status reset() {
        WikidataBatchJob job = jobStore.current();
        job.reset();
        return job.toStatus(0);
    }

    /** Statut « en cours » posé avant le départ du fil, pour que le premier suivi ne voie pas l'état précédent. */
    private void submit(WikidataBatchJob job, String phase, int total, Runnable work) {
        job.begin(phase, total);
        try {
            job.attachWorker(executor.submit(work));
        } catch (TaskRejectedException ex) {
            job.fail(I18n.tr("java.svc.serveurOccupeReessayezDansInstant"));
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    I18n.tr("java.svc.serveurOccupeReessayezDansInstant"));
        }
    }

    private WikidataBatchJob requireJob() {
        WikidataBatchJob job = jobStore.current();
        if (!job.hasJob()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, I18n.tr("java.wd.noJob"));
        }
        requireWrite(job.getThesaurusId());
        return job;
    }

    private boolean canWrite(String thesaurusId) {
        Integer userId = authenticatedUserSource.getUserId().orElse(null);
        return userId != null && StringUtils.isNotBlank(thesaurusId)
                && rightsService.canOnThesaurus(userId, Permission.MUTATE_CONCEPT_STRUCTURE, thesaurusId);
    }

    private void requireWrite(String thesaurusId) {
        if (!canWrite(thesaurusId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, I18n.tr("java.svc.vousNAvezPasAccesCe"));
        }
    }
}
