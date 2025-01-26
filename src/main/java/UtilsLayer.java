import com.google.gson.JsonObject;

import java.security.MessageDigest;
import javax.websocket.Session;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class UtilsLayer {
    //при отправке текстовых в json возникает ошибка если буфер будет 8192. а для бинарных ошибка на стороне сервера. поэтому 4096
    public static final int BUFFER_SIZE = 4096;
    public static String getTimeNow(){
        // Получаем текущее время в человеческом формате
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        String formattedTime = now.format(formatter);
        // Вычисляем время выполнения
        long duration = System.nanoTime(); // Время в наносекундах
        double durationInMillis = duration / 1_000_000.0; // Преобразуем в миллисекунды
        return formattedTime+"("+durationInMillis+"ms)";
    };

    //для логов в продакшен
    public static void logClient(String logs) {
           System.out.print("websocket-client Logs(" + getTimeNow() + "): dev=[" + WebSocketLayer.DEVICEID + "]:");
           StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
           StackTraceElement caller = stackTrace[2]; // 0 - это getStackTrace, 1 - logClient, 2 - вызывающий метод
           String className = caller.getClassName();
           String methodName = caller.getMethodName();
           System.out.println("[" + className + "." + methodName + "] " + logs);
    }

    //логи для дебага
    //неважно что ставит пользователь true или false так как если он указывает этот параметр, то будет действовать условие из константы. благодаря перезагрузки метода
    public static void logClient(String logs, boolean debug) {
        if (WebSocketLayer.DEBUG) {
            System.out.print("websocket-client Logs(" + getTimeNow() + "): dev=[" + WebSocketLayer.DEVICEID + "]:");
            StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
            StackTraceElement caller = stackTrace[2]; // 0 - это getStackTrace, 1 - logClient, 2 - вызывающий метод
            String className = caller.getClassName();
            String methodName = caller.getMethodName();
            System.out.println("[" + className + "." + methodName + "] " + logs);
        }
    }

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
                    byte[] buffer = new byte[BUFFER_SIZE];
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


//    // Метод для получения данных из потока соединения с локальным сервером
//    public static Object fetchResourceFromLocalServer(HttpRequest httpRequest, String urlString, String contentType_, String method, String body, String cookies) {
//        try {
//            URL url = new URL(urlString);
//            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
//            connection.setRequestMethod(method);
//
//            // Устанавливаем заголовки
//            connection.setRequestProperty("Accept", contentType_);
//            if (cookies != null) {
//                connection.setRequestProperty("Cookie", cookies); // Передаем куки
//            }
//
//            if ("POST".equalsIgnoreCase(method)) {
//                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
//                connection.setDoOutput(true); // Разрешаем отправку тела
//            }
//
//            // Если это POST-запрос, отправляем тело
//            if ("POST".equalsIgnoreCase(method) && body != null) {
//                try (OutputStream os = connection.getOutputStream()) {
//                    byte[] input = body.getBytes(StandardCharsets.UTF_8);
//                    os.write(input, 0, input.length);
//                }
//            }
//
//            // Получаем заголовки ответа
//            Map<String, String> responseHeaders = new HashMap<>();
//            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
//                if (entry.getKey() != null) {
//                    responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
//                    UtilsLayer.logClient("responseHeaders=["+entry.getKey()+"]:{"+entry.getValue()+"}",true);
//                }
//            }
//
//            // Сохраняем куки из ответа
//            if (responseHeaders.containsKey("Set-Cookie")) {
//                String setCookieHeader = responseHeaders.get("Set-Cookie");
//                httpRequest.saveCookies(setCookieHeader); // Сохраняем куки
//                UtilsLayer.logClient("Set-Cookie from Local Webserver: " + setCookieHeader);
//            }
//
//            // Получаем тип контента
//            String contentType = connection.getContentType();
//
//            UtilsLayer.logClient("сравним contentType_ = " + contentType_, true);
//            UtilsLayer.logClient("сравним contentType = " + contentType, true);
//
//            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
//                // Текстовые данные (HTML, CSS, JS)
//                StringBuilder content = new StringBuilder();
//                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                    String inputLine;
//                    while ((inputLine = in.readLine()) != null) {
//                        content.append(inputLine).append("\n");
//                    }
//                }
//                UtilsLayer.logClient("текстовые данные", true);
//                return content.toString();
//            } else if (contentType != null) {
//                // Бинарные данные (изображения, шрифты и т.д.)
//                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                try (InputStream inputStream = connection.getInputStream()) {
//                    byte[] buffer = new byte[BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStream.read(buffer)) != -1) {
//                        outputStream.write(buffer, 0, bytesRead);
//                    }
//                }
//                UtilsLayer.logClient("бинарные данные", true);
//                return outputStream.toByteArray();
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//            return null;
//        }
//        return null;
//    }
//

////метод получение данных из потока соединения с локальным сервером
//public static Object fetchResourceFromLocalServer(String urlString, String contentType_, String method, String body) {
//    try {
//        URL url = new URL(urlString);
//        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
//        connection.setRequestMethod(method);
//
//
//
//        // Устанавливаем заголовки
//        connection.setRequestProperty("Accept", contentType_);
//        if ("POST".equalsIgnoreCase(method)) {
//            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
//            connection.setDoOutput(true); // Разрешаем отправку тела
//        }
//
//
//
//
////        String cookies = extractHeaderValue(message, "Cookie");
////        if (cookies != null) {
////            // Передаем cookies в запросе на локальный сервер
////            connection.setRequestProperty("Cookie", cookies);
////        }
////
//
//
//
//
//        // Если это POST-запрос, отправляем тело
//        if ("POST".equalsIgnoreCase(method) && body != null) {
//            try (OutputStream os = connection.getOutputStream()) {
//                byte[] input = body.getBytes(StandardCharsets.UTF_8);
//                os.write(input, 0, input.length);
//            }
//        }
//
//        // Получаем тип контента
//        String contentType = connection.getContentType();
//
//        UtilsLayer.logClient("сравним contentType_ = " + contentType_, true);
//        UtilsLayer.logClient("сравним contentType = " + contentType, true);
//
//        if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
//            // Текстовые данные (HTML, CSS, JS)
//            StringBuilder content = new StringBuilder();
//            try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                String inputLine;
//                while ((inputLine = in.readLine()) != null) {
//                    content.append(inputLine).append("\n");
//                }
//            }
//            UtilsLayer.logClient("текстовые данные", true);
//            return content.toString();
//        } else if (contentType != null) {
//            // Бинарные данные (изображения, шрифты и т.д.)
//            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//            try (InputStream inputStream = connection.getInputStream()) {
//                byte[] buffer = new byte[BUFFER_SIZE];
//                int bytesRead;
//                while ((bytesRead = inputStream.read(buffer)) != -1) {
//                    outputStream.write(buffer, 0, bytesRead);
//                }
//            }
//            UtilsLayer.logClient("бинарные данные", true);
//            return outputStream.toByteArray();
//        }
//    } catch (Exception e) {
//        e.printStackTrace();
//        return null;
//    }
//    return null;
//}

//    public static Object fetchResourceFromLocalServer(String urlString, String contentType_) {
//        try {
//            URL url = new URL(urlString);
//            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
//            connection.setRequestMethod("GET");
//
//            String contentType = connection.getContentType(); // Получаем тип контента
//
//            //contentType_ в то время как переданный контент тайп чисто и пути запроса берётся
//
//            UtilsLayer.logClient( "сравним contentType_ = "+contentType_,true);
//            UtilsLayer.logClient("сравним contentType = "+contentType, true);
//
//            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
//                // Текстовые данные (HTML, CSS, JS)
//
//                StringBuilder content = new StringBuilder();
//                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                    String inputLine;
//                    while ((inputLine = in.readLine()) != null) {
//                        content.append(inputLine).append("\n");
//                    }
//                }
//                UtilsLayer.logClient("текстовые данные",true);
//                return content.toString();
//            } else if (contentType != null) {
//                // Бинарные данные (изображения, шрифты и т.д.)
//                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                try (InputStream inputStream = connection.getInputStream()) {
//                    byte[] buffer = new byte[BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStream.read(buffer)) != -1) {
//                        outputStream.write(buffer, 0, bytesRead);
//                    }
//                } catch (Exception e) {
//                    e.printStackTrace();
//                    return new byte[0]; // Возвращаем пустой массив в случае ошибки
//                }
//                UtilsLayer.logClient("бинарные данные");
//                return outputStream.toByteArray();
//            }
//
//        } catch (Exception e) {
//            e.printStackTrace();
//            return null;
//        }
//        return null;
//    }

    public static String getContentType(String resourcePath) {
        if (resourcePath.equals("")) {
            UtilsLayer.logClient(resourcePath+" text");
            return "text/html";
    } else if (!resourcePath.contains(".")) { // Проверка на отсутствие расширения
        UtilsLayer.logClient(resourcePath + " directory");
        return "text/html"; // Возвращаем text/html для путей без расширения
    } else
        if (resourcePath.endsWith(".tmpl")) {
            UtilsLayer.logClient(resourcePath+" text");
            return "text/css";
        } else if (resourcePath.endsWith(".html") || resourcePath.endsWith(".htm")) {
            UtilsLayer.logClient(resourcePath+" text");
            return "text/html";
        } else if (resourcePath.endsWith(".css")) {
            UtilsLayer.logClient(resourcePath+" text");
            return "text/css";
        } else if (resourcePath.endsWith(".js")) {
            UtilsLayer.logClient(resourcePath+" js");
            return "application/javascript";
        } else if (resourcePath.endsWith(".png")) {

            UtilsLayer.logClient(resourcePath+" png");
            return "image/png";
        } else if (resourcePath.endsWith(".jpg") || resourcePath.endsWith(".jpeg")) {

            UtilsLayer.logClient(resourcePath+" jpeg");
            return "image/jpeg";
        } else if (resourcePath.endsWith(".gif")) {

            UtilsLayer.logClient(resourcePath+" gif");
            return "image/gif";
        } else if (resourcePath.endsWith(".svg")) {

            UtilsLayer.logClient(resourcePath+" svg");
            return "image/svg+xml";
        }
         else if (resourcePath.endsWith(".webp")) {
            UtilsLayer.logClient(resourcePath + " image/webp");
            return "image/webp";
        } else if (resourcePath.endsWith(".ico")) {
            UtilsLayer.logClient(resourcePath+" ico");
            return "image/x-icon";
        } else if (resourcePath.endsWith(".woff")) {
            UtilsLayer.logClient(resourcePath+" woff");
            return "font/woff";
        } else if (resourcePath.endsWith(".woff2")) {
            UtilsLayer.logClient(resourcePath+" woff2");
            return "font/woff2";
        } else if (resourcePath.endsWith(".ttf")) {
            UtilsLayer.logClient(resourcePath+" tft");
            return "font/ttf";
        } else if (resourcePath.endsWith(".eot")) {
            UtilsLayer.logClient(resourcePath+" fontonject");
            return "application/vnd.ms-fontobject";
        } else if (resourcePath.endsWith(".otf")) {
            UtilsLayer.logClient(resourcePath+" otf");
            return "font/otf";
        } else if (resourcePath.endsWith(".html") || resourcePath.endsWith(".htm")) {
            return "text/html";
        } else if ((resourcePath.endsWith(".json")||(resourcePath.endsWith(".map")))) {
            return "application/json";
        } else if (resourcePath.endsWith(".xml")) {
            return "application/xml";
        } else if (resourcePath.endsWith(".txt")) {
            return "text/plain";
        } else if (resourcePath.endsWith(".pdf")) {
            return "application/pdf";
        } else if (resourcePath.endsWith(".zip")) {
            return "application/zip";
        } else if (resourcePath.endsWith(".tar")) {
            return "application/x-tar";
        } else if (resourcePath.endsWith(".gz")) {
            return "application/gzip";
        } else if (resourcePath.endsWith(".mp3")) {
            return "audio/mpeg";
        } else if (resourcePath.endsWith(".wav")) {
            return "audio/wav";
        } else if (resourcePath.endsWith(".mp4")) {
            return "video/mp4";
        } else if (resourcePath.endsWith(".webm")) {
            return "video/webm";
        } else if (resourcePath.endsWith(".ogg")) {
            return "audio/ogg";
        } else if (resourcePath.endsWith(".webp")) {
            return "image/webp";
        } else if (resourcePath.endsWith(".csv")) {
            return "text/csv";
        } else if (resourcePath.endsWith(".doc")) {
            return "application/msword";
        } else if (resourcePath.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        } else if (resourcePath.endsWith(".xls")) {
            return "application/vnd.ms-excel";
        } else if (resourcePath.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        } else if (resourcePath.endsWith(".ppt")) {
            return "application/vnd.ms-powerpoint";
        } else if (resourcePath.endsWith(".pptx")) {
            return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        } else {
            return "application/octet-stream"; // По умолчанию для неизвестных типов
        }
    }





    public static void sendTextMessage(Session session, String requestId, String message) {
        try {
//            logClient("Отправка текстового сообщения для запроса [" + requestId + "]");

            int length = message.length();
            int offset = 0;

            while (offset < length) {
                int chunkSize = Math.min(BUFFER_SIZE, length - offset);

                String chunk = message.substring(offset, offset + chunkSize);
                boolean isLast = (offset + chunkSize >= length);

                // Формируем JSON-объект для отправки
                JsonObject json = new JsonObject();
                json.addProperty("requestId", requestId);
                json.addProperty("data", chunk);
                json.addProperty("isLast", isLast);

                // Преобразуем объект в строку JSON
                String jsonChunk = json.toString();

                // Отправляем часть сообщения
                session.getBasicRemote().sendText(jsonChunk);
                logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " символов",true);

                offset += chunkSize;
            }

            logClient("Текстовое сообщение для запроса [" + requestId + "] отправлено полностью",true);
        } catch (Exception e) {
            logClient("Ошибка при отправке текстового сообщения для запроса [" + requestId + "]: " + e.getMessage());
            e.printStackTrace();
        }
    }




    private static String calculateHash(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            return "Ошибка вычисления хэша";
        }
    }

    //Добавьте requestId в начало данных. первые байты содержат requestId (UUID), а остальные — данные
    public static void sendBinaryMessage(Session session, String requestId, byte[] data) {
        try {
            // Вычисление хэша отправляемых данных
            String dataHash = calculateHash(data);
//            logClient("Получены данные для запроса [" + requestId + "]: " + Base64.getEncoder().encodeToString(data));
            logClient("Хэш данных для бинарного запроса [" + requestId + "]: " + dataHash,true);

            int length = data.length;
            int offset = 0;

            while (offset < length) {
                int chunkSize = Math.min(BUFFER_SIZE, length - offset);
                byte[] chunkData = new byte[chunkSize];

                System.arraycopy(data, offset, chunkData, 0, chunkSize);
                boolean isLast = (offset + chunkSize >= length);

                // Вычисляем размер буфера (4 байта для длины requestId, длина самого requestId, плюс данные)
                int bufferSize = Integer.BYTES + requestId.length() + chunkSize;
                ByteBuffer chunk = ByteBuffer.allocate(bufferSize);

                // Формируем полный пакет с метаданными
                //ByteBuffer chunk = ByteBuffer.allocate(requestId.length() + chunkSize); // requestId length + данные
                chunk.putInt(requestId.length()); // Длина requestId
                chunk.put(requestId.getBytes(StandardCharsets.UTF_8)); // Сам requestId
                chunk.put(chunkData); // Данные
                chunk.flip();
                // Отправляем текущий фрагмент
                session.getBasicRemote().sendBinary(chunk, isLast);
                logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " байт",true);

                offset += chunkSize;
            }

            logClient("Бинарное сообщение для запроса [" + requestId + "] отправлено полностью",true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }






}