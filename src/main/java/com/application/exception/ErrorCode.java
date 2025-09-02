package com.application.exception;

public enum ErrorCode {

    // --- 5xx Server Errors ---
    INTERNAL_ERROR("APP-00001"),                // generic 500
    SERVICE_UNAVAILABLE("APP-00006"),           // 503 external API / DB down
    TIMEOUT("APP-00007"),                       // 504 timeout
    CONFIGURATION_ERROR("APP-00008"),           // 500 misconfiguration / environment
    DATA_ACCESS_ERROR("APP-00009"),             // 500 DB error not tied to constraints

    // --- 4xx Client Errors ---
    BAD_REQUEST("APP-00002"),                   // 400 generic
    NOT_FOUND("APP-00003"),                     // 404 resource missing
    VALIDATION_FAILED("APP-00004"),             // 400 bean validation, DTO issues
    DB_CONSTRAINT("APP-00005"),                 // 400 DB constraint violation
    UNAUTHORIZED("APP-00010"),                  // 401 auth required
    FORBIDDEN("APP-00011"),                     // 403 no permission
    METHOD_NOT_ALLOWED("APP-00012"),            // 405 wrong HTTP method
    UNSUPPORTED_MEDIA_TYPE("APP-00013"),        // 415 wrong Content-Type
    PAYLOAD_TOO_LARGE("APP-00014"),             // 413 file upload too big
    TOO_MANY_REQUESTS("APP-00015"),             // 429 rate limiting

    // --- Domain-Specific (still map to 4xx) ---
    ISSUER_BALANCE_NOT_FOUND("APP-10001"),      // 404 issuer config missing
    RECEIVER_EMP_NOT_FOUND("APP-10002"),        // 404 receiver employee not found
    NOT_ENOUGH_BALANCE("APP-10003"),            // 400 insufficient balance
    REQUIRED_FIELD_MISSING("APP-10004"),        // 400 null/blank field
    INVALID_FORMAT("APP-10005"),                // 400 invalid data format
    RANGE_ERROR("APP-10006"),                   // 400 out-of-range numbers
    DUPLICATE_RECORD("APP-10009"),              // 400 unique constraint violation
    FOREIGN_KEY_VIOLATION("APP-10010"),         // 400 invalid reference
    BUSINESS_RULE_VIOLATION("APP-10011");       // 400 generic domain rule error

    private final String value;

    ErrorCode(String v) { this.value = v; }

    public String value() { return value; }
}
