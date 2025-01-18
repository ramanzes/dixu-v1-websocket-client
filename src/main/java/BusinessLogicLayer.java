import javax.websocket.Session;
import java.nio.charset.StandardCharsets;

public class BusinessLogicLayer {
    private static final String DEVICEID = WebSocketLayer.DEVICEID;

    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
    }

    public void onMessage(String message, Session session) {
        UtilsLayer.logClient("Received message: " + message);

        if (message.startsWith("GET")) {
            String resourcePath = message.split(" ")[1];
            UtilsLayer.logClient("onMessage: resourcePath = " + resourcePath);

            try {
                Object resourceData = UtilsLayer.fetchResourceFromLocalServer("http://localhost:80" + resourcePath);

                if (resourceData instanceof String) {
                    // Текстовые данные (HTML, CSS, JS)
                    String content = (String) resourceData;
                    if (UtilsLayer.getContentType(resourcePath).startsWith("text/")) {
                        content = modifyHtmlPaths(content); // Модифицируем пути
                    }

                    UtilsLayer.logClient(resourcePath);
                    UtilsLayer.logClient(UtilsLayer.getContentType(resourcePath));

                    String httpResponse = "HTTP/1.1 200 OK\r\n"
                            + "Content-Type: " + UtilsLayer.getContentType(resourcePath) + "\r\n"
                            + "Content-Length: " + content.length() + "\r\n"
                            + "\r\n"
                            + content;

                    UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
                } else if (resourceData instanceof byte[]) {
                    // Бинарные данные (изображения, шрифты и т.д.)
                    byte[] data = (byte[]) resourceData;
                    UtilsLayer.sendBinaryMessage(session, data); // Отправляем байты напрямую
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            // Это запрос к HTML-странице
            String pageContent = UtilsLayer.fetchPageFromLocalServer("http://localhost:80");
            pageContent = modifyHtmlPaths(pageContent);

            try {
                UtilsLayer.logClient("Отправляем страницу на сервер.");

                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html\r\n"
                        + "Content-Length: " + pageContent.length() + "\r\n"
                        + "\r\n"
                        + pageContent;

                UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Модифицирует пути в HTML-контенте, добавляя префикс "/p/device-123/" к ссылкам.
     */
    private String modifyHtmlPaths(String htmlContent) {
        String regex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
        java.util.regex.Matcher matcher = pattern.matcher(htmlContent);

        StringBuffer modifiedContent = new StringBuffer();

        while (matcher.find()) {
            String attribute = matcher.group(1); // href, src или background-image
            String path = matcher.group(2); // Значение атрибута

            // Если путь начинается с "/" и не является абсолютным URL
            if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
                // Добавляем префикс
                String newPath = "/p/" + DEVICEID + path;
                // Заменяем старое значение атрибута на новое
                matcher.appendReplacement(modifiedContent, attribute + "=\"" + newPath + "\"");
            } else {
                // Оставляем путь без изменений
                matcher.appendReplacement(modifiedContent, matcher.group(0));
            }
        }

        // Добавляем оставшуюся часть строки
        matcher.appendTail(modifiedContent);

        return modifiedContent.toString();
    }
}