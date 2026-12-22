package rs.elan.app.common;

import org.springframework.http.HttpStatus;

/** An expected failure with a message key from messages.properties and, optionally, the field it is about. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String messageKey;
    private final String field;

    private ApiException(HttpStatus status, String messageKey, String field) {
        super(messageKey);
        this.status = status;
        this.messageKey = messageKey;
        this.field = field;
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "error.not-found", null);
    }

    public static ApiException conflict(String messageKey) {
        return new ApiException(HttpStatus.CONFLICT, messageKey, null);
    }

    /** A service that we depend on failed. */
    public static ApiException badGateway(String messageKey) {
        return new ApiException(HttpStatus.BAD_GATEWAY, messageKey, null);
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "error.forbidden", null);
    }

    public static ApiException tooManyRequests() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "error.too-many-requests", null);
    }

    public static ApiException unauthorized(String messageKey) {
        return new ApiException(HttpStatus.UNAUTHORIZED, messageKey, null);
    }

    public static ApiException invalidField(String field, String messageKey) {
        return new ApiException(HttpStatus.BAD_REQUEST, messageKey, field);
    }

    /** Names the problem for programs, for example "slot-taken". */
    public String code() {
        return codeOf(messageKey);
    }

    static String codeOf(String messageKey) {
        return messageKey.substring(messageKey.indexOf('.') + 1);
    }

    HttpStatus status() {
        return status;
    }

    String messageKey() {
        return messageKey;
    }

    String field() {
        return field;
    }
}
