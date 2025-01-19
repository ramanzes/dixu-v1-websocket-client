import javax.websocket.Session;
import java.io.ByteArrayOutputStream;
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
                if (isHtmlPageRequest(resourcePath)) {
                    // Это запрос к HTML-странице
                    String pageContent = UtilsLayer.fetchPageFromLocalServer("http://localhost:80" + resourcePath);
                    pageContent = modifyHtmlPaths(pageContent, "text/html"); // Модифицируем пути

                    String httpResponse = "HTTP/1.1 200 OK\r\n"
                            + "Content-Type: text/html\r\n"
                            + "Content-Length: " + pageContent.length() + "\r\n"
                            + "\r\n"
                            + pageContent;

                    UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
                } else {
                    // Это запрос к ресурсу (CSS, JS, изображения и т.д.)
                    Object resourceData = UtilsLayer.fetchResourceFromLocalServer("http://localhost:80" + resourcePath);
                    String contentType = UtilsLayer.getContentType(resourcePath);
                    if (resourceData instanceof String) {
                        // Текстовые данные (CSS, JS)
                        String content = (String) resourceData;

                        // Модифицируем пути только для CSS и JS
                        if (contentType.startsWith("text/css") || contentType.contains("javascript")) {
                            content = modifyHtmlPaths(content, contentType);
                        }
                        String httpResponse = "HTTP/1.1 200 OK\r\n"
                                + "Content-Type: " + contentType + "\r\n"
                                + "Content-Length: " + content.length() + "\r\n"
                                + "\r\n"
                                + content;

                        UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
                    }  else if (resourceData instanceof byte[]) {
                         // Бинарные данные (изображения, шрифты и т.д.)
                        byte[] data = (byte[]) resourceData;
                        String httpResponse = "Content-Type: " + contentType + "\r\n"
                            + "Content-Length: " + data.length + "\r\n"
                            + "\r\n";
                        // Отправляем заголовок и данные
                        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                        outputStream.write(httpResponse.getBytes(StandardCharsets.UTF_8));
                        outputStream.write(data);
                        UtilsLayer.sendBinaryMessage(session, outputStream.toByteArray());
                    }
                }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

    /**
     * Проверяет, является ли запрос запросом к HTML-странице.
     */
    private boolean isHtmlPageRequest(String resourcePath) {
        // Если путь заканчивается на "/" или на ".html", это запрос к HTML-странице
//        return resourcePath.equals("/") || resourcePath.endsWith(".html") || resourcePath.endsWith(".htm");
        return resourcePath.isEmpty() ||
                resourcePath.equals("/") ||
                resourcePath.endsWith(".html") ||
                resourcePath.endsWith(".htm") ||
                !resourcePath.contains(".");
    }
    /**
     * Модифицирует пути в HTML-контенте, добавляя префикс "/p/device-123/" к ссылкам.
     */

    /**
     * Модифицирует пути в HTML, CSS и JS контенте, добавляя префикс "/p/deviceid-123/" к ссылкам.
     */
    private String modifyHtmlPaths(String content, String contentType) {
        // Определяем, какой тип контента обрабатываем
        boolean isHtml = contentType.startsWith("text/html");
        boolean isCss = contentType.startsWith("text/css");
        boolean isJs = contentType.contains("javascript");

        // Регулярное выражение для поиска путей в HTML, CSS и JS
        String regex;
        if (isHtml) {
            // Для HTML ищем атрибуты href, src и background-image
            regex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
        } else if (isCss) {
            // Для CSS ищем url()
            regex = "url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)";
        } else if (isJs) {
            // Для JS ищем строки, начинающиеся с '/'
            regex = "['\"](/[^'\"]+)['\"]";
        } else {
            // Если тип контента не поддерживается, возвращаем контент без изменений
            return content;
        }

        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
        java.util.regex.Matcher matcher = pattern.matcher(content);

        StringBuffer modifiedContent = new StringBuffer();

        while (matcher.find()) {
            String path;
            if (isHtml) {
                // Для HTML извлекаем путь из атрибутов href, src и background-image
                path = matcher.group(2);
            } else {
                // Для CSS и JS извлекаем путь из группы 1
                path = matcher.group(1);
            }

            // Если путь начинается с "/" и не является абсолютным URL
            if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
                // Добавляем префикс
                String newPath = "/p/" + DEVICEID + path;

                // Заменяем старое значение на новое
                if (isHtml) {
                    // Для HTML заменяем атрибуты href, src и background-image
                    matcher.appendReplacement(modifiedContent, matcher.group(1) + "=\"" + newPath + "\"");
                } else if (isCss) {
                    // Для CSS заменяем url()
                    matcher.appendReplacement(modifiedContent, "url('" + newPath + "')");
                } else if (isJs) {
                    // Для JS заменяем строки, начинающиеся с '/'
                    matcher.appendReplacement(modifiedContent, "'" + newPath + "'");
                }
            } else {
                // Оставляем путь без изменений
                matcher.appendReplacement(modifiedContent, matcher.group(0));
            }
        }

        // Добавляем оставшуюся часть строки
        matcher.appendTail(modifiedContent);

        return modifiedContent.toString();
    }

    //    private String modifyHtmlPaths(String htmlContent) {
//        String regex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
//        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
//        java.util.regex.Matcher matcher = pattern.matcher(htmlContent);
//
//        StringBuffer modifiedContent = new StringBuffer();
//
//        while (matcher.find()) {
//            String attribute = matcher.group(1); // href, src или background-image
//            String path = matcher.group(2); // Значение атрибута
//
//            // Если путь начинается с "/" и не является абсолютным URL
//            if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
//                // Добавляем префикс
//                String newPath = "/p/" + DEVICEID + path;
//                // Заменяем старое значение атрибута на новое
//                matcher.appendReplacement(modifiedContent, attribute + "=\"" + newPath + "\"");
//            } else {
//                // Оставляем путь без изменений
//                matcher.appendReplacement(modifiedContent, matcher.group(0));
//            }
//        }
//
//        // Добавляем оставшуюся часть строки
//        matcher.appendTail(modifiedContent);
//
//        return modifiedContent.toString();
//    }
}