import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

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

    //для логов в продакшн всегда будут независимо от состояния константы DEBUG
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


}