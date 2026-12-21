package wallhex.report;

import com.samskivert.mustache.Template;

public final class MarkdownReport implements ReportRenderer {

  private final Template template = Templates.text("report.md.mustache");

  @Override
  public String render(Report report) {
    return template.execute(ReportView.of(report));
  }
}
