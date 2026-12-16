package fr.cnrs.opentheso.stats.intercept;

import fr.cnrs.opentheso.stats.service.ConsultationViewLogger;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class ApiStatInterceptor implements HandlerInterceptor {

    private final ConsultationViewLogger consultationViewLogger;

    public ApiStatInterceptor(ConsultationViewLogger consultationViewLogger) {
        this.consultationViewLogger = consultationViewLogger;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (isCounted(request.getRequestURI())) {
            consultationViewLogger.logApiCall(request);
        }
        return true;
    }

    /** Appel d'API compté dans les stats. Le ping (supervision) n'est pas un usage : il n'est pas compté. */
    static boolean isCounted(String uri) {
        return uri != null && (uri.contains("/openapi") || uri.contains("/api/v2")) && !isPing(uri);
    }

    static boolean isPing(String uri) {
        String path = uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
        return path.endsWith("/openapi/v1/ping");
    }
}
