package fr.cnrs.opentheso.services;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.*;
import fr.cnrs.opentheso.models.concept.Concept;
import fr.cnrs.opentheso.models.concept.DCMIResource;
import fr.cnrs.opentheso.models.nodes.DcElement;
import fr.cnrs.opentheso.models.nodes.NodeIdValue;
import fr.cnrs.opentheso.models.terms.Term;
import fr.cnrs.opentheso.repositories.*;
import fr.cnrs.opentheso.services.security.CryptoService;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.utils.ToolsHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import java.beans.Transient;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;


@Slf4j
@Service
@RequiredArgsConstructor
public class ConceptAddService {

    private final TermService termService;
    private final GroupService groupService;
    private final PreferenceService preferenceService;

    private final ArkService arkService;
    private final ConceptRepository conceptRepository;
    private final RelationService relationService;
    private final UserRepository userRepository;
    private final ConceptDcTermRepository conceptDcTermRepository;
    private final HandleConceptService handleConceptService;
    private final FacetService facetService;
    private final ThesaurusDcTermRepository thesaurusDcTermRepository;
    private final CryptoService cryptoService;

    @Transient
    public String addConcept(String idParent, String relationType, Concept concept, Term term, int idUser) {

        if (idParent == null) {
            concept.setTopConcept(true);
        }

        var idConcept = addConceptInTable(concept, idUser);
        if (idConcept == null) {
            return null;
        }

        if (StringUtils.isNotEmpty(concept.getIdGroup())) {
            groupService.addConceptGroupConcept(concept.getIdGroup(), concept.getIdConcept(), concept.getIdThesaurus());
        }

        var idTerm = termService.addTerm(term, idConcept, idUser);
        if (idTerm == null) {
            return null;
        }
        term.setIdTerm(idTerm);
        /**
         * ajouter le lien hiérarchique avec le concept partent sauf si ce
         * n'est pas un TopConcept
         */
        if (!concept.isTopConcept()) {
            String inverseRelation = "BT";
            if (relationType == null) {
                relationType = "NT";
            }
            inverseRelation = switch (relationType) {
                case "NT" -> "BT";
                case "NTG" -> "BTG";
                case "NTP" -> "BTP";
                case "NTI" -> "BTI";
                default -> inverseRelation;
            };

            relationService.addLinkHierarchicalRelation(HierarchicalRelationship.builder()
                    .idConcept1(idParent)
                    .idConcept2(idConcept)
                    .idThesaurus(concept.getIdThesaurus())
                    .role(relationType)
                    .build(), idUser);

            relationService.addLinkHierarchicalRelation(HierarchicalRelationship.builder()
                    .idConcept1(idConcept)
                    .idConcept2(idParent)
                    .idThesaurus(concept.getIdThesaurus())
                    .role(inverseRelation)
                    .build(), idUser);
        }

        var preferences = preferenceService.getThesaurusPreferences(concept.getIdThesaurus());
        if (preferences != null) {
            // création de l'identifiant Handle
            if (preferences.isUseHandle()) {
                if (!handleConceptService.addIdHandle(idConcept, concept.getIdThesaurus())) {
                    MessageUtils.showErrorMessage(I18n.tr("java.svc.creationHandleEchoue2"));
                }
            }
            if (preferences.isUseOpenArk()) {
                ArrayList<String> idConcepts = new ArrayList<>();
                idConcepts.add(idConcept);
                String apiKeyOpenArk = cryptoService.decrypt(preferences.getApiKeyOpenArk());
                String contributor = userRepository.findById(idUser).map(User::getUsername).orElse("");
                if(generateOpenArkId(concept.getIdThesaurus(), idConcepts,
                        term.getLang(), preferences, apiKeyOpenArk, contributor) == null){
                    MessageUtils.showErrorMessage(I18n.tr("java.svc.creationArkEchoue"));
                }
            }

            if (preferences.isUseArkLocal()) {
                ArrayList<String> idConcepts = new ArrayList<>();
                idConcepts.add(idConcept);
                if (!arkService.generateArkIdLocal(concept.getIdThesaurus(), idConcepts)) {
                    MessageUtils.showErrorMessage(I18n.tr("java.svc.creationArkEchouee"));
                    log.error("La création du Ark local a échouée");
                }
            }
        }
        return idConcept;
    }

    public String addConceptInTable(Concept concept, int idUser) {

        log.debug("Ajouter un nouveau concept dans le thésaurus id {}", concept.getIdThesaurus());
        int idSequenceConcept = -1;
        concept.setNotation(concept.getNotation() == null ? ""  : concept.getNotation());
        concept.setIdArk(concept.getIdArk() == null ? ""  : concept.getIdArk());

        var preference = preferenceService.getThesaurusPreferences(concept.getIdThesaurus());
        if (concept.getIdConcept() == null) {
            if (preference != null && preference.getIdentifierType() != null && preference.getIdentifierType() == 1) {
                concept.setIdConcept(getAlphaNumericId());
            } else {
                concept.setIdConcept(getNumericConceptId());
                if (StringUtils.isNotEmpty(concept.getIdConcept())) {
                    idSequenceConcept = Integer.parseInt(concept.getIdConcept());
                }
            }
        }

        if (StringUtils.isEmpty(concept.getIdConcept())) {
            return null;
        }

        conceptRepository.save(fr.cnrs.opentheso.entites.Concept.builder()
                .idConcept(concept.getIdConcept())
                .idThesaurus(concept.getIdThesaurus())
                .idArk(concept.getIdArk())
                .created(new Date())
                .modified(new Date())
                .status(concept.getStatus())
                .notation(concept.getNotation())
                .topConcept(concept.isTopConcept())
                .creator(idUser)
                .conceptType("concept")
                .contributor(idUser)
                .gps(false)
                .idDoi("")
                .idHandle("")
                .build());

        addConceptHistorique(concept, idUser);

        return concept.getIdConcept();
    }

    private void createAndSaveDcTerm(String idThesaurus, String name, String value, String language, String type) {
        DcElement dcElement = new DcElement(name, value, language, type);

        boolean exists = thesaurusDcTermRepository.existsByIdThesaurusAndNameAndValue(idThesaurus, name, value);
        if (exists) {
            log.debug("DC Term déjà existant, insertion ignorée : {} {} {}", idThesaurus, name, value);
            return;
        }

        ThesaurusDcTerm tmp = thesaurusDcTermRepository.save(
                ThesaurusDcTerm.builder()
                        .idThesaurus(idThesaurus)
                        .name(dcElement.getName())
                        .value(dcElement.getValue())
                        .language(dcElement.getLanguage())
                        .dataType(dcElement.getType())
                        .build()
        );
        dcElement.setId(tmp.getId().intValue());
    }


    public void addConceptHistorique(Concept concept, int idUser) {

        // Plus d'historique à part pour le concept : sa création est tracée par le libellé dans concept_change_log
    }


    // nouvelle version pour OpenArk
    public List<NodeIdValue> generateOpenArkId(String idThesaurus, List<String> idConcepts, String idLang, Preferences preferences, String apiKey, String userName) {
        if (preferences.isUseOpenArk()) {
            if(!arkService.generateArkWithOpenArk(idThesaurus, idConcepts, idLang,
                    userName, apiKey, preferenceService.getThesaurusPreferences(idThesaurus))){
                return null;
            }
            return new ArrayList<>();
        }
        return null;
    }

    public List<NodeIdValue> deleteArkWithOpenArk(String idThesaurus, List<String> idConcepts, String idLang, Preferences preferences, String apiKey) {
        if (preferences.isUseOpenArk()) {
            if(!arkService.deleteArkWithOpenArk(idThesaurus, idConcepts, apiKey, preferenceService.getThesaurusPreferences(idThesaurus))){
                return null;
            }
            return new ArrayList<>();
        }
        return null;
    }

    private String getAlphaNumericId() {
        String id = ToolsHelper.getNewId(15, false, false);
        while (isIdExiste(id)) {
            id = ToolsHelper.getNewId(15, false, false);
        }
        return id;
    }

    private String getNumericConceptId() {
        var idNumerique = conceptRepository.getNextConceptNumericId();
        if (idNumerique == null) {
            throw new IllegalStateException("Impossible de récupérer un ID depuis la séquence concept__id_seq");
        }

        String idConcept = String.valueOf(idNumerique);
        while (!conceptRepository.findByIdConcept(idConcept).isEmpty()) {
            idConcept = String.valueOf(++idNumerique);
        }

        return idConcept;
    }

    public boolean isIdExiste(String idNewConcept, String idThesaurus) {

        log.debug("Vérifier l'existence de l'id concept {} dans le thésaurus id {}", idNewConcept, idThesaurus);
        var concept = conceptRepository.findByIdConceptAndIdThesaurus(idNewConcept, idThesaurus);
        log.debug("Le concept id {} existe ? {}", idNewConcept, concept.isPresent());
        return concept.isPresent();
    }

    public boolean isIdExiste(String idConcept) {

        log.debug("Vérifier l'existence de l'id concept {}", idConcept);
        var concepts = conceptRepository.findByIdConcept(idConcept);
        log.debug("Le concept id {} existe ? {}", idConcept, CollectionUtils.isNotEmpty(concepts));
        return CollectionUtils.isNotEmpty(concepts);
    }

}
