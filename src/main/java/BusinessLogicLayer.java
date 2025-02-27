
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
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

public class BusinessLogicLayer {

    private HttpResponse httpResponse;
    private HttpRequest httpRequest=new HttpRequest();
    // Хранилище потоков для каждого requestId
    private final Map<String, WebSocketInputStream> inputStreamMap = new ConcurrentHashMap<>();



    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server. SessionID ["+session.getId().toString()+"]");
    }

    //с прокси сервера все запросы приходят сюда
    public void onClose(Session session) {
        UtilsLayer.logClient("Not Connected to server. SessionID ["+session.getId().toString()+"]");
    }



    //получаем все поля заголовка только без первой строки с методом( GET/POST ) и url который мы исправим при вызове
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

        json.remove("X-Request-Id"); // Удаляем чтобы не дублировалось

        StringBuilder headers = new StringBuilder();
        for (String key : json.keySet()) {
                headers.append(key)
                        .append(": ")
                        .append(json.getString(key))
                        .append("\r\n");
        }
        String updateHeaders = headers.toString();
        return updateHeaders;
    }


    private byte[] decompressGzip(byte[] compressedData) throws IOException {
        try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(compressedData);
             GZIPInputStream gzipInputStream = new GZIPInputStream(byteArrayInputStream);
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[1024];
                int len;
                while ((len = gzipInputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, len);
                }
                return outputStream.toByteArray();
            }
    }


      //сюда попадаем когда поступают бинарные данные, по идее только в том случае если с прокси приходят POST данные
    //на прокси реализуем что все данные POST будут бинарные. т.к. текстовые будем сжимать
    public void onBinaryMessage(byte[] data, Session session, boolean last) throws IOException {
        // Read the first byte to determine if the data is compressed
        boolean isGzip = data[0] == 1;
        // Size of device ID + forward slash + 36-character UUID
        int requestIdLength = WebSocketLayer.DEVICEID.length() + 1 + 36;
        // Extract the requestId, skipping the first byte (compression flag), so offset is 1
        String requestId = new String(data, 1, requestIdLength, StandardCharsets.UTF_8);
        // Extract the data
        byte[] chunkData = Arrays.copyOfRange(data, 1 + requestIdLength, data.length);
        // If the data is compressed, decompress it
        if (isGzip) {
            chunkData = decompressGzip(chunkData);
        }
        UtilsLayer.logClient("We are receiving binary POST data with this requestId=" + requestId);
        WebSocketInputStream inputStream = inputStreamMap.get(requestId);
        if (inputStream != null) {
            inputStream.addData(chunkData);
            UtilsLayer.logClient("Added " + chunkData.length + " bytes to the stream for requestId [" + requestId + "]", true);
            // Instead of finishing the stream here, just mark it as complete
            // The actual finish() will be called after processing
            if (last) {
                // Mark that all data has been received, but don't close the stream yet
                inputStream.markAllDataReceived();
                UtilsLayer.logClient("All binary data received for requestId [" + requestId + "]", true);
            }

        } else {
            UtilsLayer.logClient("Stream for requestId [" + requestId + "] not found", true);
        }
    }



    // Метод для завершения потока
    public void finishStream(String requestId) {
        WebSocketInputStream inputStream = inputStreamMap.get(requestId);
        if (inputStream != null) {
            inputStream.close(); // Сигнализируем о завершении потока
            inputStreamMap.remove(requestId); // Удаляем поток из хранилища
            UtilsLayer.logClient("Завершён поток для requestId [" + requestId + "]", true);
        } else throw new RuntimeException("Поток для requestId [" + requestId + "] не был найден для завершения");
    }

    // Метод для получения InputStream по requestId
    public WebSocketInputStream createInputStream(String requestId) {
        WebSocketInputStream inputStream = inputStreamMap.get(requestId);
        if (inputStream==null) {
            inputStream = new WebSocketInputStream();
            inputStreamMap.put(requestId, inputStream);
        } else throw new RuntimeException("поток с таким запросом уже был создан ранее "+requestId);
        return inputStream;
    }

// Событие при получении сообщения с прокси-сервера по сокету
    public void onMessage(String message, Session session) throws IOException {
        UtilsLayer.logClient("Received message: " + message, true);

        // Идём внутрь условия, если это отправляемый с прокси request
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

            // Формируем URL для локального сервера
            String localServerUrl = "http://localhost:" + WebSocketLayer.LOCALWEBPORT + resourcePath;
            UtilsLayer.logClient("localServerUrl = " + localServerUrl, true);

            // Обеспечиваем непрерывную сохранность значений в заголовках, в том числе и кук
            String updateHeaders = parseHeadersToJson(message);
            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
                    + updateHeaders
                    + "\r\n"; // Пустая строка в конце заголовков
            UtilsLayer.logClient("requestWithCookies:" + requestWithCookies, true);

            // Создаем InputStream для потоковой передачи данных
//            WebSocketInputStream inputStream = new WebSocketInputStream();
//            inputStreamMap.put(requestId, inputStream);
//            HttpResponse httpResponse;

            // Получаем данные с локального сервера через потоки если это POST может быть и большой
            if (message.startsWith("POST"))
            {
                // Создаём поток для POST-запроса //т.к. текстовое сообщение с заголовком по идее должно прийти первым...
                //requestId у них одинаковые
                WebSocketInputStream inputStream = createInputStream(requestId);
                UtilsLayer.logClient(inputStream.toString());

                // Asynchronously send the request to the internal server
                new Thread(() -> {
                    try {
                        httpResponse = fetchResourceFromLocalServer(localServerUrl, method, requestWithCookies, requestId, inputStream);
                        if (httpResponse != null) {
                            sendResponseToProxy(session, requestId, httpResponse);
                        }
                    } catch (Exception e) {
                        UtilsLayer.logClient("Error processing POST request for requestId [" + requestId + "]: " + e.getMessage());
                        e.printStackTrace();
                    } finally {
                        // Signal that processing is complete
                        inputStream.signalProcessingComplete();

                        // Schedule cleanup after a small delay to ensure no more access
                        ScheduledExecutorService executor = Executors.newScheduledThreadPool(1);
                        executor.schedule(() -> {
//                            inputStream.close();
//                            inputStreamMap.remove(requestId);
                            finishStream(requestId);
                            UtilsLayer.logClient("Cleaned up stream for requestId [" + requestId + "]", true);
                            executor.shutdown();
                        }, 500, TimeUnit.MILLISECONDS);
                    }
                }).start();



            }
            //либо если GET никаких потоков там быть не может в запросе
            else {
                // Для GET-запросов используем старую логику
                httpResponse  = fetchResourceFromLocalServer(localServerUrl, method, requestWithCookies,requestId);
                if (httpResponse != null) {
                    sendResponseToProxy(session, requestId, httpResponse);
                }
            }


        }
    }

    private void sendResponseToProxy(Session session, String requestId, HttpResponse httpResponse) {
        try {
            StringBuilder responseBuilder = new StringBuilder();
            responseBuilder.append("HTTP/1.1 ").append(httpResponse.getStatusCode()).append(" OK\r\n");
            for (Map.Entry<String, String> header : httpResponse.getHeaders().entrySet()) {
                responseBuilder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
            }
            responseBuilder.append("\r\n");

            if (httpResponse.isTextResponse(httpResponse.getHeaders().get("Content-Type")) && !httpResponse.isGzipped(httpResponse.getHeaders())) {
                String body = (String) httpResponse.getBody();
                responseBuilder.append(body);
                HttpResponse.sendTextMessage(session, requestId, responseBuilder.toString());
            } else {
                HttpResponse.sendTextMessage(session, requestId, responseBuilder.toString());
                byte[] data = (byte[]) httpResponse.getBody();
                HttpResponse.sendBinaryMessage(session, requestId, data);
            }
        } catch (Exception e) {
            UtilsLayer.logClient("Ошибка при отправке ответа для requestId [" + requestId + "]: " + e.getMessage());
            e.printStackTrace();
        }
    }

// для POST запросов
protected HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies,String requestId, WebSocketInputStream inputStream) {
    try {
        URL url = new URL(urlString);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setDoOutput(true);
        connection.setChunkedStreamingMode(UtilsLayer.BUFFER_SIZE);

        // Устанавливаем заголовки
        String[] headers = requestWithCookies.split("\r\n");
        for (String header : headers) {
            if (header.contains(":")) {
                String[] keyValue = header.split(":", 2);
                connection.setRequestProperty(keyValue[0].trim(), keyValue[1].trim());
            }
        }

        // Потоковая передача данных
        try (OutputStream os = connection.getOutputStream()) {
            byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
            int bytesRead=0;
            while ((bytesRead = inputStream.read(buffer)) != -1 && bytesRead>-5) {
                os.write(buffer, 0, bytesRead);

                // Логирование содержимого буфера
                String bufferContent = new String(buffer, 0, bytesRead, StandardCharsets.UTF_8);
                UtilsLayer.logClient("Buffer content: " + bufferContent);
                bytesRead=-7;
                buffer = new byte[UtilsLayer.BUFFER_SIZE];
                os.flush(); // Обеспечиваем немедленную отправку
            }
        }

        // Получаем ответ
        int statusCode = connection.getResponseCode();
        Map<String, String> responseHeaders = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
            if (entry.getKey() != null) {
                responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
            }
        }

        //  ВОТ ЗДЕСЬ ПОДУМАТЬ НА СЧЁТ СЖАТИЯ РАСЖАТИЯ. НЕ ПОЛУЧИТСЯ ЛИ НАХЛЁСТ. Т.К. ТЕЛО POST У МЕНЯ СЖИМАЕТСЯ ПО СОБСТВЕННОЙ ЛОГИКЕ НА ПРОКСИ
        if (HttpResponse.isTextResponse(responseHeaders.get("Content-Type")) && !HttpResponse.isGzipped(responseHeaders)) {
            StringBuilder bodyBuilder = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
                String inputLine;
                while ((inputLine = in.readLine()) != null) {
                    bodyBuilder.append(inputLine).append("\n");
                }
            }
            return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
        } else {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            try (InputStream responseStream = connection.getInputStream()) {
                byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
                int bytesRead;
                while ((bytesRead = responseStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                }
            }
            return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
        }
    } catch (Exception e) {
        UtilsLayer.logClient("Ошибка при отправке POST-запроса для requestId [" + requestId + "]: " + e.getMessage());
        e.printStackTrace();
        return null;
    }
}


//    protected HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies, InputStream inputStream) {
//        try {
//            URL url = new URL(urlString);
//            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
//            connection.setRequestMethod(method);
//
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
//                connection.setDoOutput(true); // Разрешаем отправку тела
//                connection.setChunkedStreamingMode(UtilsLayer.BUFFER_SIZE); // Включаем потоковую передачу
//
//                // Потоковая передача данных
//                try (OutputStream os = connection.getOutputStream()) {
//                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStream.read(buffer)) != -1) {
//                        os.write(buffer, 0, bytesRead);
//                    }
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
//                }
//            }
//
//            // Обрабатываем ответ
//            if (HttpResponse.isTextResponse(responseHeaders.get("Content-Type")) && !HttpResponse.isGzipped(responseHeaders)) {
//                // Текстовые данные
//                StringBuilder bodyBuilder = new StringBuilder();
//                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                    String inputLine;
//                    while ((inputLine = in.readLine()) != null) {
//                        bodyBuilder.append(inputLine).append("\n");
//                    }
//                }
//                return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
//            } else {
//                // Бинарные данные
//                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                try (InputStream inputStreamResponse = connection.getInputStream()) {
//                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStreamResponse.read(buffer)) != -1) {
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

    //Для GET запросов
    protected HttpResponse fetchResourceFromLocalServer(String urlString, String method, String requestWithCookies,String requestId) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);

//            // Устанавливаем в connection заголовки(от прокси) полученные с параметрами при вызове этого метода
            String[] headers = requestWithCookies.split("\r\n");
            for (String header : headers) {
                if (header.contains(":")) {
                    String[] keyValue = header.split(":", 2);
                    connection.setRequestProperty(keyValue[0].trim(), keyValue[1].trim());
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

            String contentType = responseHeaders.get("Content-Type");
            // Обрабатываем ответ в зависимости от типа контента

            if (contentType != null && (HttpResponse.isTextResponse(contentType)) && !HttpResponse.isGzipped(responseHeaders)) {
//            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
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



}