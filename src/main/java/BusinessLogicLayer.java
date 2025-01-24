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
            // Извлекаем requestId из заголовков
            String requestId = extractRequestId(message);
            UtilsLayer.logClient("requestId = " + requestId);

            String resourcePath = message.split(" ")[1];
            UtilsLayer.logClient("resourcePath = " + resourcePath);
            String contentType = UtilsLayer.getContentType(resourcePath);
            UtilsLayer.logClient("contentType = " + contentType);

            Object pageContent = UtilsLayer.fetchResourceFromLocalServer("http://localhost:80" + resourcePath, contentType);
            try {
                if (isHtmlPageRequest(resourcePath)) {
                    // Это запрос к HTML-странице
                    String pageContentUpdatePath = (String) pageContent;
                    pageContentUpdatePath = modifyHtmlPaths(pageContentUpdatePath, contentType); // Модифицируем пути

                    String httpResponse = "HTTP/1.1 200 OK\r\n"
                            + "Content-Type: " + contentType + "\r\n"
                            + "Content-Length: " + pageContentUpdatePath.length() + "\r\n"
                            + "X-Request-Id: " + requestId + "\r\n" // Включаем requestId в ответ
                            + "\r\n"
                            + pageContentUpdatePath;

                    // Отправляем текстовое сообщение
                    UtilsLayer.sendTextMessage(session, requestId, httpResponse);
                } else if (pageContent instanceof byte[]) {
                    // Бинарные данные (изображения, шрифты и т.д.)
                    byte[] data = (byte[]) pageContent;
//                    String httpResponse = "HTTP/1.1 200 OK\r\n"
//                            + "Content-Type: " + contentType + "\r\n"
//                            + "Content-Length: " + data.length + "\r\n"
//                            + "X-Request-Id: " + requestId + "\r\n" // Включаем requestId в ответ
//                            + "\r\n";
//                    UtilsLayer.logClient(contentType);
//                    // Объединяем заголовки и данные в один бинарный поток
                    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                    outputStream.write(httpResponse.getBytes(StandardCharsets.UTF_8)); // Заголовки
                    outputStream.write(data); // Данные

                    UtilsLayer.logClient("Отправка бинарных данных: " + outputStream.toByteArray().length + " байт");
                    // Отправляем как одно бинарное сообщение
                    UtilsLayer.sendBinaryMessage(session, requestId,outputStream.toByteArray());
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    // Метод для извлечения requestId из заголовков
    private String extractRequestId(String message) {
        for (String line : message.split("\n")) {
            if (line.startsWith("X-Request-Id:")) {
                return line.substring("X-Request-Id:".length()).trim();
            }
        }
        return null;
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
                resourcePath.endsWith(".js") ||
                resourcePath.endsWith(".css") ||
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

        // Регулярные выражения для поиска путей
        String htmlRegex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
        String cssRegex = "url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)";
        String jsRegex = "['\"](/[^'\"]+)['\"]";

        // Если тип контента не поддерживается, возвращаем контент без изменений
        if (!isHtml && !isCss && !isJs) {
            UtilsLayer.logClient("неизвестный тип контента");
            return content;
        }

        // Если это HTML, обрабатываем его как HTML, CSS и JS
        if (isHtml) {
            content = applyRegex(content, htmlRegex, "html");
            content = applyRegex(content, cssRegex, "css");
//            content = applyRegex(content, jsRegex, "js");
        } else if (isCss) {
            // Если это CSS, обрабатываем только CSS
            content = applyRegex(content, cssRegex, "css");
        } else if (isJs) {
            // Если это JS, обрабатываем только JS
            content = applyRegex(content, jsRegex, "js");
        }

        return content;
    }

    private String applyRegex(String content, String regex, String type) {
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
        java.util.regex.Matcher matcher = pattern.matcher(content);

        StringBuffer modifiedContent = new StringBuffer();

        while (matcher.find()) {
            String path;
            if ("html".equals(type)) {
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
                if ("html".equals(type)) {
                    matcher.appendReplacement(modifiedContent, matcher.group(1) + "=\"" + newPath + "\"");
                } else if ("css".equals(type)) {
                    matcher.appendReplacement(modifiedContent, "url('" + newPath + "')");
                } else if ("js".equals(type)) {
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



//    private String modifyHtmlPaths(String content, String contentType) {
//        // Определяем, какой тип контента обрабатываем
//        boolean isHtml = contentType.startsWith("text/html");
//        boolean isCss = contentType.startsWith("text/css");
//        boolean isJs = contentType.contains("javascript");
//
//        // Регулярное выражение для поиска путей в HTML, CSS и JS
//        String regex;
//        if (isHtml) {
//            // Для HTML ищем атрибуты href, src и background-image
//            UtilsLayer.logClient("isHtml");
//            regex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
//        } else if (isCss) {
//            // Для CSS ищем url()
//            UtilsLayer.logClient("isCss");
//            regex = "url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)";
//        } else if (isJs) {
//            UtilsLayer.logClient("isJs");
//            // Для JS ищем строки, начинающиеся с '/'
//            regex = "['\"](/[^'\"]+)['\"]";
//        } else {
//            // Если тип контента не поддерживается, возвращаем контент без изменений
//
//            UtilsLayer.logClient("неизвестный тип контента");
//            return content;
//        }
//
//        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
//        java.util.regex.Matcher matcher = pattern.matcher(content);
//
//        StringBuffer modifiedContent = new StringBuffer();
//
//        while (matcher.find()) {
//            String path;
//            if (isHtml) {
//                // Для HTML извлекаем путь из атрибутов href, src и background-image
//                path = matcher.group(2);
//            } else {
//                // Для CSS и JS извлекаем путь из группы 1
//                path = matcher.group(1);
//            }
//
//            // Если путь начинается с "/" и не является абсолютным URL
//            if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
//                // Добавляем префикс
//                String newPath = "/p/" + DEVICEID + path;
//
//                // Заменяем старое значение на новое
//                if (isHtml) {
//                    // Для HTML заменяем атрибуты href, src и background-image
//                    matcher.appendReplacement(modifiedContent, matcher.group(1) + "=\"" + newPath + "\"");
//                } else if (isCss) {
//                    // Для CSS заменяем url()
//                    matcher.appendReplacement(modifiedContent, "url('" + newPath + "')");
//                } else if (isJs) {
//                    // Для JS заменяем строки, начинающиеся с '/'
//                    matcher.appendReplacement(modifiedContent, "'" + newPath + "'");
//                }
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