package rs.elan.app.staff;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import rs.elan.app.common.StaffPrincipal;

/**
 * Checks the signed-in person against the database on every request, so that a role change,
 * a deactivation or a password reset takes effect at once and not at the next login.
 */
class CurrentStaffFilter extends OncePerRequestFilter {

    private final StaffRepository repository;

    CurrentStaffFilter(StaffRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof StaffPrincipal principal) {
            Optional<Staff> staff = repository.findById(principal.id())
                    .filter(Staff::isActive)
                    .filter(s -> s.getCredentialsVersion() == principal.credentialsVersion());
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            staff.map(StaffAuthentication::of).ifPresent(context::setAuthentication);
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }
}
