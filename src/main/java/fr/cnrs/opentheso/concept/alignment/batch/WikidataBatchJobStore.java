package fr.cnrs.opentheso.concept.alignment.batch;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionBindingListener;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.Serializable;
import java.util.concurrent.ConcurrentHashMap;

/** Un enrichissement par lot par session HTTP ; libéré (et interrompu) à la fin de la session. */
@Service
public class WikidataBatchJobStore {

    private static final String SESSION_KEY = "wikidataBatch.job";
    private static final ConcurrentHashMap<String, WikidataBatchJob> JOBS = new ConcurrentHashMap<>();

    public WikidataBatchJob current() {
        HttpSession session = currentSession();
        if (session == null) {
            return new WikidataBatchJob();
        }
        String sessionId = session.getId();
        if (session.getAttribute(SESSION_KEY) == null) {
            session.setAttribute(SESSION_KEY, new SessionBinding(sessionId));
        }
        return JOBS.computeIfAbsent(sessionId, id -> new WikidataBatchJob());
    }

    static void remove(String sessionId) {
        if (sessionId == null) {
            return;
        }
        WikidataBatchJob job = JOBS.remove(sessionId);
        if (job != null) {
            job.reset();
        }
    }

    private static HttpSession currentSession() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return null;
        }
        return servletAttributes.getRequest().getSession(true);
    }

    static final class SessionBinding implements HttpSessionBindingListener, Serializable {
        private static final long serialVersionUID = 1L;
        private final String sessionId;

        SessionBinding(String sessionId) {
            this.sessionId = sessionId;
        }

        @Override
        public void valueUnbound(HttpSessionBindingEvent event) {
            remove(sessionId);
        }
    }
}
