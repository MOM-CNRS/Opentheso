package fr.cnrs.opentheso.ws.openapi.exception;

/** Cible d'une relation (broader, narrower, related…) introuvable dans le thésaurus. */
public class RelatedConceptNotFoundException extends RuntimeException {
    public RelatedConceptNotFoundException(String relation, String target, String idThesaurus) {
        super("The " + relation + " target " + target + " is not a concept of thesaurus " + idThesaurus
                + " (expected a concept identifier, its Opentheso URI or its ARK)");
    }
}
