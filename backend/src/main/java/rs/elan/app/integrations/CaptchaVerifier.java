package rs.elan.app.integrations;

/** Tells people from programs on the public forms. */
public interface CaptchaVerifier {

    /** {@code token} is what the CAPTCHA in the visitor's browser returned, or null when it sent none. */
    boolean isHuman(String token);
}
