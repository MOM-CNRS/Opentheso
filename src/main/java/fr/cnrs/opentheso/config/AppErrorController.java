package fr.cnrs.opentheso.config;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Page d'erreur de l'application (remplace la « Whitelabel Error Page » de Spring).
 * <p>
 * Aucun détail technique n'est montré (ni message d'exception, ni pile d'appels) : l'erreur complète part
 * dans le journal de l'application avec une référence courte, que la page affiche pour la retrouver.
 * La page est produite ici, sans JSF, pour s'afficher même quand c'est le rendu JSF qui a échoué.
 * Les appels d'API reçoivent du JSON.
 */
@Slf4j
@Controller
public class AppErrorController implements ErrorController {

    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @RequestMapping("/error")
    public ResponseEntity<?> error(HttpServletRequest request) {
        int status = statusOf(request);
        String path = StringUtils.defaultString((String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI),
                request.getRequestURI());
        String reference = UUID.randomUUID().toString().substring(0, 8);
        Throwable error = (Throwable) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        if (status >= 500) {
            log.error("Erreur {} [ref {}] sur {}", status, reference, path, error);
        } else if (status == 404) {
            // Les robots qui scannent le serveur (.env, .git, wp-config…) produisent des rafales de 404 : en DEBUG pour ne pas noyer le journal.
            log.debug("Erreur {} [ref {}] sur {}", status, reference, path);
        } else {
            log.info("Erreur {} [ref {}] sur {}", status, reference, path);
        }
        if (wantsJson(request, path)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", status);
            body.put("error", HttpStatus.resolve(status) == null ? "Error" : HttpStatus.valueOf(status).getReasonPhrase());
            body.put("path", path);
            body.put("reference", reference);
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
        }
        String context = StringUtils.defaultString(request.getContextPath());
        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .body(page(status, reference, context, english(request)));
    }

    static int statusOf(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (code instanceof Integer value && value >= 400) {
            return value;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    static boolean wantsJson(HttpServletRequest request, String path) {
        String accept = StringUtils.defaultString(request.getHeader("Accept"));
        if (accept.contains(MediaType.TEXT_HTML_VALUE)) {
            return false;
        }
        String p = StringUtils.defaultString(path);
        return p.contains("/api/") || p.contains("/openapi/") || p.contains("/graphql")
                || accept.contains(MediaType.APPLICATION_JSON_VALUE);
    }

    private static boolean english(HttpServletRequest request) {
        Locale locale = request.getLocale();
        return locale != null && !"fr".equalsIgnoreCase(locale.getLanguage());
    }

    /** Textes de la page selon le code : un titre, une phrase (avec un peu d'humour), un clin d'œil. */
    record Wording(String title, String text, String wink) {
    }

    static Wording wording(int status, boolean english) {
        if (status == 404) {
            return english
                    ? new Wording("This page has no preferred label",
                    "We searched every branch, broader and narrower: this page is not in our thesaurus.",
                    "skos:notFound — a relation we would rather not use.")
                    : new Wording("Cette page n'a pas de terme préféré",
                    "Nous avons cherché dans toutes les branches, génériques comme spécifiques : elle n'est pas dans notre thésaurus.",
                    "skos:introuvable — une relation qu'on préférerait ne pas utiliser.");
        }
        if (status == 401 || status == 403) {
            return english
                    ? new Wording("This branch is private",
                    "You need the right access to go further. Sign in, or ask an administrator.",
                    "Even librarians have a staff-only shelf.")
                    : new Wording("Cette branche est réservée",
                    "Il faut les bons droits pour aller plus loin. Connectez-vous, ou demandez à un administrateur.",
                    "Même les bibliothécaires ont une étagère « réservée au personnel ».");
        }
        if (status >= 500) {
            return english
                    ? new Wording("Oops, a branch snapped",
                    "Something went wrong on our side. It happens to the best thesauri — try again in a moment.",
                    "Our team of very serious librarians has been notified (and is now looking for the right broader term).")
                    : new Wording("Oups, une branche a cassé",
                    "Quelque chose s'est mal passé de notre côté. Ça arrive aux meilleurs thésaurus : réessayez dans un instant.",
                    "Notre équipe de bibliothécaires très sérieux est prévenue (et cherche déjà le bon terme générique).");
        }
        return english
                ? new Wording("That did not go as planned", "The request could not be processed.", "Let us start again from the top concept.")
                : new Wording("Ça ne s'est pas passé comme prévu", "La demande n'a pas pu être traitée.", "Repartons du concept de tête.");
    }

    static String page(int status, String reference, String context, boolean english) {
        Wording w = wording(status, english);
        String home = context + "/";
        String back = english ? "Back to home" : "Retour à l'accueil";
        String ref = english ? "Reference" : "Référence";
        String at = LocalDateTime.now().format(AT);
        return """
                <!doctype html>
                <html lang="%s">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <meta name="robots" content="noindex">
                <title>OpenTheso — %s</title>
                <style>
                :root{--bg:#f4f5f3;--card:#fff;--ink:#16191c;--ink-3:#5b6168;--ink-4:#8a9096;--line:#e6e8e6;--accent:#1f7a5c;--accent-soft:#e7f2ed;--leaf:#9fd3bd;--warn:#d9822b}
                @media (prefers-color-scheme:dark){:root{--bg:#121514;--card:#1b1f1d;--ink:#eef1ef;--ink-3:#a3aaa6;--ink-4:#7c847f;--line:#2c322f;--accent:#5fc39b;--accent-soft:#1f2e28;--leaf:#2f6b53;--warn:#e9a25c}}
                *{box-sizing:border-box}
                body{margin:0;min-height:100vh;display:grid;place-items:center;padding:24px 16px;background:var(--bg);color:var(--ink);
                  font:15px/1.55 "IBM Plex Sans",system-ui,-apple-system,"Segoe UI",sans-serif}
                .card{width:100%%;max-width:540px;background:var(--card);border:1px solid var(--line);border-radius:18px;padding:34px 30px 26px;text-align:center}
                svg.tree{width:190px;height:150px;display:block;margin:0 auto 6px}
                .tree .trunk,.tree .branch{stroke:var(--accent);stroke-width:4;stroke-linecap:round;fill:none}
                .tree .node{fill:var(--card);stroke:var(--accent);stroke-width:3}
                .tree .node.on{fill:var(--accent)}
                .tree .leaf{fill:var(--leaf)}
                .tree .broken{stroke:var(--warn);stroke-width:4;stroke-linecap:round;fill:none}
                .tree .fall{transform-origin:150px 58px;animation:fall 2.6s ease-in-out infinite alternate}
                @keyframes fall{from{transform:rotate(-4deg)}to{transform:rotate(9deg)}}
                @media (prefers-reduced-motion:reduce){.tree .fall{animation:none}}
                .code{display:inline-block;font:700 12px/1 "IBM Plex Mono",ui-monospace,monospace;letter-spacing:.08em;color:var(--accent);
                  background:var(--accent-soft);border-radius:999px;padding:5px 10px}
                h1{font-size:23px;line-height:1.25;margin:14px 0 8px}
                p{margin:0 auto;max-width:42ch;color:var(--ink-3)}
                .wink{margin-top:12px;font-size:13px;font-style:italic;color:var(--ink-4)}
                a.home{display:inline-flex;align-items:center;gap:8px;margin-top:24px;background:var(--accent);color:#fff;font-weight:600;font-size:14.5px;
                  border-radius:10px;padding:11px 18px;text-decoration:none}
                a.home:hover{filter:brightness(1.08)}
                a.home:focus-visible{outline:3px solid var(--accent-soft);outline-offset:3px}
                a.home svg{width:16px;height:16px;stroke:currentColor;fill:none;stroke-width:2.2;stroke-linecap:round;stroke-linejoin:round}
                .ref{margin-top:22px;font-size:12px;color:var(--ink-4)}
                .ref b{font-family:"IBM Plex Mono",ui-monospace,monospace;font-weight:600;color:var(--ink-3)}
                </style>
                </head>
                <body>
                <main class="card">
                  <svg class="tree" viewBox="0 0 200 150" aria-hidden="true">
                    <path class="trunk" d="M100 140V88"/>
                    <path class="branch" d="M100 88 56 58M100 88v-38"/>
                    <path class="broken" d="M100 88l22-14"/>
                    <circle class="node on" cx="100" cy="88" r="9"/>
                    <circle class="node" cx="56" cy="58" r="8"/>
                    <circle class="node" cx="100" cy="46" r="8"/>
                    <ellipse class="leaf" cx="44" cy="44" rx="7" ry="4" transform="rotate(-30 44 44)"/>
                    <ellipse class="leaf" cx="112" cy="32" rx="7" ry="4" transform="rotate(25 112 32)"/>
                    <g class="fall">
                      <path class="broken" d="M132 66l24-16"/>
                      <circle class="node" cx="160" cy="47" r="8"/>
                      <ellipse class="leaf" cx="172" cy="36" rx="7" ry="4" transform="rotate(20 172 36)"/>
                    </g>
                    <path class="branch" d="M70 140h60" opacity=".35"/>
                  </svg>
                  <span class="code">%s %d</span>
                  <h1>%s</h1>
                  <p>%s</p>
                  <p class="wink">%s</p>
                  <a class="home" href="%s"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 11 12 4l9 7"/><path d="M5 10v10h14V10"/></svg>%s</a>
                  <div class="ref">%s : <b>%s</b> · %s</div>
                </main>
                </body>
                </html>
                """.formatted(english ? "en" : "fr", w.title(), english ? "ERROR" : "ERREUR", status, w.title(), w.text(), w.wink(),
                escape(home), back, ref, reference, at);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
