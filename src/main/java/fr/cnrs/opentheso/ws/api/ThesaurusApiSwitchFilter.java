package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.setting.service.ThesaurusApiSwitch;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Coupe l'API REST d'un thésaurus quand sa préférence « Service Web (API REST) » est désactivée.
 * Comme l'interrupteur de l'instance, la règle vaut pour tous, clé API ou non.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 35)
@RequiredArgsConstructor
public class ThesaurusApiSwitchFilter extends OncePerRequestFilter {

    private final ThesaurusApiSwitch thesaurusApiSwitch;
    private final ThesaurusApiTargetResolver targetResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!"OPTIONS".equals(request.getMethod()) && thesaurusApiSwitch.anyDisabled(targetResolver.thesaurusIds(request))) {
            RestThesaurusAccess access = RestThesaurusAccess.API_DISABLED;
            response.setStatus(access.status());
            PublicApiGateFilter.noStore(response);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(access.body());
            return;
        }
        chain.doFilter(request, response);
    }
}
