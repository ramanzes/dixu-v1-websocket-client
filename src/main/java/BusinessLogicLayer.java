
//import com.google.gson.JsonObject;
//import netscape.javascript.JSObject;
import org.json.JSONObject;

import javax.websocket.Session;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BusinessLogicLayer {

    private HttpResponse httpResponse;
    private HttpRequest httpRequest=new HttpRequest();

    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
    }


    public static String parseHeadersToJson(String input) {
        JSONObject json = new JSONObject();
        String[] lines = input.split("\\r?\\n");

        for (int i = 1; i < lines.length; i++) { // Пропускаем первую строку
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
//            UtilsLayer.logClient(i+" line = "+line,true);
            int colonIndex = line.indexOf(':');
            if (colonIndex == -1) continue; // Пропускаем строки без двоеточия



            String key = line.substring(0, colonIndex).trim();
            String value = "";// line.substring(colonIndex + 1).trim();
            if (key.toLowerCase().startsWith("host")) {
                value = "localhost:"+WebSocketLayer.LOCALWEBPORT;
            } else {
                value = line.substring(colonIndex + 1).trim();
            }

            json.put(key, value);
        }

        StringBuilder headers = new StringBuilder();
        for (String key : json.keySet()) {
                headers.append(key)
                        .append(": ")
                        .append(json.getString(key))
                        .append("\r\n");
        }
        return headers.toString();
    }

//public String repairHeadersFromProxy(String message){
//    try {
//        // Разбиваем сообщение на строки
//        String[] lines = message.split("\r\n");
//        UtilsLayer.logClient(String.valueOf(lines.length));
//        // Обрабатываем стартовую строку
//        String[] requestLineParts = lines[0].split("\\s+", 3);
//        String method = requestLineParts[0];
//        String resourcePath = requestLineParts.length > 1 ? requestLineParts[1] : "";
//        String protocol = requestLineParts.length > 2 ? requestLineParts[2] : "HTTP/1.1";
//
//        // Проверяем и исправляем путь
//        if (resourcePath.isEmpty()) {
//            resourcePath = "/";
//        }
//
//        // Формируем новый заголовок
//        StringBuilder modifiedHeaders = new StringBuilder();
//        modifiedHeaders.append(method).append(" ").append(resourcePath).append(" ").append(protocol).append("\r\n");
//
//        // Обрабатываем остальные заголовки
//        for (int i = 1; i < lines.length; i++) {
//            String line = lines[i];
//            if (line.startsWith("X-Request-Id:") || line.trim().isEmpty()) {
//                continue; // Пропускаем X-Request-Id и пустые строки
//            }
//
//            UtilsLayer.logClient(line.toString());
//            if (line.toLowerCase().startsWith("host:")) {
//                modifiedHeaders.append("Host: localhost\r\n");
//            } else {
//                modifiedHeaders.append(line).append("\r\n");
//            }
//        }
//
//        // Добавляем финальный перенос строки
//        modifiedHeaders.append("\r\n");
//
//        // Теперь modifiedHeaders содержит исправленный запрос
//        String cleanedMessage = modifiedHeaders.toString();
//        UtilsLayer.logClient("Modified message: " + cleanedMessage, true);
//        return cleanedMessage;
//
//
//    } catch (Exception e) {
//        UtilsLayer.logClient("Error processing message: " + e.getMessage(), true);
//        e.printStackTrace();
//    }
//   return message;
//}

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
            if (resourcePath.isEmpty()) {
                resourcePath = "/"; // Путь по умолчанию
            }
            UtilsLayer.logClient("resourcePath = " + resourcePath, true);

            // Получаем тип контента
            String contentType = HttpRequest.getContentType(resourcePath);
            UtilsLayer.logClient("contentType = " + contentType, true);

            // Формируем URL для локального сервера
            String localServerUrl = "http://localhost:" + WebSocketLayer.LOCALWEBPORT + resourcePath;

            UtilsLayer.logClient("localServerUrl = " + localServerUrl, true);
            // Извлекаем куки из хранилища, которые были сохранены в предыдущих запросах
//            String cookies = httpRequest.getCookiesForRequest(requestId);
//
//            UtilsLayer.logClient("cookies = " + cookies, true);
            // Формируем запрос с этим же куками
//            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
//                    + "Host: localhost\r\n"
//                    + (cookies != null ? "Cookie: " + cookies + "\r\n" : "")
//                    + "\r\n";

            String updateHeaders = parseHeadersToJson(message);
            UtilsLayer.logClient("parseHeadersToJson"+updateHeaders, true);
            //таким образом мы проксируем все заголовки
            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
                    +updateHeaders
                    + "\r\n"; // Пустая строка в конце заголовков

           UtilsLayer.logClient("requestWithCookies:" + requestWithCookies,true);

            // Получаем данные с локального сервера
           httpResponse  = fetchResourceFromLocalServer(localServerUrl, method, requestWithCookies,requestId);

            // не вижу смысла менять запрос от прокси поэтому код выше не очень нужен хотя может быть хост стоит изменить...  нонужно убрать requestId
//            java.lang.IllegalArgumentException: Illegal character(s) in message header field: GET  HTTP/1.1
//            X-Request-Id

            //по идее куки уже должны быть после ответа с локального передаваться на прокси и с него возвращаться
            //по этому здесь не треба их сохранять в харнилище
//            String modMessage=repairHeadersFromProxy(message);


//            httpResponse  = fetchResourceFromLocalServer(localServerUrl, method, modMessage,requestId);


            //не понял вроде уж обработали ответ от джанго в fetchResourceFromLocalServer, что мы делаем в следующем блоке?

            // Обрабатываем ответ от Django
            if (httpResponse != null) {
                try {
                    // Отправляем ответ прокси-серверу
                    if (httpRequest.isHtmlPageRequest(resourcePath)) {
                        // Формируем HTTP-ответ с заголовками и телом
                        StringBuilder responseBuilder = new StringBuilder();
                        responseBuilder.append("HTTP/1.1 ").append(httpResponse.getStatusCode()).append(" OK\r\n");

                        // Добавляем все заголовки
                        for (Map.Entry<String, String> header : httpResponse.getHeaders().entrySet()) {
                            responseBuilder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
                        }
                        //получаем тело ответа
                        String body = (String) httpResponse.getBody();
                        // Добавляем тело ответа
                        responseBuilder.append("\r\n").append(body);
                        // Текстовые данные (HTML, CSS, JS)
                        String pageContentUpdatePath = responseBuilder.toString();
                        pageContentUpdatePath =httpResponse.modifyHtmlPaths(pageContentUpdatePath, contentType); // Модифицируем пути
                        HttpResponse.sendTextMessage(session, requestId, pageContentUpdatePath);
                    } else {
                        // Бинарные данные (изображения, шрифты и т.д.)
                        byte[] data = (byte[]) httpResponse.getBody();
                        HttpResponse.sendBinaryMessage(session, requestId, data);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }


    protected HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies, String requestId) {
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

            // Устанавливаем дополнительные заголовки!!!! нужно ли если мы проксируем заголовки с прокси
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0");
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.5");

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
                    if (HttpRequest.isHtmlPure(urlString))
                        UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
                }
            }

            httpRequest.saveHeaders(requestId, responseHeaders);

            // Сохраняем куки из ответа
            if (responseHeaders.containsKey("Set-Cookie")) {
                String setCookieHeader = responseHeaders.get("Set-Cookie");
                httpRequest.saveCookies(requestId, setCookieHeader); // Сохраняем куки для запроса
                UtilsLayer.logClient("Set-Cookie from Django: " + setCookieHeader, true);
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
                return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }


//
//    //метод отправляет запрос на локальный web сервер и возвращает ответ с него
////    protected static HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies)
//    protected HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies, String requestId){
//        try {
//            URL url = new URL(urlString);
//            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
//            connection.setRequestMethod(method);
//
//            UtilsLayer.logClient("connection"+connection.toString(),true);
//            // Устанавливаем заголовки
//            String[] headers = requestWithCookies.split("\r\n");
//            for (String header : headers) {
//                if (header.contains(":")) {
//                    String[] keyValue = header.split(":", 2);
//                    connection.setRequestProperty(keyValue[0].trim(), keyValue[1].trim());
//                }
//            }
//
//            if ("POST".equalsIgnoreCase(method)) {
//                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
//                connection.setDoOutput(true); // Разрешаем отправку тела
//            }
//
//            // Если это POST-запрос, отправляем тело
//            if ("POST".equalsIgnoreCase(method) && requestWithCookies.contains("\r\n\r\n")) {
//                String body = requestWithCookies.split("\r\n\r\n")[1];
//                try (OutputStream os = connection.getOutputStream()) {
//                    byte[] input = body.getBytes(StandardCharsets.UTF_8);
//                    os.write(input, 0, input.length);
//                }
//            }
//
//            // Получаем статус-код
//            int statusCode = connection.getResponseCode();
//
//            // Получаем заголовки ответа
//            Map<String, String> responseHeaders = new HashMap<>();
//            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
//                if (entry.getKey() != null) {
//                    responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
//                    if (HttpRequest.isHtmlPure(urlString))
//                        UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
//                }
//            }
//
//            httpRequest.saveHeaders(requestId,responseHeaders);
//
//            // Сохраняем куки из ответа
//            if (responseHeaders.containsKey("Set-Cookie")) {
//                String setCookieHeader = responseHeaders.get("Set-Cookie");
//                httpRequest.saveCookies(requestId, setCookieHeader); // Сохраняем куки для запроса
//                UtilsLayer.logClient("Set-Cookie from Django: " + setCookieHeader, true);
//            }
//
//
//            // Получаем тип контента
//            String contentType = connection.getContentType();
//
//            // Обрабатываем ответ в зависимости от типа контента
//            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
//                // Текстовые данные (HTML, CSS, JS)
//                StringBuilder bodyBuilder = new StringBuilder();
//                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                    String inputLine;
//                    while ((inputLine = in.readLine()) != null) {
//                        bodyBuilder.append(inputLine).append("\n");
//                    }
//                }
//                return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
//            } else {
//                // Бинарные данные (изображения, шрифты и т.д.)
//                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                try (InputStream inputStream = connection.getInputStream()) {
//                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStream.read(buffer)) != -1) {
//                        outputStream.write(buffer, 0, bytesRead);
//                    }
//                }
//                return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//            return null;
//        }
//    }
//







}