package fr.cnrs.opentheso.toolbox.persistence;

import fr.cnrs.opentheso.entites.Thesaurus;
import fr.cnrs.opentheso.repositories.ConceptFacetRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThesaurusIdentifierPersistenceTest {

    private ThesaurusRepository thesaurusRepository;
    private TermRepository termRepository;
    private PreferencesRepository preferencesRepository;
    private ConceptRepository conceptRepository;
    private ConceptFacetRepository conceptFacetRepository;
    private ThesaurusIdentifierPersistence persistence;
    private EntityManager entityManager;
    private Query query;

    /** Un faux dépôt par paramètre du constructeur : une table oubliée ferait échouer le test. */
    @BeforeEach
    void setUp() throws Exception {
        var constructor = ThesaurusIdentifierPersistence.class.getConstructors()[0];
        Map<Class<?>, Object> mocks = new HashMap<>();
        Object[] args = new Object[constructor.getParameterCount()];
        for (int i = 0; i < args.length; i++) {
            Class<?> type = constructor.getParameterTypes()[i];
            args[i] = mocks.computeIfAbsent(type, Mockito::mock);
        }
        persistence = (ThesaurusIdentifierPersistence) constructor.newInstance(args);
        thesaurusRepository = (ThesaurusRepository) mocks.get(ThesaurusRepository.class);
        termRepository = (TermRepository) mocks.get(TermRepository.class);
        preferencesRepository = (PreferencesRepository) mocks.get(PreferencesRepository.class);
        conceptRepository = (ConceptRepository) mocks.get(ConceptRepository.class);
        conceptFacetRepository = (ConceptFacetRepository) mocks.get(ConceptFacetRepository.class);
        entityManager = Mockito.mock(EntityManager.class);
        query = Mockito.mock(Query.class);
        Mockito.lenient().when(entityManager.createNativeQuery(any(String.class))).thenReturn(query);
        Mockito.lenient().when(query.setParameter(any(String.class), any())).thenReturn(query);
        org.springframework.test.util.ReflectionTestUtils.setField(persistence, "entityManager", entityManager);
    }

    @Test
    void renamesEveryTableWhenTheNewIdIsFree() {
        when(thesaurusRepository.findById("pactols")).thenReturn(Optional.empty());

        assertTrue(persistence.changeIdentifier("th60", "pactols"));

        verify(thesaurusRepository).updateThesaurusId("pactols", "th60");
        verify(termRepository).updateThesaurusId("pactols", "th60");
        verify(preferencesRepository).updateThesaurusId("pactols", "th60");
        verify(conceptRepository).updateThesaurusId("pactols", "th60");
        verify(conceptFacetRepository).updateThesaurusId("pactols", "th60");
        for (String sql : ThesaurusIdentifierPersistence.OTHER_TABLES_SQL) {
            verify(entityManager).createNativeQuery(sql);
        }
        verify(query, Mockito.times(ThesaurusIdentifierPersistence.OTHER_TABLES_SQL.length)).executeUpdate();
    }

    @Test
    void changesNothingWhenTheNewIdIsTaken() {
        when(thesaurusRepository.findById("th17")).thenReturn(Optional.of(Thesaurus.builder().idThesaurus("th17").build()));

        assertFalse(persistence.changeIdentifier("th60", "th17"));

        verify(thesaurusRepository, never()).updateThesaurusId(any(), any());
        verify(conceptRepository, never()).updateThesaurusId(any(), any());
        verify(entityManager, never()).createNativeQuery(any(String.class));
    }
}
