package fr.cnrs.opentheso.shared.io;

import org.eclipse.rdf4j.rio.RDFFormat;

import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;

public final class SkosRdfFormatSupport {

    private static final Pattern JSONLD_MARKER = Pattern.compile("\"@(context|id|graph|type)\"\\s*:");
    /** RDF/JSON : { "adresse" : { … */
    private static final Pattern RDFJSON_START = Pattern.compile("^\\{\\s*\"[^\"@]+:[^\"]*\"\\s*:\\s*\\{");

    private SkosRdfFormatSupport() {
    }

    public static ResolvedFormat resolveExportFormat(String formatCode) {
        return switch (formatCode == null ? "" : formatCode.toLowerCase()) {
            case "jsonld" -> new ResolvedFormat(RDFFormat.JSONLD, ".json");
            case "turtle" -> new ResolvedFormat(RDFFormat.TURTLE, ".ttl");
            case "json" -> new ResolvedFormat(RDFFormat.RDFJSON, ".json");
            default -> new ResolvedFormat(RDFFormat.RDFXML, ".rdf");
        };
    }

    public static RDFFormat resolveImportFormat(int typeImport) {
        return switch (typeImport) {
            case 1 -> RDFFormat.JSONLD;
            case 2 -> RDFFormat.TURTLE;
            case 3 -> RDFFormat.RDFJSON;
            default -> RDFFormat.RDFXML;
        };
    }

    /**
     * Les exports JSON-LD et RDF/JSON portent la même extension « .json » : si le contenu montre que l'autre
     * format a été choisi, il est corrigé. Les autres formats ne changent pas.
     *
     * @param head début du fichier
     */
    public static RDFFormat correctJsonFormat(RDFFormat chosen, String head) {
        String start = head == null ? "" : head.replace("\uFEFF", "").stripLeading();
        boolean jsonLd = start.startsWith("[") || JSONLD_MARKER.matcher(start).find();
        if (RDFFormat.RDFJSON.equals(chosen) && jsonLd) {
            return RDFFormat.JSONLD;
        }
        if (RDFFormat.JSONLD.equals(chosen) && !jsonLd && RDFJSON_START.matcher(start).find()) {
            return RDFFormat.RDFJSON;
        }
        return chosen;
    }

    public record ResolvedFormat(RDFFormat rdfFormat, String extension) {
    }

    public record ExportResult(byte[] content, String filename, String contentType) {
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof ExportResult that)) {
                return false;
            }
            return Arrays.equals(content, that.content)
                    && Objects.equals(filename, that.filename)
                    && Objects.equals(contentType, that.contentType);
        }

        @Override
        public int hashCode() {
            return Objects.hash(Arrays.hashCode(content), filename, contentType);
        }

        @Override
        public String toString() {
            return "ExportResult[filename=" + filename
                    + ", contentType=" + contentType
                    + ", bytes=" + (content == null ? 0 : content.length) + "]";
        }
    }
}
