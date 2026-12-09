package wallhex.engine.finding;

public enum OwaspCategory {
  A01("A01:2025", "Broken Access Control", "A01_2025-Broken_Access_Control"),
  A02("A02:2025", "Security Misconfiguration", "A02_2025-Security_Misconfiguration"),
  A04("A04:2025", "Cryptographic Failures", "A04_2025-Cryptographic_Failures"),
  A05("A05:2025", "Injection", "A05_2025-Injection"),
  A07("A07:2025", "Authentication Failures", "A07_2025-Authentication_Failures"),
  A10(
      "A10:2025",
      "Mishandling of Exceptional Conditions",
      "A10_2025-Mishandling_of_Exceptional_Conditions");

  private final String id;
  private final String title;
  private final String page;

  OwaspCategory(String id, String title, String page) {
    this.id = id;
    this.title = title;
    this.page = page;
  }

  public String id() {
    return id;
  }

  public String title() {
    return title;
  }

  public String url() {
    return "https://top10.owasp.org/2025/" + page + "/";
  }
}
