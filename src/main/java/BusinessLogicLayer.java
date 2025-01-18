import javax.websocket.Session;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class BusinessLogicLayer {
    private static final String DEVICEID = "device-123";

    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
    }

    public void onMessage(String message, Session session) {
        UtilsLayer.logClient("Received message: " + message);

        if (message.startsWith("GET")) {
            // Получаем путь к ресурсу
            String resourcePath = message.split(" ")[1];
            UtilsLayer.logClient("onMessage: resourcePath = " + resourcePath);

            // Префикс НЕ удаляем, так как клиент отправляет запросы с префиксом
            // Например, клиент запрашивает "/p/device-123/css/style.css"
            // Мы должны оставить этот путь как есть и использовать его для запроса к локальному серверу

            try {
                // Запрашиваем ресурс с локального сервера
                byte[] resourceData = fetchResourceFromLocalServer("http://localhost:80" + resourcePath);

                // Формируем HTTP-ответ
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: " + getContentType(resourcePath) + "\r\n";
//                        + "Content-Length: " + resourceData.length + "\r\n"
//                        + "\r\n";

                // Отправляем заголовки и тело в бинарном виде
                byte[] headerBytes = httpResponse.getBytes(StandardCharsets.UTF_8);
                byte[] responseBytes = new byte[headerBytes.length + resourceData.length];
                System.arraycopy(headerBytes, 0, responseBytes, 0, headerBytes.length);
                System.arraycopy(resourceData, 0, responseBytes, headerBytes.length, resourceData.length);

                // Отправляем ответ клиенту
                UtilsLayer.sendBinaryMessage(session, responseBytes);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            // Это запрос к HTML-странице
            String pageContent = fetchPageFromLocalServer("http://localhost:80");

            // Модифицируем пути в HTML-контенте, добавляя префикс
            pageContent = modifyHtmlPaths(pageContent);

            try {
                UtilsLayer.logClient("Отправляем страницу на сервер.");

                // Формируем HTTP-ответ с заголовком и телом
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html\r\n"
                        + "Content-Length: " + pageContent.length() + "\r\n"
                        + "\r\n"
                        + pageContent;

                // Отправляем содержимое страницы через WebSocket в бинарном виде
                UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Модифицирует пути в HTML-контенте, добавляя префикс "/p/device-123/" к ссылкам.
     */
//    private String modifyHtmlPaths(String htmlContent) {
//        return htmlContent.replace("href=\"/", "href=\"/p/" + DEVICEID + "/")
//                .replace("src=\"/", "src=\"/p/" + DEVICEID + "/");
//    }

    private String modifyHtmlPaths(String htmlContent) {
        // Регулярное выражение для поиска атрибутов href, src и background-image
        UtilsLayer.logClient("зашли");
        String regex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
        java.util.regex.Matcher matcher = pattern.matcher(htmlContent);


        StringBuffer modifiedContent = new StringBuffer();

        while (matcher.find()) {
            String attribute = matcher.group(1); // href, src или background-image
            UtilsLayer.logClient(attribute);
            String path = matcher.group(2); // Значение атрибута
            UtilsLayer.logClient(path);
            // Если путь начинается с "/" и не является абсолютным URL
            if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
                // Добавляем префикс
                String newPath = "/p/" + DEVICEID + path;

                UtilsLayer.logClient(newPath);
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

    /**
     * Запрашивает HTML-страницу с локального сервера.
     */
    private String fetchPageFromLocalServer(String urlString) {
        return UtilsLayer.fetchPageFromLocalServer(urlString);
    }

    /**
     * Запрашивает ресурс (CSS, JS, изображения и т.д.) с локального сервера.
     */
    private byte[] fetchResourceFromLocalServer(String urlString) {
        return UtilsLayer.fetchResourceFromLocalServer(urlString);
    }

    /**
     * Определяет MIME-тип ресурса по его пути.
     */
    private String getContentType(String resourcePath) {
        return UtilsLayer.getContentType(resourcePath);
    }
}