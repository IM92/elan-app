package rs.elan.app.staff;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import rs.elan.app.common.StaffPrincipal;

final class StaffAuthentication {

    private StaffAuthentication() {
    }

    static Authentication of(Staff staff) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new StaffPrincipal(staff.getId(), staff.getCredentialsVersion()),
                null,
                staff.getRoles().stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList());
    }
}
