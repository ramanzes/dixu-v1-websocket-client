import javax.websocket.Session;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class BusinessLogicLayer {
    private static final String DEVICEID = WebSocketLayer.DEVICEID;
    private HttpResponse httpResponse;
    private HttpRequest httpRequest;

    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
    }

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
            String contentType = UtilsLayer.getContentType(resourcePath);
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
           httpResponse  = UtilsLayer.fetchResourceFromLocalServer(localServerUrl, method, requestWithCookies);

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
                        UtilsLayer.sendTextMessage(session, requestId, responseBuilder.toString());
                    } else {
                        // Бинарные данные (изображения, шрифты и т.д.)
                        byte[] data = httpResponse.getBody().getBytes(StandardCharsets.UTF_8);
                        UtilsLayer.sendBinaryMessage(session, requestId, data);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }


//    public void onMessage(String message, Session session) {
//        UtilsLayer.logClient("Received message: " + message, true);
//
//        if (message.startsWith("GET") || message.startsWith("POST")) {
//            // Извлекаем requestId из заголовков
//            String requestId = RequestDataService.extractRequestId(message);
//            UtilsLayer.logClient("requestId = " + requestId, true);
//
//            // Извлекаем метод (GET или POST)
//            String method = message.split(" ")[0];
//            UtilsLayer.logClient("method = " + method, true);
//
//            // Извлекаем путь и query parameters
//            String resourcePath = message.split(" ")[1];
//            UtilsLayer.logClient("resourcePath = " + resourcePath, true);
//
//            // Получаем тип контента
//            String contentType = UtilsLayer.getContentType(resourcePath);
//            UtilsLayer.logClient("contentType = " + contentType, true);
//
//            // Формируем URL для локального сервера
//            String localServerUrl = "http://localhost:" + WebSocketLayer.LOCALWEBPORT + resourcePath;
//
//            // Извлекаем куки из хранилища
//            String cookies = requestDataService.getCookiesForRequest(resourcePath);
//
//            // Формируем запрос с куками
//            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
//                    + "Host: localhost\r\n"
//                    + (cookies != null ? "Cookie: " + cookies + "\r\n" : "")
//                    + "\r\n";
//
//            // Получаем данные с локального сервера
//            Object pageContent;
//
//            String[] parts = message.split("\r\n\r\n", 2);
//            String headers = parts[0]; // Заголовки ответа
//
//            // Для POST-запросов извлекаем тело
//            String body = (parts.length > 1) ? parts[1] : "";
//
//            // Отправляем запрос к Django
//            pageContent = UtilsLayer.fetchResourceFromLocalServer(requestDataService,localServerUrl, contentType, method, body, cookies);
//
//            // Обрабатываем ответ от Django
//            if (pageContent != null) {
//                try {
//                    if (isHtmlPageRequest(resourcePath)) {
//                        // Это запрос к HTML-странице
//                        String pageContentUpdatePath = (String) pageContent;
//                        pageContentUpdatePath = modifyHtmlPaths(pageContentUpdatePath, contentType); // Модифицируем пути
//
//                        // Устанавливаем заголовки HTTP
//                        String httpResponse = "HTTP/1.1 200 OK\r\n"
//                                + "Content-Type: " + contentType + "\r\n"
//                                + "Content-Length: " + pageContentUpdatePath.length() + "\r\n"
//                                + "\r\n"
//                                + pageContentUpdatePath;
//
//                        // Отправляем текстовое сообщение
//                        UtilsLayer.sendTextMessage(session, requestId, httpResponse);
//                    } else if (pageContent instanceof byte[]) {
//                        // Бинарные данные (изображения, шрифты и т.д.)
//                        byte[] data = (byte[]) pageContent;
//                        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                        outputStream.write(data); // Данные
//
//                        UtilsLayer.logClient("Отправка бинарных данных: " + outputStream.toByteArray().length + " байт", true);
//                        // Отправляем как одно бинарное сообщение
//                        UtilsLayer.sendBinaryMessage(session, requestId, outputStream.toByteArray());
//                    }
//                } catch (Exception e) {
//                    e.printStackTrace();
//                }
//            }
//        }
//    }


    //    public void onMessage(String message, Session session) {
//        UtilsLayer.logClient("Received message: " + message,true);
//
//        if (message.startsWith("GET") || message.startsWith("POST")) {
//            // Извлекаем requestId из заголовков
//            String requestId = RequestDataService.extractRequestId(message);
//            UtilsLayer.logClient("requestId = " + requestId,true);
//
//            // Извлекаем метод (GET или POST)
//            String method = message.split(" ")[0];
//            UtilsLayer.logClient("method = " + method, true);
//
//            // Извлекаем путь и query parameters
//            String resourcePath = message.split(" ")[1];
//            UtilsLayer.logClient("resourcePath = " + resourcePath, true);
//
//            // Получаем тип контента
//            String contentType = UtilsLayer.getContentType(resourcePath);
//            UtilsLayer.logClient("contentType = " + contentType, true);
//
//
//            // Формируем URL для локального сервера
//            String localServerUrl = "http://localhost:" + WebSocketLayer.LOCALWEBPORT + resourcePath;
//
//            // Извлекаем куки из хранилища
//            String cookies = requestDataService.getCookiesForRequest(resourcePath);
//
//            // Формируем запрос с куками
//            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
//                    + "Host: localhost\r\n"
//                    + (cookies != null ? "Cookie: " + cookies + "\r\n" : "")
//                    + "\r\n";
//
//
//            // Получаем данные с локального сервера
//            Object pageContent;
//
//            String[] parts = message.split("\r\n\r\n", 2);
//            String headers = parts[0]; // Заголовки ответа
//
//             if ("POST".equalsIgnoreCase(method)) {
//                // Для POST-запросов извлекаем тело
//                String body = (parts.length > 1) ? parts[1] : "";
//                pageContent = UtilsLayer.fetchResourceFromLocalServer(localServerUrl, contentType, method, body);
//            } else {
//                // Для GET-запросов тело отсутствует
//                pageContent = UtilsLayer.fetchResourceFromLocalServer(localServerUrl, contentType, method, null);
//            }
//
//
//
//            try {
//                if (isHtmlPageRequest(resourcePath)) {
//                    // Это запрос к HTML-странице
//                    String pageContentUpdatePath = (String) pageContent;
//                    pageContentUpdatePath = modifyHtmlPaths(pageContentUpdatePath, contentType); // Модифицируем пути
//
//                    // Устанавливаем заголовки HTTP
//                    String httpResponse = "HTTP/1.1 200 OK\r\n"
//                            + "Content-Type: " + contentType + "\r\n"
//                            + "Content-Length: " + pageContentUpdatePath.length() + "\r\n"
//                            + "\r\n"
//                            + pageContentUpdatePath;
//
//                    // Отправляем текстовое сообщение
//                    UtilsLayer.sendTextMessage(session, requestId, httpResponse);
//                } else if (pageContent instanceof byte[]) {
//                    // Бинарные данные (изображения, шрифты и т.д.)
//                    byte[] data = (byte[]) pageContent;
//                    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                    outputStream.write(data); // Данные
//
//                    UtilsLayer.logClient("Отправка бинарных данных: " + outputStream.toByteArray().length + " байт", true);
//                    // Отправляем как одно бинарное сообщение
//                    UtilsLayer.sendBinaryMessage(session, requestId, outputStream.toByteArray());
//                }
//            } catch (Exception e) {
//                e.printStackTrace();
//            }
//        }
//    }




//
//            //получение данных с локольного сервера. тот контент который мы собираемся отправлять на прокси
//            Object pageContent = UtilsLayer.fetchResourceFromLocalServer("http://localhost:"+WebSocketLayer.LOCALWEBPORT + resourcePath, contentType);
//            try {
//                if (isHtmlPageRequest(resourcePath)) {
//                    // Это запрос к HTML-странице
//                    String pageContentUpdatePath = (String) pageContent;
//                    pageContentUpdatePath = modifyHtmlPaths(pageContentUpdatePath, contentType); // Модифицируем пути
//                    // Устанавливаем заголовки HTTP
//
//                    String httpResponse = "HTTP/1.1 200 OK\r\n"
//                            + "Content-Type: " + contentType + "\r\n"
//                            + "Content-Length: " + pageContentUpdatePath.length() + "\r\n"
////                            + "X-Request-Id: " + requestId + "\r\n" // Включаем requestId в ответ. уже не нужно так как передаём отдельным полем в  json при отправке сообщения
//                            + "\r\n"
//                            + pageContentUpdatePath;
//
//                    // Отправляем текстовое сообщение
//                    UtilsLayer.sendTextMessage(session, requestId, httpResponse);
//                } else if (pageContent instanceof byte[]) {
//                    // Бинарные данные (изображения, шрифты и т.д.)
//                    byte[] data = (byte[]) pageContent;
////                    String httpResponse = "HTTP/1.1 200 OK\r\n"               // для бинарных данных html заголовки не нужны
////                            + "Content-Type: " + contentType + "\r\n"
////                            + "Content-Length: " + data.length + "\r\n"
////                            + "X-Request-Id: " + requestId + "\r\n" // Включаем requestId в ответ
////                            + "\r\n";
////                    UtilsLayer.logClient(contentType);
////                    // Объединяем заголовки и данные в один бинарный поток
//                    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
////                    outputStream.write(httpResponse.getBytes(StandardCharsets.UTF_8)); // Заголовки
//                    outputStream.write(data); // Данные
//
//                    UtilsLayer.logClient("Отправка бинарных данных: " + outputStream.toByteArray().length + " байт");
//                    // Отправляем как одно бинарное сообщение
//                    UtilsLayer.sendBinaryMessage(session, requestId,outputStream.toByteArray());
//                }
//            } catch (Exception e) {
//                e.printStackTrace();
//            }
//        }
//    }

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