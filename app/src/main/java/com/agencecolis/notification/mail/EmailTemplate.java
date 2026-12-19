package com.agencecolis.notification.mail;

public final class EmailTemplate {

    private static final String BRAND = "Agence Colis";
    private static final String INK = "#0a0a0a";
    private static final String MUTED = "#666666";
    private static final String BG = "#f4f4f4";
    private static final String SURFACE = "#ffffff";
    private static final String LINE = "#e5e5e5";
    private static final String ACCENT = "#0f4c5c";
    private static final String ACCENT_TEXT = "#f7f1e6";

    private EmailTemplate() {
    }

    public static String render(String title, String bodyText) {
        String safeTitle = escape(title == null || title.isBlank() ? BRAND : title);
        String content = toParagraphs(escape(bodyText == null ? "" : bodyText));
        return """
                <!DOCTYPE html>
                <html lang="fr">
                <head><meta charset="UTF-8"><title>%s</title></head>
                <body style="margin:0;padding:0;background:%s;color:%s;font-family:'Segoe UI',Arial,sans-serif;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="padding:32px 16px;background:%s;">
                    <tr><td align="center">
                      <table role="presentation" width="100%%" style="max-width:560px;background:%s;border:1px solid %s;border-radius:16px;">
                        <tr><td style="background:#111;padding:20px 28px;">
                          <p style="margin:0;font-size:12px;letter-spacing:0.12em;text-transform:uppercase;color:#c9b89a;">%s</p>
                        </td></tr>
                        <tr><td style="padding:28px;">
                          <h1 style="margin:0 0 12px;font-size:26px;color:%s;">%s</h1>
                          <div style="font-size:16px;line-height:1.55;color:%s;">%s</div>
                        </td></tr>
                        <tr><td style="padding:16px 28px 24px;border-top:1px solid %s;">
                          <p style="margin:0;font-size:12px;color:%s;">Message automatique Agence Colis — ne pas répondre.</p>
                        </td></tr>
                      </table>
                      <p style="margin:16px 0 0;display:inline-block;background:%s;color:%s;font-size:12px;font-weight:700;padding:8px 14px;border-radius:8px;">Agence Colis</p>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(safeTitle, BG, INK, BG, SURFACE, LINE, BRAND, INK, safeTitle, INK, content, LINE,
                MUTED, ACCENT, ACCENT_TEXT);
    }

    private static String toParagraphs(String escapedText) {
        String[] lines = escapedText.split("\\R", -1);
        StringBuilder html = new StringBuilder("<p style=\"margin:0;color:").append(MUTED).append(";\">");
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                html.append("<br/>");
            }
            html.append(lines[i].isEmpty() ? "&nbsp;" : lines[i]);
        }
        return html.append("</p>").toString();
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
