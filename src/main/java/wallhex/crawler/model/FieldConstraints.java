package wallhex.crawler.model;

public record FieldConstraints(
    String min, String max, String step, String pattern, Integer minLength, Integer maxLength) {}
