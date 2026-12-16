package fr.cnrs.opentheso.models.skosapi;

import org.apache.commons.lang3.StringUtils;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.util.ModelBuilder;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.XSD;

import java.util.regex.Pattern;

/**
 * Notes SKOS avec leur source (ISO 25964 : la définition porte une source).
 * Sans source : littéral simple, comme toujours, lisible par tous les outils SKOS.
 * Avec source : note structurée, qui porte aussi les dates de la note
 * <pre>
 * &lt;concept&gt; skos:definition [ rdf:value "texte"@fr ; dcterms:source "référence" ;
 *                                dcterms:created "2024-01-15"^^xsd:date ; dcterms:modified "2025-03-02"^^xsd:date ] .
 * </pre>
 * La source est une IRI si c'est une adresse http(s), un littéral sinon.
 */
public final class SkosStructuredNotes {

    private static final Pattern HTTP_URI = Pattern.compile("^https?://\\S+$", Pattern.CASE_INSENSITIVE);

    private SkosStructuredNotes() {
    }

    public static void add(ModelBuilder builder, ValueFactory vf, String subjectUri, IRI predicate,
                           SKOSDocumentation doc) {
        add(builder, vf, subjectUri, predicate, doc, false);
    }

    /** {@code plainNotes} : toujours un littéral simple (option de compatibilité, API par défaut). */
    public static void add(ModelBuilder builder, ValueFactory vf, String subjectUri, IRI predicate,
                           SKOSDocumentation doc, boolean plainNotes) {
        Literal text = vf.createLiteral(doc.getText(), doc.getLanguage());
        String source = StringUtils.trimToNull(doc.getSource());
        if (plainNotes || source == null || StringUtils.isBlank(subjectUri)) {
            builder.add(predicate, text);
            return;
        }
        BNode note = vf.createBNode();
        builder.add(vf.createIRI(subjectUri), predicate, note);
        builder.add(note, RDF.VALUE, text);
        builder.add(note, DCTERMS.SOURCE, sourceValue(vf, source));
        addDate(builder, vf, note, DCTERMS.CREATED, doc.getCreated());
        addDate(builder, vf, note, DCTERMS.MODIFIED, doc.getModified());
    }

    private static void addDate(ModelBuilder builder, ValueFactory vf, BNode note, IRI predicate, java.util.Date date) {
        if (date != null) {
            builder.add(note, predicate, vf.createLiteral(formatDate(date), XSD.DATE));
        }
    }

    /** Même forme que les dates des concepts : {@code yyyy-MM-dd} (xsd:date). */
    public static String formatDate(java.util.Date date) {
        java.time.Instant instant = date instanceof java.sql.Date sqlDate
                ? sqlDate.toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
                : date.toInstant();
        return instant.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
    }

    /** Lit une date de note ({@code xsd:date}, {@code xsd:dateTime} ou texte commençant par {@code yyyy-MM-dd}). */
    public static java.util.Date parseDate(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String text = value.trim();
        try {
            return java.util.Date.from(java.time.OffsetDateTime.parse(text).toInstant());
        } catch (java.time.format.DateTimeParseException ignored) {
            // pas un dateTime avec fuseau
        }
        try {
            return java.util.Date.from(java.time.LocalDateTime.parse(text)
                    .atZone(java.time.ZoneId.systemDefault()).toInstant());
        } catch (java.time.format.DateTimeParseException ignored) {
            // pas un dateTime local
        }
        if (text.length() >= 10) {
            try {
                return java.util.Date.from(java.time.LocalDate.parse(text.substring(0, 10))
                        .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
            } catch (java.time.format.DateTimeParseException ignored) {
                // date illisible : ignorée
            }
        }
        return null;
    }

    public static Value sourceValue(ValueFactory vf, String source) {
        if (HTTP_URI.matcher(source).matches()) {
            try {
                return vf.createIRI(source);
            } catch (IllegalArgumentException ignored) {
                // IRI invalide : on garde le texte tel quel
            }
        }
        return vf.createLiteral(source);
    }
}
