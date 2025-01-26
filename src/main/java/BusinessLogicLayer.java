import javax.websocket.Session;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BusinessLogicLayer {
    private static final String DEVICEID = WebSocketLayer.DEVICEID;
    private HttpResponse httpResponse;
    private HttpRequest httpRequest;

    //метод отправляет запрос на локальный web сервер и возвращает ответ с него
    public static HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);

            // Устанавливаем заголовки
            String[] headers = requestWithCookies.split("\r\n");
            for (String header : headers) {
                if (header.contains(":")) {
                    String[] keyValue = header.split(":", 2);
                    connection.setRequestProperty(keyValue[0].trim(), keyValue[1].trim());
                }
            }

            if ("POST".equalsIgnoreCase(method)) {
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                connection.setDoOutput(true); // Разрешаем отправку тела
            }

            // Если это POST-запрос, отправляем тело
            if ("POST".equalsIgnoreCase(method) && requestWithCookies.contains("\r\n\r\n")) {
                String body = requestWithCookies.split("\r\n\r\n")[1];
                try (OutputStream os = connection.getOutputStream()) {
                    byte[] input = body.getBytes(StandardCharsets.UTF_8);
                    os.write(input, 0, input.length);
                }
            }

            // Получаем статус-код
            int statusCode = connection.getResponseCode();

            // Получаем заголовки ответа
            Map<String, String> responseHeaders = new HashMap<>();
            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
                if (entry.getKey() != null) {
                    responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
                    UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
                }
            }

            // Получаем тип контента
            String contentType = connection.getContentType();

            // Обрабатываем ответ в зависимости от типа контента
            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
                // Текстовые данные (HTML, CSS, JS)
                StringBuilder bodyBuilder = new StringBuilder();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
                    String inputLine;
                    while ((inputLine = in.readLine()) != null) {
                        bodyBuilder.append(inputLine).append("\n");
                    }
                }
                return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
            } else {
                // Бинарные данные (изображения, шрифты и т.д.)
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                try (InputStream inputStream = connection.getInputStream()) {
                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
                    int bytesRead;
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        outputStream.write(buffer, 0, bytesRead);
                    }
                }
                return new HttpResponse(statusCode, responseHeaders, new String(outputStream.toByteArray(), StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
    }

    //при получении сообщения(запроса) с прокси-сервера
    public void onMessage(String message, Session session) {
        UtilsLayer.logClient("Received message: " + message, true);

        if (message.startsWith("GET") || message.startsWith("POST")) {
            // Извлекаем requestId из заголовков
            String requestId = HttpRequest.extractRequestId(message);
            UtilsLayer.logClient("requestId = " + requestId, true);

            // Извлекаем метод (GET или POST)
            String method = message.split(" ")[0];
            UtilsLayer.logClient("method = " + method, true);

            // Извлекаем путь и query parameters
            String resourcePath = message.split(" ")[1];
            UtilsLayer.logClient("resourcePath = " + resourcePath, true);

            // Получаем тип контента
            String contentType = HttpRequest.getContentType(resourcePath);
            UtilsLayer.logClient("contentType = " + contentType, true);

            // Формируем URL для локального сервера
            String localServerUrl = "http://localhost:" + WebSocketLayer.LOCALWEBPORT + resourcePath;

            // Извлекаем куки из хранилища
            String cookies = httpRequest.getCookiesForRequest(resourcePath);

            // Формируем запрос с куками
            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
                    + "Host: localhost\r\n"
                    + (cookies != null ? "Cookie: " + cookies + "\r\n" : "")
                    + "\r\n";

            // Получаем данные с локального сервера
           httpResponse  = fetchResourceFromLocalServer(localServerUrl, method, requestWithCookies);

            // Обрабатываем ответ от Django
            if (httpResponse != null) {
                try {
                    // Формируем HTTP-ответ с заголовками и телом
                    StringBuilder responseBuilder = new StringBuilder();
                    responseBuilder.append("HTTP/1.1 ").append(httpResponse.getStatusCode()).append(" OK\r\n");

                    // Добавляем все заголовки
                    for (Map.Entry<String, String> header : httpResponse.getHeaders().entrySet()) {
                        responseBuilder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
                    }

                    // Добавляем тело ответа
                    responseBuilder.append("\r\n").append(httpResponse.getBody());

                    // Отправляем ответ прокси-серверу
                    if (isHtmlPageRequest(resourcePath)) {
                        // Текстовые данные (HTML, CSS, JS)
                        HttpResponse.sendTextMessage(session, requestId, responseBuilder.toString());
                    } else {
                        // Бинарные данные (изображения, шрифты и т.д.)
                        byte[] data = httpResponse.getBody().getBytes(StandardCharsets.UTF_8);
                        HttpResponse.sendBinaryMessage(session, requestId, data);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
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
        if (resourcePath.isEmpty() || resourcePath.equals("/") || resourcePath.endsWith(".html") || resourcePath.endsWith(".htm") || resourcePath.endsWith(".js") || resourcePath.endsWith(".css") || !resourcePath.contains("."))
        {
            UtilsLayer.logClient("ресурс определён как html", true);
            return true;
        }
        UtilsLayer.logClient("ресурс НЕ определён как html", true);
        return false;
    }


    /**
     * Модифицирует пути в HTML, CSS и JS контенте, добавляя префикс "/p/{deviceid}/" к ссылкам.
     */
    private String modifyHtmlPaths(String content, String contentType) {
        // Определяем, какой тип контента обрабатываем
        boolean isHtml = contentType.startsWith("text/html");
        boolean isCss = contentType.startsWith("text/css");
        boolean isJs = contentType.contains("javascript");


        // Регулярные выражения для поиска путей
//        String htmlRegex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
        String htmlRegex = "(href|src|background-image|action)\\s*=\\s*[\"']([^\"']+)[\"']";
        String cssRegex = "url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)";
        String jsRegex = "['\"](/[^'\"]+)['\"]";
        String jsVarRegex = "(const|let|var)\\s+([a-zA-Z_][a-zA-Z0-9_]*)\\s*=\\s*[\"'](/[^\"']+)[\"'];";

        // Если тип контента не поддерживается, возвращаем контент без изменений
        if (!isHtml && !isCss && !isJs) {
            UtilsLayer.logClient("неизвестный тип контента");
            return content;
        }

        // Если это HTML, обрабатываем его как HTML, CSS и JS
        if (isHtml) {
            content = applyRegex(content, htmlRegex, "html");
            content = applyRegex(content, cssRegex, "css");
            content = applyRegex(content, jsVarRegex, "js-var");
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
                // Для HTML извлекаем путь из атрибутов href, src, background-image и action
                path = matcher.group(2);
            } else if ("js-var".equals(type)) {
                // Для JS-переменных извлекаем путь из группы 3
                path = matcher.group(3);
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
                } else if ("js-var".equals(type)) {
                    matcher.appendReplacement(modifiedContent, matcher.group(1) + " " + matcher.group(2) + " = \"" + newPath + "\";");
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




}