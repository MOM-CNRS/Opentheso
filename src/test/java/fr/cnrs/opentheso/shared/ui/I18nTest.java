package fr.cnrs.opentheso.shared.ui;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class I18nTest {

    @Test
    void sansContexteUtilisateur_leFrancaisEstUtilise() {
        assertThat(I18n.tr("java.ui.alignementAjoute")).isEqualTo("Alignement ajouté");
    }

    @Test
    void traduitDansLaLangueDemandee() {
        assertThat(I18n.trIn("en", "java.ui.alignementAjoute")).isEqualTo("Alignment added");
        assertThat(I18n.trIn("de", "java.ui.alignementAjoute")).isEqualTo("Alignment hinzugefügt");
    }

    @Test
    void lesArgumentsSontInseresSansMiseEnFormeLocale() {
        assertThat(I18n.trIn("fr", "java.ui.conceptsChanges", 12345)).isEqualTo("Concepts changés: 12345");
        assertThat(I18n.trIn("en", "java.ui.conceptsChanges", 12345)).isEqualTo("Concepts changed: 12345");
    }

    @Test
    void lesApostrophesSontConserveesAvecArguments() {
        assertThat(I18n.trIn("fr", "java.ui.nomFacetteExisteDeja", "Lieux"))
                .isEqualTo("Le nom de la facette 'Lieux' existe déjà !");
    }

    @Test
    void cleInconnue_renvoieLaCle_etLangueInconnue_retombeSurLeFrancais() {
        assertThat(I18n.tr("cle.inexistante")).isEqualTo("cle.inexistante");
        assertThat(I18n.trIn("xx", "java.ui.alignementAjoute")).isEqualTo("Alignement ajouté");
    }
}
