package fr.cnrs.opentheso.setting.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.setting.exception.InvalidSettingDataException;
import fr.cnrs.opentheso.setting.mapper.SettingMapper;
import fr.cnrs.opentheso.setting.model.CorpusSourceState;
import fr.cnrs.opentheso.setting.model.ThesaurusCorpus;
import fr.cnrs.opentheso.shared.persistence.CorpusLinkEntity;
import fr.cnrs.opentheso.shared.repository.CorpusLinkJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ThesaurusCorpusService {

    private final CorpusLinkJpaRepository corpusLinkJpaRepository;

    @Transactional(readOnly = true)
    public List<ThesaurusCorpus> listCorpus(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return List.of();
        }
        return corpusLinkJpaRepository.findAllByIdThesaurusOrderBySortAsc(thesaurusId).stream()
                .map(SettingMapper::toCorpus)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean hasActiveCorpus(String thesaurusId) {
        return corpusSourceState(thesaurusId) == CorpusSourceState.ACTIVE;
    }

    @Transactional(readOnly = true)
    public CorpusSourceState corpusSourceState(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return CorpusSourceState.NONE;
        }
        List<CorpusLinkEntity> corpus = corpusLinkJpaRepository.findAllByIdThesaurusOrderBySortAsc(thesaurusId);
        if (corpus.isEmpty()) {
            return CorpusSourceState.NONE;
        }
        return corpus.stream().anyMatch(CorpusLinkEntity::isActive)
                ? CorpusSourceState.ACTIVE
                : CorpusSourceState.INACTIVE;
    }

    @Transactional
    public ThesaurusCorpus createCorpus(String thesaurusId, ThesaurusCorpus corpus) {
        validateCorpus(corpus);
        if (corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, corpus.corpusName()).isPresent()) {
            throw new InvalidSettingDataException(I18n.tr("java.ui.ceCorpusExisteDeja"));
        }
        CorpusLinkEntity saved = corpusLinkJpaRepository.save(SettingMapper.toCorpusEntity(thesaurusId, corpus));
        log.info("Corpus {} créé pour le thésaurus {}", corpus.corpusName(), thesaurusId);
        return SettingMapper.toCorpus(saved);
    }

    @Transactional
    public ThesaurusCorpus updateCorpus(String thesaurusId, String currentName, ThesaurusCorpus corpus) {
        validateCorpus(corpus);
        CorpusLinkEntity existing = corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, currentName)
                .orElseThrow(() -> new InvalidSettingDataException(I18n.tr("java.svc.corpusIntrouvable", currentName)));

        if (!currentName.equalsIgnoreCase(corpus.corpusName())
                && corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, corpus.corpusName()).isPresent()) {
            throw new InvalidSettingDataException(I18n.tr("java.ui.ceCorpusExisteDeja"));
        }

        if (!currentName.equals(corpus.corpusName())) {
            corpusLinkJpaRepository.updateCorpusName(corpus.corpusName(), currentName, thesaurusId);
            existing = corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, corpus.corpusName())
                    .orElseThrow(() -> new InvalidSettingDataException(I18n.tr("java.svc.corpusIntrouvableApresRenommage")));
        }

        SettingMapper.applyCorpus(existing, corpus);
        CorpusLinkEntity saved = corpusLinkJpaRepository.save(existing);
        log.info("Corpus {} mis à jour pour le thésaurus {}", corpus.corpusName(), thesaurusId);
        return SettingMapper.toCorpus(saved);
    }

    @Transactional
    public ThesaurusCorpus setCorpusActive(String thesaurusId, String corpusName, boolean active) {
        CorpusLinkEntity existing = corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, corpusName)
                .orElseThrow(() -> new InvalidSettingDataException(I18n.tr("java.svc.corpusIntrouvable", corpusName)));
        existing.setActive(active);
        CorpusLinkEntity saved = corpusLinkJpaRepository.save(existing);
        log.info("Corpus {} {} pour le thésaurus {}", corpusName, active ? "activé" : "désactivé", thesaurusId);
        return SettingMapper.toCorpus(saved);
    }

    @Transactional
    public void deleteCorpus(String thesaurusId, String corpusName) {
        if (corpusLinkJpaRepository.findByIdThesaurusAndCorpusName(thesaurusId, corpusName).isEmpty()) {
            throw new InvalidSettingDataException(I18n.tr("java.svc.corpusIntrouvable", corpusName));
        }
        corpusLinkJpaRepository.deleteByIdThesaurusAndCorpusName(thesaurusId, corpusName);
        log.info("Corpus {} supprimé pour le thésaurus {}", corpusName, thesaurusId);
    }

    public void validateCorpus(ThesaurusCorpus corpus) {
        if (corpus == null || StringUtils.isBlank(corpus.corpusName())) {
            throw new InvalidSettingDataException(I18n.tr("java.ui.nomCorpusEstObligatoire"));
        }
        if (StringUtils.isBlank(corpus.uriLink())) {
            throw new InvalidSettingDataException(I18n.tr("java.ui.uriLienEstObligatoire"));
        }
        if (!corpus.onlyUriLink() && StringUtils.isBlank(corpus.uriCount())) {
            throw new InvalidSettingDataException(I18n.tr("java.ui.uriPourComptageEstObligatoire"));
        }
    }
}
