package fr.cnrs.opentheso.shared.ui;

import jakarta.faces.context.FacesContext;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Traduction des messages produits côté Java (beans, services).
 * <p>
 * La langue est celle de l'interface de l'utilisateur ({@link LocaleBean} en session) ;
 * hors requête utilisateur (tests, tâches de fond, API), le français est utilisé.
 * Les arguments sont insérés tels quels (sans mise en forme locale des nombres),
 * comme le ferait une concaténation.
 */
public final class I18n {

    private static final String DEFAULT_LANG = "fr";
    private static final String SESSION_ATTRIBUTE = "scopedTarget.localeBean";
    private static final Map<String, Properties> BUNDLES = new ConcurrentHashMap<>();
    private static final Map<String, String> JSON_CACHE = new ConcurrentHashMap<>();

    private I18n() {
    }

    /** Message traduit dans la langue de l'interface ; {0}, {1}… remplacés par les arguments. */
    public static String tr(String key, Object... args) {
        return format(lookup(currentLang(), key), args);
    }

    /** Message traduit dans une langue donnée (code fr, en, es, de, ar). */
    public static String trIn(String lang, String key, Object... args) {
        return format(lookup(lang == null ? DEFAULT_LANG : lang.toLowerCase(), key), args);
    }

    /** Code de la langue d'interface courante (fr par défaut). */
    public static String currentLanguage() {
        return currentLang();
    }

    /**
     * Messages dont la clé commence par {@code prefix}, au format d'un objet JSON
     * (langue demandée, repli français), pour le dictionnaire JavaScript.
     */
    public static String json(String lang, String prefix) {
        String code = lang == null ? DEFAULT_LANG : lang.toLowerCase();
        return JSON_CACHE.computeIfAbsent(code + "|" + prefix, ignored -> buildJson(code, prefix));
    }

    private static String buildJson(String lang, String prefix) {
        Map<String, String> values = new java.util.TreeMap<>();
        bundle(DEFAULT_LANG).forEach((k, v) -> {
            if (k.toString().startsWith(prefix)) {
                values.put(k.toString(), v.toString());
            }
        });
        bundle(lang).forEach((k, v) -> {
            if (k.toString().startsWith(prefix)) {
                values.put(k.toString(), v.toString());
            }
        });
        StringBuilder out = new StringBuilder("{");
        values.forEach((k, v) -> {
            if (out.length() > 1) {
                out.append(',');
            }
            out.append(jsonString(k)).append(':').append(jsonString(v));
        });
        return out.append('}').toString();
    }

    private static String jsonString(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '<' -> out.append("\\u003c");
                case '>' -> out.append("\\u003e");
                case '&' -> out.append("\\u0026");
                case '\u2028' -> out.append("\\u2028");
                case '\u2029' -> out.append("\\u2029");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    static String currentLang() {
        Object bean = null;
        try {
            FacesContext context = FacesContext.getCurrentInstance();
            if (context != null && context.getExternalContext() != null) {
                bean = context.getExternalContext().getSessionMap().get(SESSION_ATTRIBUTE);
            }
            if (bean == null) {
                RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
                if (attributes != null) {
                    bean = attributes.getAttribute(SESSION_ATTRIBUTE, RequestAttributes.SCOPE_SESSION);
                }
            }
        } catch (RuntimeException ignored) {
            // Pas de contexte de requête : langue par défaut.
        }
        return bean instanceof LocaleBean locale ? locale.getIdLangue() : DEFAULT_LANG;
    }

    private static String lookup(String lang, String key) {
        String value = bundle(lang).getProperty(key);
        if (value == null && !DEFAULT_LANG.equals(lang)) {
            value = bundle(DEFAULT_LANG).getProperty(key);
        }
        return value == null ? key : value;
    }

    private static String format(String pattern, Object... args) {
        if (args == null || args.length == 0) {
            return pattern;
        }
        Object[] plain = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            plain[i] = args[i] == null ? "null" : String.valueOf(args[i]);
        }
        return MessageFormat.format(pattern, plain);
    }

    private static Properties bundle(String lang) {
        return BUNDLES.computeIfAbsent(lang, I18n::load);
    }

    private static Properties load(String lang) {
        Properties properties = new Properties();
        try (InputStream in = I18n.class.getResourceAsStream("/language/site_" + lang + ".properties")) {
            if (in != null) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // Fichier illisible : clé renvoyée telle quelle.
        }
        return properties;
    }
}
