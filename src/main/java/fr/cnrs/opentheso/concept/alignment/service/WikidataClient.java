package fr.cnrs.opentheso.concept.alignment.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Accès en lecture à Wikidata (entité JSON) et à Wikimedia Commons (auteur / licence des images).
 */
@Slf4j
@Component
public class WikidataClient {

    public static final String COMMONS_FILE_PATH = "https://commons.wikimedia.org/wiki/Special:FilePath/";
    private static final Pattern ENTITY_ID = Pattern.compile("(?:^|[/=:#])(Q[1-9]\\d*)(?:$|[^\\d])");
    private static final String USER_AGENT = "Opentheso-thesaurus-manager/1.0 (alignment enrichment)";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RETRIES = 3;
    private static final long MAX_RETRY_WAIT_MS = 8000L;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Licence et auteur d'un fichier Commons. */
    public record CommonsFileInfo(String thumbUrl, String pageUrl, String artist, String license, String licenseUrl) {
    }

    /** {@code Q178401} depuis une URI Wikidata ({@code /entity/Q…}, {@code /wiki/Q…}), sinon vide. */
    public static Optional<String> entityId(String uri) {
        if (StringUtils.isBlank(uri) || !StringUtils.containsIgnoreCase(uri, "wikidata.org")) {
            return Optional.empty();
        }
        Matcher m = ENTITY_ID.matcher(uri.trim());
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }

    public static boolean isWikidataUri(String uri) {
        return entityId(uri).isPresent();
    }

    /** Nœud {@code entities.Qxxx} (suit les redirections d'entité). */
    public JsonNode fetchEntity(String entityId) throws IOException {
        JsonNode root = getJson("https://www.wikidata.org/wiki/Special:EntityData/" + entityId + ".json");
        JsonNode entities = root.path("entities");
        if (entities.has(entityId)) {
            return entities.get(entityId);
        }
        var it = entities.elements();
        if (it.hasNext()) {
            return it.next();
        }
        throw new IOException(I18n.tr("java.svc.entiteWikidataIntrouvable", entityId));
    }

    /** Auteur / licence / miniature pour chaque fichier (clé = nom tel que fourni). */
    public Map<String, CommonsFileInfo> fetchCommonsInfo(Collection<String> fileNames) {
        Map<String, CommonsFileInfo> result = new HashMap<>();
        if (fileNames == null || fileNames.isEmpty()) {
            return result;
        }
        String titles = fileNames.stream()
                .map(name -> "File:" + name)
                .collect(Collectors.joining("|"));
        String url = "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2"
                + "&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=320"
                + "&iiextmetadatafilter=Artist%7CLicenseShortName%7CLicenseUrl"
                + "&titles=" + URLEncoder.encode(titles, StandardCharsets.UTF_8);
        try {
            JsonNode pages = getJson(url).path("query").path("pages");
            Map<String, String> byNormalized = new HashMap<>();
            fileNames.forEach(name -> byNormalized.put(normalizeFileName(name), name));
            for (JsonNode page : pages) {
                String title = StringUtils.removeStart(page.path("title").asText(""), "File:");
                String original = byNormalized.get(normalizeFileName(title));
                JsonNode info = page.path("imageinfo").path(0);
                if (original == null || info.isMissingNode()) {
                    continue;
                }
                JsonNode meta = info.path("extmetadata");
                result.put(original, new CommonsFileInfo(
                        info.path("thumburl").asText(info.path("url").asText("")),
                        info.path("descriptionurl").asText(""),
                        plainText(meta.path("Artist").path("value").asText("")),
                        plainText(meta.path("LicenseShortName").path("value").asText("")),
                        meta.path("LicenseUrl").path("value").asText("")));
            }
        } catch (Exception e) {
            log.warn("Lecture des métadonnées Commons impossible : {}", e.getMessage());
        }
        return result;
    }

    /** Entité proposée par la recherche Wikidata. */
    public record EntityHit(String id, String label, String description) {
    }

    /**
     * Recherche d'entités par libellé ou alias ({@code wbsearchentities}), dans l'ordre de pertinence
     * de Wikidata. Libellés et descriptions sont rendus dans {@code lang} quand ils existent.
     */
    public List<EntityHit> searchEntities(String label, String lang, int limit) throws IOException {
        String value = StringUtils.trimToEmpty(label);
        if (value.isEmpty()) {
            return List.of();
        }
        String code = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(lang), "fr").toLowerCase(java.util.Locale.ROOT);
        String url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&type=item"
                + "&limit=" + Math.max(1, Math.min(limit, 20))
                + "&language=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                + "&uselang=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                + "&search=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
        List<EntityHit> hits = new ArrayList<>();
        for (JsonNode hit : getJson(url).path("search")) {
            String id = hit.path("id").asText("");
            if (id.isEmpty()) {
                continue;
            }
            hits.add(new EntityHit(id,
                    hit.path("label").asText(hit.path("match").path("text").asText(id)),
                    hit.path("description").asText("")));
        }
        return hits;
    }

    /** Comparaison de noms de fichiers Commons (espaces / soulignés, encodage, casse). */
    public static String normalizeFileName(String name) {
        String value = StringUtils.defaultString(name).trim();
        value = StringUtils.removeStartIgnoreCase(value, COMMONS_FILE_PATH);
        value = StringUtils.removeStartIgnoreCase(value, "http://commons.wikimedia.org/wiki/Special:FilePath/");
        try {
            value = java.net.URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            // valeur laissée telle quelle
        }
        return value.replace('_', ' ').trim().toLowerCase(java.util.Locale.ROOT);
    }

    private JsonNode getJson(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        try {
            // Wikimedia limite le débit (429) : on attend (Retry-After, sinon 1 s, 2 s, 4 s) avant de relancer.
            for (int attempt = 0; ; attempt++) {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int code = response.statusCode();
                if (code / 100 == 2) {
                    return MAPPER.readTree(response.body());
                }
                if ((code != 429 && code != 503) || attempt >= MAX_RETRIES) {
                    throw new IOException("HTTP " + code);
                }
                long waitMs = response.headers().firstValue("Retry-After")
                        .map(v -> {
                            try {
                                return Long.parseLong(v.trim()) * 1000L;
                            } catch (NumberFormatException ignored) {
                                return -1L;
                            }
                        })
                        .filter(v -> v >= 0)
                        .orElse(1000L << attempt);
                Thread.sleep(Math.min(waitMs, MAX_RETRY_WAIT_MS));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(I18n.tr("java.svc.requeteInterrompue"), e);
        }
    }

    private static String plainText(String html) {
        String text = StringUtils.defaultString(html).replaceAll("(?s)<[^>]*>", " ");
        text = StringEscapeUtils.unescapeHtml4(text);
        return text.replaceAll("\\s+", " ").trim();
    }
}
