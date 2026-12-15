package fr.cnrs.opentheso.concept.io.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.io.model.SkosLotAttachMode;
import fr.cnrs.opentheso.concept.io.model.SkosLotImportResult;
import fr.cnrs.opentheso.concept.io.model.SkosLotPreview;
import fr.cnrs.opentheso.concept.io.model.SkosLotRow;
import fr.cnrs.opentheso.concept.io.rdf.ConceptSkosLotPersistence;
import fr.cnrs.opentheso.concept.io.rdf.ConceptSkosRdfImportEngine;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSRelation;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Import SKOS « à la volée » d'un ou plusieurs concepts dans un thésaurus existant.
 * <p>
 * Le moteur d'écriture ({@code ThesaurusEditionSkosImportEngine}) est un singleton à état :
 * analyse et import sont donc sérialisés.
 */
@Service
@RequiredArgsConstructor
public class ConceptSkosImportService {

    /** Taille maximale acceptée pour un lot (fichier ou texte collé). */
    public static final int MAX_BYTES = 5 * 1024 * 1024;

    private static final Set<Integer> BROADER_PROPS = Set.of(
            SKOSProperty.BROADER, SKOSProperty.BROADER_GENERIC,
            SKOSProperty.BROADER_INSTANTIAL, SKOSProperty.BROADER_PARTITIVE);
    private static final Pattern XML_START = Pattern.compile("^<(\\?xml|[A-Za-z_][\\w.-]*(:[\\w.-]+)?[\\s>/])");

    private final ConceptSkosRdfImportEngine conceptSkosRdfImportEngine;
    private final ConceptSkosLotPersistence lotPersistence;
    private final PreferencesRepository preferencesRepository;
    private final ImportIdentifiers importIdentifiers;

    /** Analyse sans écriture. {@code error} non vide si le contenu est illisible. */
    public record SkosLotAnalysis(SKOSXmlDocument document, SkosLotPreview preview, String format, String error) {
    }

    public synchronized SkosLotAnalysis analyze(byte[] content, String fileName, String lang, String thesaurusId) {
        if (content == null || content.length == 0) {
            return new SkosLotAnalysis(null, SkosLotPreview.empty(), "", "empty");
        }
        String text = stripBom(new String(content, StandardCharsets.UTF_8));
        RDFFormat format = detectFormat(fileName, text);
        StringBuilder error = new StringBuilder();
        SKOSXmlDocument document;
        try {
            document = conceptSkosRdfImportEngine.readSkos(
                    new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
                    format, StringUtils.defaultIfBlank(lang, "fr"), error);
        } catch (Exception e) {
            return new SkosLotAnalysis(null, SkosLotPreview.empty(), format.getName(),
                    StringUtils.defaultIfBlank(e.getMessage(), "parse"));
        }
        if (document == null) {
            return new SkosLotAnalysis(null, SkosLotPreview.empty(), format.getName(),
                    StringUtils.defaultIfBlank(error.toString(), "parse"));
        }
        SkosLotPreview preview = preview(document, lang, thesaurusId);
        return new SkosLotAnalysis(document, preview, format.getName(), "");
    }

    /**
     * Écrit les concepts du lot dont l'identifiant est libre, puis les rattache selon {@code mode}.
     * Avec {@code generateIds}, chaque concept du lot reçoit d'abord un nouvel identifiant (règle du thésaurus) ;
     * sinon les identifiants du fichier sont gardés et ceux déjà présents sont ignorés (jamais écrasés).
     */
    public synchronized SkosLotImportResult importLot(SKOSXmlDocument document, String thesaurusId, int userId,
                                                      String lang, SkosLotAttachMode mode, String parentId,
                                                      boolean generateIds)
            throws IOException {
        var preferences = preferencesRepository.findByIdThesaurus(thesaurusId)
                .orElseThrow(() -> new IOException(I18n.tr("java.svc.preferencesThesaurusIntrouvables")));
        conceptSkosRdfImportEngine.configureImport("yyyy-MM-dd", userId, -1,
                StringUtils.defaultIfBlank(lang, preferences.getSourceLang()), preferences);
        conceptSkosRdfImportEngine.useLocalIdentifiers();
        if (generateIds) {
            importIdentifiers.prepare(document, thesaurusId, true);
        }
        conceptSkosRdfImportEngine.setImportDocument(document);

        SkosLotPreview preview = preview(document, lang, thesaurusId);
        Map<String, SKOSResource> byId = conceptsById(document);
        List<SkosLotRow> imported = new ArrayList<>();
        int skipped = 0;
        for (SkosLotRow row : preview.getRows()) {
            SKOSResource resource = byId.get(row.getConceptId());
            if (row.isExists() || resource == null) {
                skipped++;
                continue;
            }
            conceptSkosRdfImportEngine.importConcept(resource, thesaurusId, false);
            imported.add(row);
        }
        lotPersistence.attachImported(thesaurusId,
                imported.stream().map(SkosLotRow::getConceptId).toList(), mode, parentId);
        return new SkosLotImportResult(imported, skipped);
    }

    private SkosLotPreview preview(SKOSXmlDocument document, String lang, String thesaurusId) {
        conceptSkosRdfImportEngine.setImportDocument(document);
        Map<String, SKOSResource> byId = conceptsById(document);
        if (byId.isEmpty()) {
            return SkosLotPreview.empty();
        }
        Set<String> lotIds = byId.keySet();
        Set<String> existing = lotPersistence.existingConceptIds(thesaurusId, lotIds);

        Map<String, List<String>> broadersById = new LinkedHashMap<>();
        Set<String> outside = new HashSet<>();
        byId.forEach((id, resource) -> {
            List<String> targets = new ArrayList<>();
            for (SKOSRelation relation : CollectionUtils.emptyIfNull(resource.getRelationsList())) {
                if (BROADER_PROPS.contains(relation.getProperty()) && StringUtils.isNotBlank(relation.getTargetUri())) {
                    String target = conceptSkosRdfImportEngine.resolveTargetId(relation.getTargetUri());
                    if (StringUtils.isNotBlank(target)) {
                        targets.add(target);
                        if (!lotIds.contains(target)) {
                            outside.add(target);
                        }
                    }
                }
            }
            broadersById.put(id, targets);
        });
        Set<String> outsideExisting = lotPersistence.existingConceptIds(thesaurusId, outside);

        List<SkosLotRow> rows = new ArrayList<>();
        int conflicts = 0;
        int roots = 0;
        int inTheso = 0;
        int missing = 0;
        for (var entry : byId.entrySet()) {
            String id = entry.getKey();
            List<String> targets = broadersById.getOrDefault(id, List.of());
            boolean inLot = targets.stream().anyMatch(lotIds::contains);
            boolean btTheso = targets.stream().anyMatch(outsideExisting::contains);
            boolean btMissing = targets.stream().anyMatch(t -> !lotIds.contains(t) && !outsideExisting.contains(t));
            boolean exists = existing.contains(id);
            rows.add(new SkosLotRow(id, preferredLabel(entry.getValue(), lang), exists, inLot, btTheso, btMissing));
            if (exists) {
                conflicts++;
            }
            if (!inLot) {
                roots++;
            }
            if (btTheso) {
                inTheso++;
            }
            if (btMissing) {
                missing++;
            }
        }
        return new SkosLotPreview(List.copyOf(rows), rows.size(), conflicts, roots, inTheso, missing);
    }

    /** Concepts porteurs d'au moins un libellé, indexés par identifiant local (premier gagnant). */
    private Map<String, SKOSResource> conceptsById(SKOSXmlDocument document) {
        Map<String, SKOSResource> byId = new LinkedHashMap<>();
        for (SKOSResource resource : CollectionUtils.emptyIfNull(document.getConceptList())) {
            if (CollectionUtils.isEmpty(resource.getLabelsList())) {
                continue;
            }
            String id = conceptSkosRdfImportEngine.resolveConceptId(resource);
            if (StringUtils.isNotBlank(id)) {
                byId.putIfAbsent(id, resource);
            }
        }
        return byId;
    }

    private static String preferredLabel(SKOSResource resource, String lang) {
        SKOSLabel fallback = null;
        SKOSLabel anyPref = null;
        for (SKOSLabel label : CollectionUtils.emptyIfNull(resource.getLabelsList())) {
            if (fallback == null) {
                fallback = label;
            }
            if (label.getProperty() != SKOSProperty.PREF_LABEL) {
                continue;
            }
            if (anyPref == null) {
                anyPref = label;
            }
            if (StringUtils.equalsIgnoreCase(label.getLanguage(), lang)) {
                return label.getLabel();
            }
        }
        SKOSLabel chosen = anyPref != null ? anyPref : fallback;
        return chosen == null ? "" : StringUtils.defaultString(chosen.getLabel());
    }

    static RDFFormat detectFormat(String fileName, String text) {
        String name = StringUtils.defaultString(fileName).toLowerCase(Locale.ROOT);
        String head = StringUtils.stripStart(StringUtils.left(text, 4096), null);
        if (name.endsWith(".ttl")) {
            return RDFFormat.TURTLE;
        }
        if (name.endsWith(".jsonld")) {
            return RDFFormat.JSONLD;
        }
        if (name.endsWith(".rdf") || name.endsWith(".xml") || name.endsWith(".owl")) {
            return RDFFormat.RDFXML;
        }
        if (head.startsWith("{") || head.startsWith("[")) {
            return head.contains("\"@context\"") || head.contains("\"@id\"") || head.startsWith("[")
                    ? RDFFormat.JSONLD
                    : RDFFormat.RDFJSON;
        }
        if (XML_START.matcher(head).find() && !head.startsWith("<http")) {
            return RDFFormat.RDFXML;
        }
        return RDFFormat.TURTLE;
    }

    private static String stripBom(String text) {
        return text.startsWith("﻿") ? text.substring(1) : text;
    }
}
