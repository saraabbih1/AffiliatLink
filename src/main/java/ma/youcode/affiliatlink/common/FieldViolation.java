package ma.youcode.affiliatlink.common;

/** Validation feedback intentionally excludes rejected values and internal exception details. */
public record FieldViolation(String field, String message) {
}
