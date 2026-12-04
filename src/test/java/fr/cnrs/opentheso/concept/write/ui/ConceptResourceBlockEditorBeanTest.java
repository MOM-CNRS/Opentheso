package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptExternalResourceItem;
import fr.cnrs.opentheso.concept.model.ConceptGpsPoint;
import fr.cnrs.opentheso.concept.model.ConceptImageItem;
import fr.cnrs.opentheso.concept.model.ConceptSummary;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.model.command.ReplaceGpsCoordinatesCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateExternalResourceCommand;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptMediaMutationService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptResourceBlockEditorBeanTest {

    @Mock
    private ThesaurusViewBean thesaurusViewBean;
    @Mock
    private ConceptMediaMutationService conceptMediaMutationService;
    @Mock
    private ConceptWritePolicy conceptWritePolicy;
    @Mock
    private UserSession userSession;
    @Mock
    private ConceptSelectionContext conceptSelectionContext;

    private ConceptResourceBlockEditorBean bean;
    private String ficheEditCard;

    @BeforeEach
    void setUp() {
        bean = new ConceptResourceBlockEditorBean(
                thesaurusViewBean,
                conceptMediaMutationService,
                conceptWritePolicy,
                userSession,
                conceptSelectionContext
        );
        lenient().when(conceptWritePolicy.canMutateMedia(eq(userSession), anyBoolean())).thenReturn(true);
        lenient().when(thesaurusViewBean.getId()).thenReturn("TH1");
        lenient().when(thesaurusViewBean.isSelectedConceptDeprecated()).thenReturn(false);
        lenient().when(userSession.getCurrentUserId()).thenReturn(7);
        lenient().when(userSession.getCurrentUsername()).thenReturn("alice");
        lenient().doAnswer(invocation -> {
            ficheEditCard = invocation.getArgument(0);
            return null;
        }).when(thesaurusViewBean).setFicheEditCard(nullable(String.class));
        lenient().when(thesaurusViewBean.getFicheEditCard()).thenAnswer(invocation -> ficheEditCard);
    }

    @Test
    void startEditing_copiesAllSections() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(fullDetail());

        bean.startEditing();

        assertTrue(bean.isEditing());
        assertTrue(bean.isEditingLinks());
        assertTrue(bean.isEditingImages());
        assertTrue(bean.isEditingGps());
        assertEquals(1, bean.getResourceRows().size());
        assertEquals("https://example.org/a", bean.getResourceRows().get(0).getUri());
        assertEquals(1, bean.getImageRows().size());
        assertEquals(4, bean.getImageRows().get(0).getId());
        assertEquals(1, bean.getGpsRows().size());
        assertEquals("48.85", bean.getGpsRows().get(0).getLatitude());
        verify(conceptSelectionContext).update("TH1", thesaurusViewBean.getSelectedConcept());
    }

    @Test
    void save_skipsWhenNotAuthorized() {
        when(conceptWritePolicy.canMutateMedia(userSession, false)).thenReturn(false);
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));

        bean.startEditingLinks();
        bean.save();

        verify(conceptMediaMutationService, never()).addExternalResource(any());
        assertFalse(bean.isEditable());
    }

    @Test
    void isEditing_resetsWhenAnotherConceptIsOpened() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));
        bean.startEditingLinks();
        assertTrue(bean.isEditing());

        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(
                "C2", List.of(), List.of(), List.of()));

        assertFalse(bean.isEditing());
    }

    @Test
    void save_updatesGpsOnly() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(
                List.of(new ConceptExternalResourceItem("https://example.org/a", "A")),
                List.of(new ConceptImageItem(4, "Photo", "CC", "Ada", "https://example.org/old.jpg")),
                List.of(new ConceptGpsPoint(48.85, 2.35, 1))
        ));
        when(conceptMediaMutationService.replaceGpsCoordinates(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditingGps();
        bean.getGpsRows().get(0).setLatitude("48.9");
        bean.getGpsRows().get(0).setLongitude("2.4");

        bean.save();

        ArgumentCaptor<ReplaceGpsCoordinatesCommand> gps = ArgumentCaptor.forClass(ReplaceGpsCoordinatesCommand.class);
        verify(conceptMediaMutationService).replaceGpsCoordinates(gps.capture());
        assertEquals("(48.9 2.4)", gps.getValue().coordinatesText());
        verify(conceptMediaMutationService, never()).addImage(any());
        verify(conceptMediaMutationService, never()).addExternalResource(any());
        assertEquals("Coordonnées GPS enregistrées", bean.getFlashMessage());
    }

    @Test
    void editingOneSectionNeverSavesTheOthers() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(
                List.of(new ConceptExternalResourceItem("https://example.org/a", "A")),
                List.of(new ConceptImageItem(4, "Photo", "CC", "Ada", "https://example.org/old.jpg")),
                List.of(new ConceptGpsPoint(48.85, 2.35, 1))
        ));
        when(conceptMediaMutationService.updateImage(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditingImages();
        assertTrue(bean.isEditingImages());
        assertFalse(bean.isEditingLinks());
        assertFalse(bean.isEditingGps());
        // Même si les autres sections changent en mémoire, elles ne sont pas affichées donc pas enregistrées
        bean.getResourceRows().clear();
        bean.getGpsRows().clear();
        bean.getImageRows().get(0).setName("Photo 2");

        bean.save();

        verify(conceptMediaMutationService).updateImage(any());
        verify(conceptMediaMutationService, never()).deleteExternalResource(any());
        verify(conceptMediaMutationService, never()).replaceGpsCoordinates(any());
        assertEquals("Images enregistrées", bean.getFlashMessage());
    }

    @Test
    void blockPencilStillOpensTheThreeSections() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));

        bean.startEditing();

        assertTrue(bean.isEditingLinks());
        assertTrue(bean.isEditingImages());
        assertTrue(bean.isEditingGps());
    }

    @Test
    void save_keepsSeveralGpsPoints() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));
        when(conceptMediaMutationService.replaceGpsCoordinates(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditing();
        bean.setGpsPayload("48.85\t2.35\n48.9\t2.4");
        bean.save();

        ArgumentCaptor<ReplaceGpsCoordinatesCommand> gps = ArgumentCaptor.forClass(ReplaceGpsCoordinatesCommand.class);
        verify(conceptMediaMutationService).replaceGpsCoordinates(gps.capture());
        assertEquals("(48.85 2.35, 48.9 2.4)", gps.getValue().coordinatesText());
    }

    @Test
    void save_sendsEachPartWithItsShape() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));
        when(conceptMediaMutationService.replaceGpsCoordinates(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditing();
        bean.setGpsPayload("48.85\t2.35\t0\tline\n48.9\t2.4\t0\tline\n45.1\t5.2\t1\tpoint");
        bean.save();

        ArgumentCaptor<ReplaceGpsCoordinatesCommand> gps = ArgumentCaptor.forClass(ReplaceGpsCoordinatesCommand.class);
        verify(conceptMediaMutationService).replaceGpsCoordinates(gps.capture());
        assertEquals("line(48.85 2.35, 48.9 2.4) points(45.1 5.2)", gps.getValue().coordinatesText());
    }

    @Test
    void save_skipsUnchangedMultiPartGeometry() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of(
                new ConceptGpsPoint(48.85, 2.35, 1, 0, "line"),
                new ConceptGpsPoint(48.9, 2.4, 2, 0, "line"))));

        bean.startEditing();
        bean.setGpsPayload("48.85\t2.35\t0\tline\n48.9\t2.4\t0\tline");
        bean.save();

        verify(conceptMediaMutationService, never()).replaceGpsCoordinates(any());
    }

    @Test
    void save_appliesPayloads() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(), List.of(), List.of()));
        when(conceptMediaMutationService.addExternalResource(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditing();
        bean.setLinksPayload("\thttps://example.org/p\tPortail");
        bean.setImagesPayload("\t\t\t\t");
        bean.setGpsPayload("\t");
        bean.save();

        ArgumentCaptor<AddExternalResourceCommand> added = ArgumentCaptor.forClass(AddExternalResourceCommand.class);
        verify(conceptMediaMutationService).addExternalResource(added.capture());
        assertEquals("https://example.org/p", added.getValue().uri());
        assertEquals("Portail", added.getValue().description());
        verify(conceptMediaMutationService, never()).addImage(any());
        verify(conceptMediaMutationService, never()).replaceGpsCoordinates(any());
        assertFalse(bean.isEditing());
    }

    @Test
    void save_clearsLinksWhenJsSendsEmptySentinel() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(
                List.of(new ConceptExternalResourceItem("https://example.org/old", "Ancien")),
                List.of(),
                List.of()
        ));
        when(conceptMediaMutationService.deleteExternalResource(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditing();
        bean.setLinksPayload("__none__");
        bean.setImagesPayload("__none__");
        bean.setGpsPayload("__none__");
        bean.save();

        verify(conceptMediaMutationService).deleteExternalResource(any());
        assertFalse(bean.isEditing());
    }

    private ConceptDetail fullDetail() {
        return detail(
                List.of(new ConceptExternalResourceItem("https://example.org/a", "Site A")),
                List.of(new ConceptImageItem(4, "Photo", "CC-BY", "Ada", "https://example.org/p.jpg")),
                List.of(new ConceptGpsPoint(48.85, 2.35, 1))
        );
    }

    private static ConceptDetail detail(
            List<ConceptExternalResourceItem> resources,
            List<ConceptImageItem> images,
            List<ConceptGpsPoint> gps
    ) {
        return detail("C1", resources, images, gps);
    }

    private static ConceptDetail detail(
            String id,
            List<ConceptExternalResourceItem> resources,
            List<ConceptImageItem> images,
            List<ConceptGpsPoint> gps
    ) {
        var summary = new ConceptSummary(id, "TH1", "Chat", "fr", "D", "", "concept", "", "", "", "");
        return new ConceptDetail(
                summary,
                List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(List.of()),
                images,
                gps,
                resources,
                List.of(),
                List.of(),
                null,
                "",
                ""
        );
    }
}
