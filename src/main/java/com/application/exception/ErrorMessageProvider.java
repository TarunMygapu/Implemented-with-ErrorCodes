package com.application.exception;

import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ErrorMessageProvider {

    private final MessageSource messageSource;

    // Map constraint names -> error codes (extend as needed)
    private static final Map<String, ErrorCode> CONSTRAINT_TO_CODE = Map.ofEntries(
            Map.entry("sce_app_distrubution_acdc_year_id_nn",       ErrorCode.REQUIRED_FIELD_MISSING),
            Map.entry("sce_app_distrubution_acdc_year_id_not_null", ErrorCode.REQUIRED_FIELD_MISSING),
            Map.entry("sce_app_distrubution_acdc_year_id_check",    ErrorCode.REQUIRED_FIELD_MISSING),
            Map.entry("uk_employee_email",                          ErrorCode.DUPLICATE_RECORD)
    );

    // Map APP code -> HTTP fallback (if code.* message missing)
    private static final Map<String, HttpStatus> CODE_TO_STATUS = Map.ofEntries(
            // 5xx
            Map.entry(ErrorCode.INTERNAL_ERROR.value(),       HttpStatus.INTERNAL_SERVER_ERROR),
            Map.entry(ErrorCode.SERVICE_UNAVAILABLE.value(),  HttpStatus.SERVICE_UNAVAILABLE),
            Map.entry(ErrorCode.TIMEOUT.value(),              HttpStatus.GATEWAY_TIMEOUT),
            Map.entry(ErrorCode.CONFIGURATION_ERROR.value(),  HttpStatus.INTERNAL_SERVER_ERROR),
            Map.entry(ErrorCode.DATA_ACCESS_ERROR.value(),    HttpStatus.INTERNAL_SERVER_ERROR),

            // 4xx
            Map.entry(ErrorCode.BAD_REQUEST.value(),          HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.NOT_FOUND.value(),            HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.VALIDATION_FAILED.value(),    HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.DB_CONSTRAINT.value(),        HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.UNAUTHORIZED.value(),         HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.FORBIDDEN.value(),            HttpStatus.FORBIDDEN),
            Map.entry(ErrorCode.METHOD_NOT_ALLOWED.value(),   HttpStatus.METHOD_NOT_ALLOWED),
            Map.entry(ErrorCode.UNSUPPORTED_MEDIA_TYPE.value(), HttpStatus.UNSUPPORTED_MEDIA_TYPE),
            Map.entry(ErrorCode.PAYLOAD_TOO_LARGE.value(),    HttpStatus.PAYLOAD_TOO_LARGE),
            Map.entry(ErrorCode.TOO_MANY_REQUESTS.value(),    HttpStatus.TOO_MANY_REQUESTS),

            // Domain (→ 4xx)
            Map.entry(ErrorCode.ISSUER_BALANCE_NOT_FOUND.value(),  HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.RECEIVER_EMP_NOT_FOUND.value(),    HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.NOT_ENOUGH_BALANCE.value(),        HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.REQUIRED_FIELD_MISSING.value(),    HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.INVALID_FORMAT.value(),            HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.RANGE_ERROR.value(),               HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.DUPLICATE_RECORD.value(),          HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.FOREIGN_KEY_VIOLATION.value(),     HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.BUSINESS_RULE_VIOLATION.value(),   HttpStatus.BAD_REQUEST)
    );

    public ErrorMessageProvider(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /** Get message by APP code string (e.g., "APP-00002"). */
    public String getMessage(String code) {
        if (code == null) return "Error code not found: null";
        String trimmed = code.trim();

        // 1) Try messages.properties key: code.APP-00002
        String direct = messageSource.getMessage("code." + trimmed, null, null, Locale.getDefault());
        if (direct != null) return direct;

        // 2) Fallback to HTTP message if we can map this code to a status
        HttpStatus status = CODE_TO_STATUS.get(trimmed);
        if (status != null) {
            return getMessage(status); // uses http.404, http.400, etc.
        }

        // 3) Final fallback
        return "Error code not found: " + trimmed;
    }

    /** Get message for a HttpStatus using http.* keys with a default when missing. */
    public String getMessage(HttpStatus status) {
        String msg = messageSource.getMessage("http." + status.value(), null, null, Locale.getDefault());
        if (msg != null) return msg;

        // defaults only if http.* missing
        return switch (status) {
            case NOT_FOUND            -> "Resource not found.";
            case BAD_REQUEST          -> "Invalid input";        // friendlier default
            case UNAUTHORIZED         -> "Unauthorized.";
            case FORBIDDEN            -> "Forbidden.";
            case METHOD_NOT_ALLOWED   -> "Method not allowed.";
            case UNSUPPORTED_MEDIA_TYPE -> "Unsupported media type.";
            case PAYLOAD_TOO_LARGE    -> "Payload too large.";
            case TOO_MANY_REQUESTS    -> "Too many requests.";
            case SERVICE_UNAVAILABLE  -> "Service unavailable.";
            case GATEWAY_TIMEOUT      -> "Gateway timeout.";
            default                   -> "Request failed.";
        };
    }

    /** Build "APP-xxxx: message" for a Throwable (tries to infer a code). */
    public String getMessage(Throwable ex) {
        ErrorCode code = tryInferCode(ex);
        if (code != null) {
            String text = getMessage(code, null);
            return code.value() + ": " + text;
        }
        // Fallback to 500
        String text = getMessage(ErrorCode.INTERNAL_ERROR.value());
        return ErrorCode.INTERNAL_ERROR.value() + ": " + text;
    }

    /** Get message for an ErrorCode enum. */
    public String getMessage(ErrorCode code, @Nullable Object[] args) {
        String msg = messageSource.getMessage("code." + code.value(), args, null, Locale.getDefault());
        if (msg != null) return msg;

        HttpStatus status = CODE_TO_STATUS.get(code.value());
        if (status != null) return getMessage(status);

        return "Error code not found: " + code.value();
    }

    @Nullable
    private ErrorCode tryInferCode(Throwable ex) {
        Throwable root = rootCause(ex);
        String msg = root.getMessage() == null ? "" : root.getMessage().toLowerCase(Locale.ROOT);

        // Number format / conversion issues
        if (root instanceof NumberFormatException) return ErrorCode.BAD_REQUEST;
        if (msg.contains("failed to convert value of type") || msg.contains("for input string"))
            return ErrorCode.BAD_REQUEST;

        // Constraint names
        for (String key : CONSTRAINT_TO_CODE.keySet()) {
            if (msg.contains(key.toLowerCase(Locale.ROOT))) return CONSTRAINT_TO_CODE.get(key);
        }

        // SQL state
        if (root instanceof SQLException sql) {
            String state = sql.getSQLState();
            if (state != null && state.startsWith("23")) { // integrity constraint violation
                if (msg.contains("violates not-null constraint")) return ErrorCode.REQUIRED_FIELD_MISSING;
                if (msg.contains("duplicate key value") || msg.contains("unique")) return ErrorCode.DUPLICATE_RECORD;
                if (msg.contains("foreign key")) return ErrorCode.FOREIGN_KEY_VIOLATION;
                return ErrorCode.DB_CONSTRAINT;
            }
        }

        // Domain text patterns (tune to your messages if you like)
        if (msg.contains("not enough applications") || msg.contains("insufficient balance"))
            return ErrorCode.NOT_ENOUGH_BALANCE;
        if (msg.contains("receiver employee not found"))
            return ErrorCode.RECEIVER_EMP_NOT_FOUND;
        if (msg.contains("issuer is not configured"))
            return ErrorCode.ISSUER_BALANCE_NOT_FOUND;

        return null;
    }

    /** Convert SQL/constraint exceptions to a prefixed message like "APP-xxxx: text". */
    public String getMessageForSqlOrConstraint(Throwable ex) {
        Throwable root = rootCause(ex);
        String raw = root.getMessage() == null ? "" : root.getMessage().toLowerCase(Locale.ROOT);

        // NOT NULL
        Pattern p = Pattern.compile("null value in column \"([^\"]+)\".*violates not-null constraint",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(raw);
        if (m.find()) {
            return ErrorCode.REQUIRED_FIELD_MISSING.value() + ": " +
                   getMessage(ErrorCode.REQUIRED_FIELD_MISSING, null);
        }

        // Unique
        if (raw.contains("violates unique constraint") || raw.contains("duplicate key value")) {
            return ErrorCode.DUPLICATE_RECORD.value() + ": " + getMessage(ErrorCode.DUPLICATE_RECORD, null);
        }

        // Foreign key
        if (raw.contains("violates foreign key constraint")) {
            return ErrorCode.FOREIGN_KEY_VIOLATION.value() + ": " + getMessage(ErrorCode.FOREIGN_KEY_VIOLATION, null);
        }

        // Any 23***
        if (root instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("23")) {
            return ErrorCode.DB_CONSTRAINT.value() + ": " + getMessage(ErrorCode.DB_CONSTRAINT, null);
        }

        // Fallback → 400 generic
        return ErrorCode.BAD_REQUEST.value() + ": " + getMessage(HttpStatus.BAD_REQUEST);
    }

    private static Throwable rootCause(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t;
    }
}
