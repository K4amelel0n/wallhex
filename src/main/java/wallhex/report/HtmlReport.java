package wallhex.report;

import com.samskivert.mustache.Template;

public final class HtmlReport implements ReportRenderer {

  private final Template template = Templates.html("report.html.mustache");

  @Override
  public String render(Report report) {
    return template.execute(ReportView.of(report));
  }
}
