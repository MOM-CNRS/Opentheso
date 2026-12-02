package fr.cnrs.opentheso.ws.api;

import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thésaurus visés par un appel de l'API publique, directement (identifiant) ou par un ARK ou un Handle.
 * Les redirections vers l'interface et l'administration des préférences ne sont pas concernées.
 */
record ThesaurusApiTargets(Set<String> thesaurusIds, Set<String> conceptArks, Set<String> groupArks, Set<String> handles) {

    private static final Pattern REDIRECT = Pattern.compile(
            "^/(?:openapi/v1/redirect|openapi/v2/public/redirect|api/theso|api/concept|api/ark:)(?:/|$).*");
    private static final Pattern LEGACY_DOT = Pattern.compile("^/api/[^/]+\\.[^/]+$");
    private static final Pattern LEGACY_PREF_LABEL = Pattern.compile("^/api/preflabel\\.[^/]+/([^/]+/[^/]+)\\.json$");
    private static final Pattern V1_PATH = Pattern.compile("^/openapi/v1/path/([^/]+)");
    private static final Pattern V2_PREVIEW = Pattern.compile("^/openapi/v2/public/reconciliation/preview/([^/]+)");
    private static final List<Pattern> CONCEPT_ARKS = List.of(
            Pattern.compile("^/openapi/v1/concept/ark:/([^/]+/[^/]+)"),
            Pattern.compile("^/openapi/v2/public/concepts/ark/([^/]+/[^/]+)/"),
            LEGACY_PREF_LABEL);
    private static final List<Pattern> GROUP_ARKS = List.of(
            Pattern.compile("^/openapi/v1/group/ark:/([^/]+/[^/]+)"),
            Pattern.compile("^/openapi/v2/public/groups/ark/([^/]+/[^/]+)"),
            Pattern.compile("^/api/group/([^/]+/[^/]+?)(?:\\.(?:rdf|json|jsonld|ttl))?$"));
    private static final Pattern V2_HANDLE = Pattern.compile("^/openapi/v2/public/concepts/handle/([^/]+/[^/]+)/");
    /** /api/{naan}/{ark}.rdf ou /api/{hdl}/{id}.rdf : même forme d'adresse. */
    private static final Pattern LEGACY_ARK_OR_HANDLE =
            Pattern.compile("^/api/([^/]+/[^/]+)\\.(?:rdf|json|jsonld|ttl)$");

    static ThesaurusApiTargets of(String rawPath, Function<String, String[]> parameters) {
        var targets = new ThesaurusApiTargets(
                new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
        String path = normalize(rawPath);
        if (!inScope(path)) {
            return targets;
        }
        targets.thesaurusIds.addAll(RestThesaurusTargets.thesaurusIds(path, parameters));
        add(targets.thesaurusIds, V1_PATH, path);
        add(targets.thesaurusIds, V2_PREVIEW, path);
        addLegacyDot(targets.thesaurusIds, path);
        CONCEPT_ARKS.forEach(pattern -> add(targets.conceptArks, pattern, path));
        GROUP_ARKS.forEach(pattern -> add(targets.groupArks, pattern, path));
        add(targets.handles, V2_HANDLE, path);
        if (!path.startsWith("/api/group/") && !path.startsWith("/api/v2/")) {
            add(targets.conceptArks, LEGACY_ARK_OR_HANDLE, path);
            add(targets.handles, LEGACY_ARK_OR_HANDLE, path);
        }
        addParameters(targets, path, parameters);
        return targets;
    }

    private static boolean inScope(String path) {
        if (REDIRECT.matcher(path).matches()) {
            return false;
        }
        return PublicApiGate.isOpenthesoApi(path)
                || LEGACY_DOT.matcher(path).matches()
                || LEGACY_PREF_LABEL.matcher(path).matches();
    }

    private static void addParameters(ThesaurusApiTargets targets, String path, Function<String, String[]> parameters) {
        if (path.equals("/api/all/theso") || path.equals("/api/jsonlist/theso")) {
            targets.thesaurusIds.addAll(values(parameters, "id"));
        }
        if (path.equals("/api/ark/allchilds")) {
            targets.conceptArks.addAll(values(parameters, "ark"));
        }
        if (path.equals("/api/searchwidgetbyark") || path.startsWith("/openapi/v1/concept/ark/fullpath")
                || path.startsWith("/openapi/v2/public/concepts/ark/fullpath")) {
            addArkList(targets.conceptArks, values(parameters, "q"));
            addArkList(targets.conceptArks, values(parameters, "ark"));
            addArkList(targets.conceptArks, values(parameters, "arkIds"));
        }
        if (path.equals("/api/search")) {
            for (String value : values(parameters, "q")) {
                int ark = value.indexOf("ark:/");
                if (ark >= 0) {
                    targets.conceptArks.add(value.substring(ark + 5).trim());
                }
            }
        }
        if (path.startsWith("/openapi/v1/concept/handle/")) {
            for (String handle : values(parameters, "handle")) {
                values(parameters, "idHandle").forEach(id -> targets.handles.add(handle + "/" + id));
            }
        }
    }

    private static void addLegacyDot(Set<String> ids, String path) {
        if (LEGACY_DOT.matcher(path).matches()) {
            String name = path.substring("/api/".length());
            ids.add(name.substring(0, name.indexOf('.')));
        }
    }

    private static void addArkList(Set<String> arks, List<String> values) {
        for (String value : values) {
            for (String ark : value.split(",")) {
                arks.add(ark.trim());
            }
        }
    }

    private static void add(Set<String> target, Pattern pattern, String path) {
        Matcher matcher = pattern.matcher(path);
        if (matcher.find()) {
            target.add(matcher.group(1));
        }
    }

    private static List<String> values(Function<String, String[]> parameters, String name) {
        String[] values = parameters.apply(name);
        return values == null ? List.of() : List.of(values);
    }

    /** Décode l'adresse : /thesaurus/%74h60 désigne aussi th60. */
    private static String normalize(String rawPath) {
        String path = rawPath.replaceAll(";[^/]*", "");
        try {
            path = UriUtils.decode(path, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            // séquence % invalide : la requête sera rejetée plus loin
        }
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }
}
