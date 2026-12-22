package rs.elan.app.common;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

/**
 * Visitors of the website get messages in the language the page asks for. Staff always get Serbian, whatever
 * language their browser is set to.
 */
@Component(DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME)
class VisitorLocaleResolver extends AcceptHeaderLocaleResolver {

    private static final Locale SERBIAN = Locale.of("sr");

    VisitorLocaleResolver() {
        setSupportedLocales(List.of(SERBIAN, Locale.of("en"), Locale.of("ru"), Locale.of("uk")));
        setDefaultLocale(SERBIAN);
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/public/") ? super.resolveLocale(request) : SERBIAN;
    }
}
